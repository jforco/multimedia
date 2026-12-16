package com.frc.multimedia.connection

import android.content.Context
import android.net.Uri
import com.frc.multimedia.core.AdoroJson
import com.frc.multimedia.core.model.ContentType
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.data.content.ContentLimits
import com.frc.multimedia.data.content.ContentRejectedException
import com.frc.multimedia.data.content.ContentRepository
import com.frc.multimedia.util.sha256
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Estado de un archivo que está llegando al presentador (para la UI). */
data class IncomingUi(
    val transferId: String,
    val name: String,
    val size: Long,
    val progress: Float
)

/**
 * Transferencia de archivos remoto → presentador (ver docs/PROTOCOLO.md).
 *
 * Separada de [ConnectionManager], que solo la alimenta con las tramas
 * recibidas y le presta el envío, el enlace actual y el estado. No conoce
 * Bluetooth: todo llega por los parámetros.
 */
internal class FileTransfer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val contentRepository: ContentRepository,
    /** Envía una trama por el enlace dado; false si no se pudo. */
    private val send: suspend (type: Int, payload: ByteArray, target: Link?) -> Boolean,
    private val currentLink: () -> Link?,
    private val isConnected: () -> Boolean,
    /** Pide al presentador proyectar el archivo (comando SELECT_FILE). */
    private val selectFile: (fileId: String) -> Unit
) {
    private val json = AdoroJson.wire
    private val ackLock = Any()
    private val transferAcks = mutableMapOf<String, TransferAck>()
    private val readyWaiters = mutableMapOf<String, CompletableDeferred<FileReadyMessage>>()
    private val doneWaiters = mutableMapOf<String, CompletableDeferred<FileDoneMessage>>()
    private val incomingTransfers = ConcurrentHashMap<String, IncomingTransfer>()

    private val _transferProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val transferProgress: StateFlow<Map<String, Float>> = _transferProgress.asStateFlow()

    private val _incoming = MutableStateFlow<List<IncomingUi>>(emptyList())
    val incoming: StateFlow<List<IncomingUi>> = _incoming.asStateFlow()

    private val _transferError = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val transferError: SharedFlow<String> = _transferError.asSharedFlow()

    /** Acuse de un trozo (remoto). */
    fun handleAck(message: FileAckMessage) {
        synchronized(ackLock) { transferAcks[message.transferId] }?.update(message.offset)
    }

    /** El presentador contesta a la oferta: ya lo tiene o está listo para recibir. */
    fun handleReady(message: FileReadyMessage) {
        val waiter = synchronized(ackLock) { readyWaiters[message.transferId] }
        waiter?.complete(message)
    }

    /** Aviso de error para la UI (también lo usa el manager para TYPE_ERROR). */
    fun reportError(message: String) {
        _transferError.tryEmit(message)
    }

    /** El enlace se perdió: se descartan los parciales y se despierta a los que esperan. */
    fun onDisconnected() {
        incomingTransfers.values.forEach { it.temp.delete() }
        incomingTransfers.clear()
        _incoming.value = emptyList()
        synchronized(ackLock) {
            val disconnected = IOException("Se perdió la conexión")
            readyWaiters.values.forEach { it.completeExceptionally(disconnected) }
            doneWaiters.values.forEach { it.completeExceptionally(disconnected) }
            transferAcks.values.forEach { it.interrupt() }
        }
    }

    fun sendFile(file: ImportedFile) {
        val source = File(file.path)
        val target = currentLink()
        if (target == null || !isConnected() || !source.isFile) {
            _transferError.tryEmit("No se pudo enviar «${file.name}». Comprueba el archivo y la conexión.")
            return
        }
        val transferId = UUID.randomUUID().toString()
        _transferProgress.update { it + (transferId to 0f) }
        scope.launch {
            val readyWaiter = CompletableDeferred<FileReadyMessage>()
            val doneWaiter = CompletableDeferred<FileDoneMessage>()
            val total = source.length()
            val tracker = TransferAck(total)
            synchronized(ackLock) {
                readyWaiters[transferId] = readyWaiter
                doneWaiters[transferId] = doneWaiter
                transferAcks[transferId] = tracker
            }
            suspend fun sendTransfer(type: Int, payload: ByteArray) {
                if (!send(type, payload, target)) throw IOException("Se perdió la conexión")
            }
            try {
                if (total > ContentLimits.MAX_FILE_BYTES) throw IOException(ContentLimits.tooLargeMessage)
                val hash = hashOf(file)
                if (hash.isBlank() || total <= 0) throw IOException("No se pudo leer el archivo")
                sendTransfer(
                    Protocol.TYPE_FILE_OFFER,
                    json.encodeToString(
                        FileOfferMessage(
                            transferId = transferId,
                            name = file.name,
                            type = file.type,
                            size = total,
                            slideCount = file.slideCount,
                            hash = hash
                        )
                    ).toByteArray()
                )

                // El presentador responde: si ya tiene ese archivo, no hay que
                // enviarlo por Bluetooth (ahorra tiempo y evita duplicados).
                val ready = withTimeoutOrNull(2500) { readyWaiter.await() }
                if (ready != null && !ready.ready) {
                    if (currentLink() === target) ready.fileId?.let { selectFile(it) }
                    return@launch
                }

                // Se envían varios trozos antes de esperar el acuse: la radio
                // Bluetooth va mucho más rápido así con archivos grandes.
                RandomAccessFile(source, "r").use { input ->
                    val buffer = ByteArray(Protocol.CHUNK_SIZE)
                    var offset = 0L
                    var attempts = 0
                    while (isActive && offset < total) {
                        val windowEnd = minOf(offset + Protocol.WINDOW_BYTES, total)
                        while (isActive && offset < windowEnd) {
                            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), windowEnd - offset).toInt())
                            if (read <= 0) throw IOException("El archivo cambió durante el envío")
                            sendTransfer(
                                Protocol.TYPE_FILE_CHUNK,
                                encodeChunk(transferId, offset, buffer, read)
                            )
                            offset += read
                        }
                        val sent = offset
                        val confirmed = withTimeoutOrNull(20_000) { tracker.await(sent) } ?: false
                        if (!confirmed) {
                            attempts++
                            if (attempts > 3) throw IOException("El presentador dejó de responder")
                            val resume = tracker.confirmed
                            if (resume < sent) {
                                offset = resume.coerceAtLeast(0)
                                input.seek(offset)
                                delay(400)
                            }
                        } else {
                            attempts = 0
                            _transferProgress.update { it + (transferId to (sent.toFloat() / total)) }
                        }
                    }
                }
                sendTransfer(
                    Protocol.TYPE_FILE_END,
                    json.encodeToString(FileEndMessage(transferId)).toByteArray()
                )
                val done = withTimeoutOrNull(20_000) { doneWaiter.await() }
                    ?: throw IOException("El presentador no confirmó el archivo")
                if (!done.success || done.fileId == null) throw IOException(done.error ?: "No se pudo recibir el archivo")
                if (currentLink() === target) selectFile(done.fileId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _transferError.tryEmit("No se pudo enviar «${file.name}». ${e.message ?: "Inténtalo otra vez."}")
                send(Protocol.TYPE_FILE_ABORT, json.encodeToString(FileEndMessage(transferId)).toByteArray(), target)
            } finally {
                synchronized(ackLock) {
                    transferAcks.remove(transferId)
                    readyWaiters.remove(transferId)
                    doneWaiters.remove(transferId)
                }
                _transferProgress.update { it - transferId }
            }
        }
    }

    fun handleOffer(msg: FileOfferMessage) {
        val target = currentLink() ?: return
        val offeredType = ContentType.fromWire(msg.type)
        if (msg.transferId.length !in 1..128 || msg.size <= 0 || offeredType == null ||
            (msg.hash.isNotEmpty() && !msg.hash.matches(Regex("[0-9a-fA-F]{64}")))) {
            sendFileDone(FileDoneMessage(msg.transferId, false, null, "La oferta de archivo no es válida"), target)
            return
        }
        // Tamaño y espacio: se rechaza antes de recibir un solo byte. Se cuenta
        // el doble porque el archivo pasa por la caché y luego se copia a la biblioteca.
        // (Si ya lo tiene, no hace falta sitio: se resuelve justo debajo.)
        val alreadyHave = contentRepository.byHash(msg.hash)
            ?.takeIf { it.contentType == offeredType && it.size == msg.size }
        if (alreadyHave == null) {
            val rejection = ContentLimits.rejectionFor(msg.size, context.cacheDir, copies = 2)
            if (rejection != null) {
                sendFileDone(FileDoneMessage(msg.transferId, false, null, rejection), target)
                return
            }
        }
        // Si el presentador ya tiene ese contenido, no se acepta la transferencia.
        val existing = contentRepository.byHash(msg.hash)?.takeIf { it.contentType == offeredType && it.size == msg.size }
        if (existing != null) {
            scope.launch {
                send(
                    Protocol.TYPE_FILE_READY,
                    json.encodeToString(
                        FileReadyMessage(msg.transferId, ready = false, fileId = existing.id)
                    ).toByteArray(), target
                )
            }
            return
        }
        val dir = File(context.cacheDir, "incoming").apply { mkdirs() }
        val temp = try {
            File.createTempFile("transfer-", ".tmp", dir)
        } catch (e: IOException) {
            sendFileDone(FileDoneMessage(msg.transferId, false, null, "No se pudo preparar la recepción"), target)
            return
        }
        val transfer = IncomingTransfer(temp, msg, target)
        incomingTransfers.put(msg.transferId, transfer)?.temp?.delete()
        _incoming.update { list ->
            list.filterNot { it.transferId == msg.transferId } + IncomingUi(msg.transferId, msg.name, msg.size, 0f)
        }
        if (currentLink() !== target) {
            removeIncoming(msg.transferId)?.temp?.delete()
            return
        }
        scope.launch {
            send(
                Protocol.TYPE_FILE_READY,
                json.encodeToString(FileReadyMessage(msg.transferId, ready = true)).toByteArray(), target
            )
        }
    }

    /** Hash del contenido de un archivo (calculado solo si falta). */
    private fun hashOf(file: ImportedFile): String {
        if (file.hash.isNotBlank()) return file.hash
        val source = File(file.path)
        val hash = sha256(source) ?: return ""
        contentRepository.updateHash(file.id, hash, source.length())
        return hash
    }

    fun handleChunk(payload: ByteArray) {
        val chunk = Frames.decodeChunk(payload) ?: return
        val transferId = chunk.transferId
        val offset = chunk.offset
        val data = chunk.data
        val transfer = incomingTransfers[transferId] ?: return
        try {
            if (offset > transfer.received || offset > transfer.offer.size - data.size) {
                throw IOException("El fragmento está fuera del archivo")
            }
            val end = offset + data.size
            if (offset == transfer.received) {
                RandomAccessFile(transfer.temp, "rw").use { raf ->
                    raf.seek(offset)
                    raf.write(data)
                }
                transfer.received = end
            } else if (end > transfer.received) {
                throw IOException("El fragmento se solapa con datos ya recibidos")
            }
            val received = transfer.received
            _incoming.update { list ->
                list.map { if (it.transferId == transferId) it.copy(progress = received.toFloat() / transfer.offer.size) else it }
            }
            scope.launch {
                send(
                    Protocol.TYPE_FILE_ACK,
                    json.encodeToString(FileAckMessage(transferId, received)).toByteArray(), transfer.link
                )
            }
        } catch (e: Exception) {
            removeIncoming(transferId)?.temp?.delete()
            val message = "No se pudo recibir «${transfer.offer.name}»."
            _transferError.tryEmit(message)
            sendFileDone(FileDoneMessage(transferId, false, null, message), transfer.link)
        }
    }

    fun handleEnd(msg: FileEndMessage) {
        val transfer = removeIncoming(msg.transferId) ?: return
        var rejection: String? = null
        val imported = try {
            if (transfer.received == transfer.offer.size && transfer.temp.length() == transfer.offer.size) {
                contentRepository.importFrom(
                    Uri.fromFile(transfer.temp), transfer.offer.name, transfer.offer.type, transfer.offer.hash
                )
            } else {
                null
            }
        } catch (e: ContentRejectedException) {
            rejection = e.message
            null
        } finally {
            transfer.temp.delete()
        }
        val error = if (imported == null) {
            rejection ?: "El archivo recibido está incompleto o no se pudo abrir."
        } else null
        if (error != null) _transferError.tryEmit(error)
        sendFileDone(FileDoneMessage(msg.transferId, imported != null, imported?.id, error), transfer.link)
    }

    private fun removeIncoming(transferId: String): IncomingTransfer? {
        _incoming.update { list -> list.filterNot { it.transferId == transferId } }
        return incomingTransfers.remove(transferId)
    }

    private fun sendFileDone(done: FileDoneMessage, target: Link) {
        scope.launch { send(Protocol.TYPE_FILE_DONE, json.encodeToString(done).toByteArray(), target) }
    }

    fun handleAbort(msg: FileEndMessage) {
        val transfer = removeIncoming(msg.transferId)
        transfer?.temp?.delete()
        if (transfer != null) {
            _transferError.tryEmit("El remoto canceló el envío de «${transfer.offer.name}».")
        }
    }

    fun handleDone(msg: FileDoneMessage) {
        synchronized(ackLock) {
            doneWaiters[msg.transferId]?.complete(msg)
            if (!msg.success) {
                readyWaiters[msg.transferId]?.completeExceptionally(IOException(msg.error ?: "No se pudo recibir el archivo"))
                transferAcks[msg.transferId]?.interrupt()
            }
        }
    }

    private fun encodeChunk(transferId: String, offset: Long, data: ByteArray, length: Int): ByteArray =
        Frames.encodeChunk(transferId, offset, data, length)

    private data class IncomingTransfer(
        val temp: File,
        val offer: FileOfferMessage,
        val link: Link,
        var received: Long = 0
    )

    /** Control de acuses de recibo de una transferencia en curso. */
    private class TransferAck(private val total: Long) {
        private val acked = MutableStateFlow(0L)

        fun update(offset: Long) {
            acked.update { current -> if (current >= 0 && offset > current && offset <= total) offset else current }
        }

        fun interrupt() { acked.value = -1L }
        val confirmed: Long get() = acked.value

        suspend fun await(target: Long): Boolean {
            if (acked.first { it < 0 || it >= target } < 0) throw IOException("El envío se interrumpió")
            return true
        }
    }
}
