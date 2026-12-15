package com.frc.multimedia.connection

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.frc.multimedia.content.song.Slides
import com.frc.multimedia.core.AdoroJson
import com.frc.multimedia.core.model.Command
import com.frc.multimedia.core.model.CommandResult
import com.frc.multimedia.core.model.ConnectionState
import com.frc.multimedia.core.model.ContentType
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.data.catalog.SongRepository
import com.frc.multimedia.data.content.ContentRepository
import com.frc.multimedia.data.content.ContentLimits
import com.frc.multimedia.data.content.ContentRejectedException
import com.frc.multimedia.data.projection.ProjectionState
import com.frc.multimedia.data.projection.applyTo
import com.frc.multimedia.data.thumbnail.ThumbnailStore
import com.frc.multimedia.util.sha256
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.InputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Gestiona la conexión Bluetooth entre el presentador y el control remoto.
 * El presentador es la fuente de verdad: envía el estado y ejecuta los comandos.
 * Solo se permite una conexión remota a la vez; mientras hay un remoto
 * conectado el servidor RFCOMM deja de aceptar conexiones nuevas.
 */
class ConnectionManager(
    private val context: Context,
    private val projectionState: ProjectionState,
    private val songRepository: SongRepository,
    private val contentRepository: ContentRepository,
    private val thumbnailStore: ThumbnailStore
) {
    private val json = AdoroJson.wire
    private val adapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()
    private val ackLock = Any()
    private val transferAcks = mutableMapOf<String, TransferAck>()
    private val readyWaiters = mutableMapOf<String, CompletableDeferred<FileReadyMessage>>()
    private val doneWaiters = mutableMapOf<String, CompletableDeferred<FileDoneMessage>>()
    private val thumbLock = Any()
    private var lastThumbKey: String? = null

    /**
     * Permite desactivar el servidor Bluetooth real (lo usa la prueba de
     * bucle local para no abrir un socket RFCOMM en el dispositivo).
     */
    internal var bluetoothEnabled = true

    /**
     * Modo simulación: el teléfono actúa como control remoto sin conexión
     * Bluetooth real. Los comandos se aplican en local y las miniaturas se
     * generan como si las enviara otro presentador.
     */
    @Volatile
    private var simulatedRemote = false

    fun setSimulatedRemote(enabled: Boolean) {
        if (enabled == simulatedRemote) return
        if (enabled) {
            stop()
            simulatedRemote = true
            _remoteDevice.value = "Simulación local"
            _state.value = ConnectionState.CONNECTED
            observeState()
        } else {
            simulatedRemote = false
            stop()
        }
    }

    val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    /** Hay un control remoto conectado (o simulación). */
    val remoteConnected: StateFlow<Boolean> = state
        .map { it == ConnectionState.CONNECTED }
        .stateIn(scope, SharingStarted.Eagerly, false)

    private val _remoteDevice = MutableStateFlow<String?>(null)
    val remoteDevice: StateFlow<String?> = _remoteDevice.asStateFlow()

    private val _isPresenter = MutableStateFlow(false)
    val isPresenter: StateFlow<Boolean> = _isPresenter.asStateFlow()

    private val _transferProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val transferProgress: StateFlow<Map<String, Float>> = _transferProgress.asStateFlow()

    /** Progreso de los archivos que llegan al presentador. */
    private val _incoming = MutableStateFlow<List<IncomingUi>>(emptyList())
    val incoming: StateFlow<List<IncomingUi>> = _incoming.asStateFlow()

    /** Avisos de fallo (transferencias, errores) para mostrar en la interfaz. */
    private val _transferError = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val transferError: SharedFlow<String> = _transferError.asSharedFlow()

    /** Texto del reintento de conexión (control remoto). */
    private val _reconnectMessage = MutableStateFlow<String?>(null)
    val reconnectMessage: StateFlow<String?> = _reconnectMessage.asStateFlow()

    /** Reintentos de la última conexión (lo ajusta el presentador). */
    @Volatile
    var autoReconnect: Boolean = true

    @Volatile
    private var reconnectJob: Job? = null
    private var connectJob: Job? = null
    private val connectLock = Any()
    private var pendingSocket: BluetoothSocket? = null

    /** Acción que reintenta la conexión (Bluetooth real o simulación de prueba). */
    @Volatile
    private var reconnectAction: (suspend () -> Unit)? = null

    internal var bluetoothReadyForReconnect: () -> Boolean = {
        hasConnectPermission() && BluetoothPermissions.isAdapterReady(context)
    }

    internal var handshakeTimeoutMillis = 8_000L

    private var reconnectAttempt = 0

    @Volatile
    private var serverSocket: BluetoothServerSocket? = null
    private var serverJob: Job? = null

    @Volatile
    private var link: Link? = null
    private val linkLock = Any()

    @Volatile
    private var shuttingDown = false

    private var readerJob: Job? = null
    private var handshakeJob: Job? = null
    private var keepAliveJob: Job? = null
    private var stateObserverJob: Job? = null
    private val incomingTransfers = ConcurrentHashMap<String, IncomingTransfer>()

    // ------------------------------------------------------------------
    // Roles y servidor
    // ------------------------------------------------------------------

    fun setPresenterMode(enabled: Boolean) {
        if (enabled) {
            shuttingDown = false
            _isPresenter.value = true
            observeState()
            startServer()
        } else {
            _isPresenter.value = false
            stop()
        }
    }

    @Synchronized
    fun startServer() {
        if (!_isPresenter.value || shuttingDown || !bluetoothEnabled) return
        if (!hasConnectPermission() || adapter == null || !adapter.isEnabled) {
            _state.value = ConnectionState.ERROR
            return
        }
        if (serverJob?.isActive == true || link != null) return
        _state.value = ConnectionState.CONNECTING
        serverJob = scope.launch {
            while (isActive && _isPresenter.value && adapter.isEnabled) {
                var server: BluetoothServerSocket? = null
                try {
                    val listeningSocket = adapter.listenUsingRfcommWithServiceRecord("Adoro", UUID.fromString(Protocol.SPP_UUID))
                    server = listeningSocket
                    synchronized(this@ConnectionManager) {
                        ensureActive()
                        serverSocket = listeningSocket
                    }
                    val accepted = listeningSocket.accept()
                    runCatching { listeningSocket.close() }
                    synchronized(this@ConnectionManager) {
                        if (isActive && _isPresenter.value) onConnected(BluetoothLink(accepted), isServer = true)
                        else runCatching { accepted.close() }
                    }
                    return@launch
                } catch (e: SecurityException) {
                    if (isActive) _state.value = ConnectionState.ERROR
                    return@launch
                } catch (e: IOException) {
                    if (!isActive) return@launch
                } finally {
                    runCatching { server?.close() }
                    synchronized(this@ConnectionManager) {
                        if (serverSocket === server) serverSocket = null
                    }
                }
                delay(1200)
            }
            if (isActive && link == null) _state.value = ConnectionState.DISCONNECTED
        }
    }

    fun connectTo(device: BluetoothDevice) {
        if (_state.value == ConnectionState.CONNECTED) return
        if (!hasConnectPermission() || adapter == null) {
            _state.value = ConnectionState.ERROR
            return
        }
        cancelReconnect()
        reconnectAction = { connectBluetooth(device) }
        _state.value = ConnectionState.CONNECTING
        connectJob = scope.launch {
            try {
                connectBluetooth(device)
            } catch (e: Exception) {
                if (e is CancellationException || !isActive) return@launch
                _state.value = ConnectionState.ERROR
                scheduleReconnect()
            }
        }
    }

    private suspend fun connectBluetooth(device: BluetoothDevice) {
        val attempt = currentCoroutineContext()
        val socket = device.createRfcommSocketToServiceRecord(UUID.fromString(Protocol.SPP_UUID))
        try {
            synchronized(connectLock) {
                attempt.ensureActive()
                pendingSocket = socket
            }
            try { adapter?.cancelDiscovery() } catch (_: SecurityException) { }
            socket.connect()
            synchronized(connectLock) {
                attempt.ensureActive()
                pendingSocket = null
                onConnected(BluetoothLink(socket), isServer = false)
            }
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw e
        } finally {
            synchronized(connectLock) {
                if (pendingSocket === socket) pendingSocket = null
            }
        }
    }

    /** Sustituye la acción de reconexión (prueba de bucle local). */
    internal fun setReconnectActionForTest(action: (suspend () -> Unit)?) {
        reconnectAction = action
    }

    /** Corta el enlace como si se perdiera (prueba de bucle local). */
    internal fun simulateLinkLostForTest() {
        disconnectInternal(manual = false)
    }

    /** Cancela el reintento automático (lo pide el usuario). */
    fun cancelReconnect() {
        connectJob?.cancel()
        connectJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        reconnectAction = null
        synchronized(connectLock) {
            pendingSocket?.let { runCatching { it.close() } }
            pendingSocket = null
        }
        reconnectAttempt = 0
        _reconnectMessage.value = null
        synchronized(linkLock) {
            if (_state.value == ConnectionState.CONNECTING && !_isPresenter.value && link != null) {
                disconnectInternal(manual = true)
            } else if (_state.value != ConnectionState.CONNECTED) {
                _state.value = ConnectionState.DISCONNECTED
            }
        }
    }

    /** Desconexión pedida por el usuario (no reintentará). */
    fun disconnect() {
        cancelReconnect()
        disconnectInternal(manual = true)
    }

    private fun disconnectInternal(
        manual: Boolean,
        expectedLink: Link? = null,
        finalState: ConnectionState = ConnectionState.DISCONNECTED
    ): Unit = synchronized(linkLock) {
        if (expectedLink != null && link !== expectedLink) return@synchronized
        val previousLink = link
        link = null
        readerJob?.cancel()
        handshakeJob?.cancel()
        keepAliveJob?.cancel()
        readerJob = null
        handshakeJob = null
        keepAliveJob = null
        previousLink?.close()
        _remoteDevice.value = null
        incomingTransfers.values.forEach { it.temp.delete() }
        incomingTransfers.clear()
        _incoming.value = emptyList()
        synchronized(ackLock) {
            val disconnected = IOException("Se perdió la conexión")
            readyWaiters.values.forEach { it.completeExceptionally(disconnected) }
            doneWaiters.values.forEach { it.completeExceptionally(disconnected) }
            transferAcks.values.forEach { it.interrupt() }
        }
        _state.value = if (simulatedRemote) ConnectionState.CONNECTED else finalState
        if (bluetoothEnabled && _isPresenter.value && !shuttingDown) {
            scope.launch {
                delay(600)
                if (link == null && _isPresenter.value && !shuttingDown) {
                    startServer()
                }
            }
        }
        if (!manual) scheduleReconnect()
    }

    /** Reintenta conectar al último presentador si se perdió el enlace. */
    private fun scheduleReconnect() {
        val action = reconnectAction
        if (!autoReconnect || action == null || simulatedRemote || _isPresenter.value || shuttingDown) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            try {
                while (isActive && link == null && autoReconnect && reconnectAction != null &&
                    !_isPresenter.value && !shuttingDown
                ) {
                    if (!bluetoothReadyForReconnect()) {
                        _reconnectMessage.value = "Reconexión en espera. Activa Bluetooth para continuar."
                        _state.value = ConnectionState.DISCONNECTED
                        reconnectAttempt = 0
                        delay(1000)
                        continue
                    }
                    _state.value = ConnectionState.CONNECTING
                    val waitMs = minOf(1000L shl reconnectAttempt.coerceAtMost(4), 15000L)
                    reconnectAttempt++
                    _reconnectMessage.value = "Reconectando… (intento $reconnectAttempt)"
                    delay(waitMs)
                    if (!isActive || link != null || !autoReconnect) break
                    if (!bluetoothReadyForReconnect()) continue
                    try {
                        action()
                        break
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                    }
                }
                if (link == null && isActive) {
                    _reconnectMessage.value = null
                    _state.value = ConnectionState.DISCONNECTED
                }
            } finally {
                // Si el usuario desconecta mientras el bucle está en vuelo, el
                // mensaje de espera no debe sobrevivir a cancelReconnect().
                // Solo se limpia si este sigue siendo el reintento actual.
                if (reconnectJob === coroutineContext[Job]) {
                    _reconnectMessage.value = null
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        shuttingDown = true
        _isPresenter.value = false
        cancelReconnect()
        disconnectInternal(manual = true)
        serverJob?.cancel()
        serverJob = null
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        stateObserverJob?.cancel()
        stateObserverJob = null
        shuttingDown = false
    }

    private fun onConnected(newLink: Link, isServer: Boolean): Unit = synchronized(linkLock) {
        link = newLink
        _remoteDevice.value = null
        _state.value = ConnectionState.CONNECTING
        _reconnectMessage.value = null
        reconnectAttempt = 0
        synchronized(thumbLock) { lastThumbKey = null }
        handshakeJob?.cancel()
        handshakeJob = scope.launch {
            delay(handshakeTimeoutMillis)
            synchronized(linkLock) {
                if (link === newLink && _state.value == ConnectionState.CONNECTING) {
                    reconnectAction = null
                    disconnectInternal(manual = true, expectedLink = newLink, finalState = ConnectionState.ERROR)
                }
            }
        }
        startReader(newLink)
        if (!isServer) sendHello(newLink)
    }

    private fun markConnected(current: Link) {
        if (link !== current || _state.value == ConnectionState.CONNECTED) return
        handshakeJob?.cancel()
        handshakeJob = null
        _remoteDevice.value = current.peerName
        _state.value = ConnectionState.CONNECTED
        startKeepAlive()
    }

    /**
     * Conecta un enlace ya establecido (usado por la prueba de bucle local).
     * No toca el servidor Bluetooth real.
     */
    internal fun attachLink(newLink: Link, isServer: Boolean) {
        shuttingDown = false
        _isPresenter.value = isServer
        if (isServer) observeState()
        onConnected(newLink, isServer)
    }

    // ------------------------------------------------------------------
    // Envío de mensajes
    // ------------------------------------------------------------------

    private suspend fun send(type: Int, payload: ByteArray, target: Link? = link): Boolean {
        val current = target ?: return false
        try {
            return withContext(Dispatchers.IO) {
                writeMutex.withLock {
                    if (link !== current) return@withLock false
                    val out = current.output
                    val header = Frames.header(payload.size, type)
                    out.write(header)
                    out.write(payload)
                    out.flush()
                    true
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            disconnectInternal(manual = false, expectedLink = current)
            return false
        }
    }

    private fun sendHello(target: Link) {
        scope.launch {
            send(
                Protocol.TYPE_HELLO,
                json.encodeToString(HelloMessage(deviceName = Build.MODEL)).toByteArray(), target
            )
        }
    }

    fun sendState() {
        scope.launch { sendCurrentState() }
    }

    private suspend fun sendCurrentState(target: Link? = link) {
        if (!simulatedRemote && (target == null || link !== target || _state.value != ConnectionState.CONNECTED)) return
        val content = projectionState.content.value
        if (content == null) {
            send(
                Protocol.TYPE_STATE,
                json.encodeToString(
                    StateMessage(
                        contentType = "NONE",
                        contentId = "",
                        title = "",
                        slideIndex = 0,
                        slideCount = 0,
                        backgroundId = projectionState.backgroundId.value,
                        black = projectionState.black.value
                    )
                ).toByteArray(), target
            )
            return
        }
        val message = stateMessageOf(content)
        send(
            Protocol.TYPE_STATE,
            json.encodeToString(message).toByteArray(), target
        )
        scope.launch { sendThumbnailIfNeeded(content, message.slideIndex, target) }
    }

    /**
     * Envía la miniatura de la diapositiva actual si cambió. PDF e imágenes se
     * generan de forma nativa; PPTX se captura desde su WebView y llega por
     * [publishThumbnail]. Si aún no hay miniatura de PPTX, el remoto muestra un
     * marcador textual hasta que el visor termine de renderizar.
     */
    private suspend fun sendThumbnailIfNeeded(content: ProjectionContent, index: Int, target: Link?) {
        // Solo hace falta miniatura si hay un remoto escuchando.
        if (!simulatedRemote && (target == null || link !== target)) return
        val id = content.contentId()
        val key = "$id#$index"
        synchronized(thumbLock) { if (lastThumbKey == key) return }
        val existing = thumbnailStore.load(id, index)
        val bytes = existing ?: ThumbnailStore.generate(context, content.importedFile() ?: return, index)
            ?: return
        if (existing == null) thumbnailStore.save(id, index, bytes)
        if (!isStillCurrent(id, index) || link !== target) return
        synchronized(thumbLock) {
            if (lastThumbKey == key) return
            lastThumbKey = key
        }
        send(
            Protocol.TYPE_THUMB,
            json.encodeToString(
                ThumbMessage(
                    contentId = id,
                    slideIndex = index,
                    data = Base64.encodeToString(bytes, Base64.NO_WRAP)
                )
            ).toByteArray(), target
        )
    }

    /**
     * Publica una captura del WebView PPTX. Solo se envía si corresponde a la
     * diapositiva que el presentador está mostrando en este momento.
     */
    fun publishThumbnail(contentId: String, slideIndex: Int, bytes: ByteArray) {
        if (!simulatedRemote && !_isPresenter.value) return
        if (!isStillCurrent(contentId, slideIndex)) return
        thumbnailStore.save(contentId, slideIndex, bytes)
        Log.d("AdoroThumb", "captura $contentId#$slideIndex (${bytes.size} bytes), socket=${link != null}")
        val target = link ?: return
        if (_state.value != ConnectionState.CONNECTED) return
        val key = "$contentId#$slideIndex"
        synchronized(thumbLock) {
            if (lastThumbKey == key) return
            lastThumbKey = key
        }
        scope.launch {
            send(
                Protocol.TYPE_THUMB,
                json.encodeToString(
                    ThumbMessage(
                        contentId = contentId,
                        slideIndex = slideIndex,
                        data = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    )
                ).toByteArray(), target
            )
        }
    }

    private fun isStillCurrent(contentId: String, index: Int): Boolean =
        projectionState.content.value?.contentId() == contentId &&
            projectionState.slideIndex.value == index

    private fun ProjectionContent.importedFile(): ImportedFile? = when (this) {
        is ProjectionContent.DeckContent -> file
        is ProjectionContent.ImageContent -> file
        is ProjectionContent.SongContent -> null
    }

    fun sendCommand(command: Command) {
        if (simulatedRemote) {
            // Simulación: el propio teléfono hace de presentador.
            command.applyTo(projectionState, songRepository.songs.value, contentRepository.files.value)
            return
        }
        if (_state.value != ConnectionState.CONNECTED) return
        val target = link
        scope.launch {
            send(
                Protocol.TYPE_CMD,
                json.encodeToString(CommandMessage(command.wireName, command.wireArg)).toByteArray(),
                target
            )
        }
    }

    private fun stateMessageOf(content: ProjectionContent): StateMessage {
        val slideIndex = projectionState.slideIndex.value
        val backgroundId = projectionState.backgroundId.value
        val black = projectionState.black.value
        return when (content) {
            is ProjectionContent.SongContent -> StateMessage(
                contentType = "SONG",
                contentId = content.song.id,
                title = content.song.title,
                slideIndex = slideIndex,
                slideCount = Slides.count(content),
                backgroundId = backgroundId,
                black = black,
                song = content.song,
                textScale = projectionState.textScale.value
            )
            is ProjectionContent.DeckContent -> StateMessage(
                contentType = content.file.contentType?.wire ?: ContentType.PPTX.wire,
                contentId = content.file.id,
                title = content.file.name,
                slideIndex = slideIndex,
                slideCount = Slides.count(content),
                backgroundId = backgroundId,
                black = black,
                file = content.file
            )
            is ProjectionContent.ImageContent -> StateMessage(
                contentType = ContentType.IMAGE.wire,
                contentId = content.file.id,
                title = content.file.name,
                slideIndex = 0,
                slideCount = 1,
                backgroundId = backgroundId,
                black = black,
                file = content.file
            )
        }
    }

    private fun observeState() {
        stateObserverJob?.cancel()
        stateObserverJob = scope.launch {
            combine(
                projectionState.content,
                projectionState.slideIndex,
                projectionState.backgroundId,
                projectionState.black,
                projectionState.textScale
            ) { _, _, _, _, _ -> }
                .collect { sendCurrentState() }
        }
    }

    // ------------------------------------------------------------------
    // Recepción de mensajes
    // ------------------------------------------------------------------

    private fun startReader(current: Link) {
        readerJob?.cancel()
        readerJob = scope.launch {
            try {
                val input = current.input
                while (isActive) {
                    val header = readFully(input, Protocol.HEADER)
                    if (header.size < Protocol.HEADER) break
                    val length = Frames.readInt(header, 0)
                    val type = header[4].toInt() and 0xFF
                    if (length < 0 || length > 16 * 1024 * 1024) break
                    val payload = readFully(input, length)
                    if (payload.size < length) break
                    handleMessage(current, type, payload)
                }
            } catch (e: Exception) {
                // Conexión perdida.
            }
            disconnectInternal(manual = false, expectedLink = current)
        }
    }

    private fun handleMessage(current: Link, type: Int, payload: ByteArray) {
        if (link !== current) return
        if (type == Protocol.TYPE_HELLO && _isPresenter.value) {
            val hello = runCatching { json.decodeFromString<HelloMessage>(payload.decodeToString()) }.getOrNull()
            if (hello?.appVersion == Protocol.VERSION) {
                synchronized(linkLock) { markConnected(current) }
                scope.launch { sendCurrentState(current) }
            }
            return
        }
        if (type == Protocol.TYPE_STATE && !_isPresenter.value) {
            val message = runCatching { json.decodeFromString<StateMessage>(payload.decodeToString()) }.getOrNull() ?: return
            synchronized(linkLock) {
                if (link === current && applyState(message)) markConnected(current)
            }
            return
        }
        if (_state.value != ConnectionState.CONNECTED) return
        when (type) {
            Protocol.TYPE_PING -> scope.launch { send(Protocol.TYPE_PONG, ByteArray(0), current) }
            Protocol.TYPE_PONG -> Unit
            Protocol.TYPE_CMD -> if (_isPresenter.value) {
                runCatching { json.decodeFromString<CommandMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { handleCommand(it) }
            }
            Protocol.TYPE_FILE_OFFER -> if (_isPresenter.value) {
                runCatching { json.decodeFromString<FileOfferMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { handleFileOffer(it) }
            }
            Protocol.TYPE_FILE_CHUNK -> if (_isPresenter.value) handleFileChunk(payload)
            Protocol.TYPE_FILE_ACK -> if (!_isPresenter.value) {
                runCatching { json.decodeFromString<FileAckMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { message ->
                        synchronized(ackLock) { transferAcks[message.transferId] }?.update(message.offset)
                    }
            }
            Protocol.TYPE_FILE_END -> if (_isPresenter.value) {
                runCatching { json.decodeFromString<FileEndMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { handleFileEnd(it) }
            }
            Protocol.TYPE_FILE_ABORT -> if (_isPresenter.value) {
                runCatching { json.decodeFromString<FileEndMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { handleFileAbort(it) }
            }
            Protocol.TYPE_FILE_DONE -> if (!_isPresenter.value) {
                runCatching { json.decodeFromString<FileDoneMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { handleFileDone(it) }
            }
            Protocol.TYPE_THUMB -> if (!_isPresenter.value) {
                runCatching { json.decodeFromString<ThumbMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { message ->
                        val bytes = runCatching {
                            Base64.decode(message.data, Base64.NO_WRAP)
                        }.getOrNull()
                        if (bytes != null) {
                            thumbnailStore.save(message.contentId, message.slideIndex, bytes)
                        }
                    }
            }
            Protocol.TYPE_FILE_READY -> if (!_isPresenter.value) {
                runCatching { json.decodeFromString<FileReadyMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { message ->
                        val waiter = synchronized(ackLock) { readyWaiters[message.transferId] }
                        waiter?.complete(message)
                    }
            }
            Protocol.TYPE_ERROR -> if (!_isPresenter.value) _transferError.tryEmit(payload.decodeToString())
        }
    }

    private fun applyState(msg: StateMessage): Boolean {
        if (msg.contentType == "NONE") {
            if (msg.contentId.isNotEmpty() || msg.slideCount != 0 || msg.slideIndex != 0) return false
            projectionState.close()
            projectionState.setBackground(msg.backgroundId)
            projectionState.setBlack(msg.black)
            return true
        }
        val content = when (msg.contentType) {
            "SONG" -> msg.song?.let { ProjectionContent.SongContent(it) }
            "PDF", "PPTX" -> msg.file?.takeIf { it.contentType?.wire == msg.contentType }?.let { ProjectionContent.DeckContent(it) }
            "IMAGE" -> msg.file?.takeIf { it.contentType == ContentType.IMAGE }?.let { ProjectionContent.ImageContent(it) }
            else -> null
        } ?: return false
        if (content.contentId() != msg.contentId || msg.slideCount < 1) return false
        projectionState.open(content, msg.slideIndex.coerceAtLeast(0))
        projectionState.setBackground(msg.backgroundId)
        projectionState.setBlack(msg.black)
        if (content is ProjectionContent.SongContent) projectionState.setTextScale(msg.textScale.coerceIn(1f, 1.3f))
        return true
    }

    private fun handleCommand(msg: CommandMessage) {
        val command = msg.toCommand() ?: return
        val result = command.applyTo(
            projectionState,
            songRepository.songs.value,
            contentRepository.files.value
        )
        // Solo la canción ausente se avisa al remoto: es el error que antes se
        // traducía a TYPE_ERROR. Un archivo ausente se ignora, igual que antes.
        if (result == CommandResult.SongMissing) {
            val target = link
            scope.launch {
                send(Protocol.TYPE_ERROR, "Esta canción no está en el presentador.".encodeToByteArray(), target)
            }
        }
    }

    // ------------------------------------------------------------------
    // Transferencia de archivos (remoto -> presentador)
    // ------------------------------------------------------------------

    fun sendFile(file: ImportedFile) {
        val source = File(file.path)
        val target = link
        if (target == null || _state.value != ConnectionState.CONNECTED || !source.isFile) {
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
                    if (link === target) ready.fileId?.let { sendCommand(Command.SelectFile(it)) }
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
                if (link === target) sendCommand(Command.SelectFile(done.fileId))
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

    private fun handleFileOffer(msg: FileOfferMessage) {
        val target = link ?: return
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
        if (link !== target) {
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

    private fun handleFileChunk(payload: ByteArray) {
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

    private fun handleFileEnd(msg: FileEndMessage) {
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

    private fun handleFileAbort(msg: FileEndMessage) {
        val transfer = removeIncoming(msg.transferId)
        transfer?.temp?.delete()
        if (transfer != null) {
            _transferError.tryEmit("El remoto canceló el envío de «${transfer.offer.name}».")
        }
    }

    private fun handleFileDone(msg: FileDoneMessage) {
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

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    private fun startKeepAlive() {
        keepAliveJob?.cancel()
        keepAliveJob = scope.launch {
            while (isActive) {
                delay(5000)
                send(Protocol.TYPE_PING, ByteArray(0))
            }
        }
    }

    private fun readFully(input: InputStream, size: Int): ByteArray {
        val buffer = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val read = input.read(buffer, offset, size - offset)
            if (read < 0) return buffer.copyOf(offset)
            offset += read
        }
        return buffer
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }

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

    /** Estado de un archivo que está llegando al presentador (para la UI). */
    data class IncomingUi(
        val transferId: String,
        val name: String,
        val size: Long,
        val progress: Float
    )
}
