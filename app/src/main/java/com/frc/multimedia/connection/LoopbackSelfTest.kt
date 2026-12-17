package com.frc.multimedia.connection

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.frc.multimedia.core.model.Command
import com.frc.multimedia.core.model.ConnectionState
import com.frc.multimedia.core.model.ContentType
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.core.model.Song
import com.frc.multimedia.data.catalog.SongRepository
import com.frc.multimedia.data.content.ContentRepository
import com.frc.multimedia.data.projection.ProjectionState
import com.frc.multimedia.data.thumbnail.ThumbnailStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID

/**
 * Prueba de bucle local del protocolo presentador ↔ remoto.
 *
 * Levanta dos instancias de [ConnectionManager] unidas por un socket TCP en
 * localhost (mismas tramas, comandos, miniaturas y transferencias que por
 * Bluetooth) para poder verificar el protocolo completo en un solo teléfono,
 * sin depender de un segundo dispositivo.
 */
class LoopbackSelfTest(
    private val context: Context,
    private val songRepository: SongRepository,
    private val contentRepository: ContentRepository
) {

    data class Step(val name: String, val ok: Boolean, val detail: String)

    private val steps = mutableListOf<Step>()

    suspend fun run(): List<Step> = withContext(Dispatchers.IO) {
        steps.clear()
        val presenterState = ProjectionState()
        val remoteState = ProjectionState()
        val presenterStore = ThumbnailStore(context)
        val remoteStore = ThumbnailStore(context)
        val presenter = ConnectionManager(
            context, presenterState, songRepository, contentRepository, presenterStore
        )
        val remote = ConnectionManager(
            context, remoteState, songRepository, contentRepository, remoteStore
        )
        presenter.bluetoothEnabled = false
        remote.bluetoothEnabled = false

        var serverSocket: ServerSocket? = null
        var testImage: ImportedFile? = null
        try {
            testImage = createTestImage()
            serverSocket = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
            val port = serverSocket.localPort
            val client = Socket(InetAddress.getLoopbackAddress(), port)
            val accepted = serverSocket.accept()
            // Igual que con RFCOMM: tras aceptar un remoto se cierra el servidor.
            serverSocket.close()
            serverSocket = null

            presenter.attachLink(TcpLink(accepted), isServer = true)
            remote.attachLink(TcpLink(client), isServer = false)
            val connected = waitFor {
                presenter.state.value == ConnectionState.CONNECTED && remote.state.value == ConnectionState.CONNECTED
            }
            steps += Step("Enlace local", connected,
                if (connected) "Presentador y remoto conectados" else "El enlace local no se confirmó")

            checkStateSync(presenterState, remoteState)
            checkCommands(remote, presenterState, remoteState)
            checkThumbnails(presenterState, remoteStore, testImage)
            checkFileTransfer(remote, presenter, presenterState, contentRepository, testImage)
            checkSingleRemote(port)
            checkReconnection(presenter, remote, presenterState, remoteState)
            checkAutoReconnect(presenter, remote, remoteState)
        } catch (e: Exception) {
            steps += Step("Ejecución", false, e.message ?: e.javaClass.simpleName)
            Log.e("AdoroLoop", "Fallo en la prueba local", e)
        } finally {
            try { presenter.stop() } catch (_: Exception) {}
            try { remote.stop() } catch (_: Exception) {}
            try { serverSocket?.close() } catch (_: Exception) {}
            testImage?.let { File(it.path).delete() }
        }
        steps.toList()
    }

    // ------------------------------------------------------------------

    private suspend fun checkStateSync(
        presenterState: ProjectionState,
        remoteState: ProjectionState
    ) {
        val song = Song(id = "diagnostico", number = "1", title = "Prueba de proyección",
            stanzas = listOf(listOf("Primera estrofa"), listOf("Segunda estrofa")))
        presenterState.open(ProjectionContent.SongContent(song))
        val ok = waitFor { remoteState.content.value is ProjectionContent.SongContent } &&
            (remoteState.content.value as? ProjectionContent.SongContent)?.song?.id == song.id
        steps += Step(
            "Sincronización de estado",
            ok,
            if (ok) "El remoto recibió «${song.title}»" else "El remoto no recibió la canción"
        )
    }

    private suspend fun checkCommands(
        remote: ConnectionManager,
        presenterState: ProjectionState,
        remoteState: ProjectionState
    ) {
        val results = mutableListOf<String>()

        remote.sendCommand(Command.Next)
        val nextOk = waitFor { presenterState.slideIndex.value == 1 }
        results += if (nextOk) "Siguiente" else "Siguiente falló"

        remote.sendCommand(Command.Goto(2))
        val gotoOk = waitFor { presenterState.slideIndex.value == 2 }
        results += if (gotoOk) "Ir a" else "Ir a falló"

        remote.sendCommand(Command.Black)
        val blackOk = waitFor { presenterState.black.value }
        results += if (blackOk) "Pantalla negra" else "Pantalla negra falló"

        remote.sendCommand(Command.Previous)
        val blackHeld = waitFor { remoteState.slideIndex.value == 1 && remoteState.black.value }
        results += if (blackHeld) "Navegación en negro" else "Navegación en negro falló"

        remote.sendCommand(Command.Unblack)
        val unblackOk = waitFor { !presenterState.black.value }
        results += if (unblackOk) "Quitar negro" else "Quitar negro falló"

        remote.sendCommand(Command.SetBackground("morado"))
        val bgOk = waitFor { presenterState.backgroundId.value == "morado" }
        results += if (bgOk) "Fondo" else "Fondo falló"

        presenterState.setTextScale(1.3f)
        val sizeOk = waitFor { remoteState.textScale.value == 1.3f }
        results += if (sizeOk) "Tamaño de letra" else "Tamaño de letra falló"

        val echoOk = waitFor { remoteState.slideIndex.value == presenterState.slideIndex.value }
        results += if (echoOk) "Estado devuelto" else "Estado devuelto falló"

        steps += Step("Comandos del remoto", results.none { it.contains("falló") }, results.joinToString(" · "))
    }

    private suspend fun checkThumbnails(
        presenterState: ProjectionState,
        remoteStore: ThumbnailStore,
        testImage: ImportedFile?
    ) {
        // Se usa una imagen ya importada si la hay; si no, la imagen de prueba.
        val image = contentRepository.files.value.firstOrNull { it.contentType == ContentType.IMAGE }
            ?: testImage
        if (image == null) {
            steps += Step("Miniatura al remoto", false, "No hay imágenes para probar")
            return
        }
        val before = remoteStore.version.value
        presenterState.open(ProjectionContent.ImageContent(image))
        val ok = waitFor(4000) { remoteStore.version.value > before }
        steps += Step(
            "Miniatura al remoto",
            ok,
            if (ok) "El remoto recibió la miniatura de «${image.name}»"
            else "El remoto no recibió miniatura"
        )
    }

    private suspend fun checkFileTransfer(
        remote: ConnectionManager,
        presenter: ConnectionManager,
        presenterState: ProjectionState,
        repository: ContentRepository,
        testImage: ImportedFile?
    ) {
        val remoteFile = checkNotNull(testImage) { "No se pudo crear el archivo de prueba" }
        val name = remoteFile.name
        val started = System.currentTimeMillis()
        val sawProgress = coroutineScope {
            val receive = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeoutOrNull(6000) { presenter.incoming.first { list -> list.any { it.name == name } } }
            }
            remote.sendFile(remoteFile)
            receive.await() != null
        }
        val ok = waitFor(8000) { repository.files.value.any { it.name == name } }
        val received = repository.files.value.firstOrNull { it.name == name }
        val sizeKb = File(remoteFile.path).length() / 1024
        val seconds = (System.currentTimeMillis() - started) / 1000.0
        val opened = received != null && waitFor(3000) { presenterState.content.value?.contentId() == received.id }
        steps += Step(
            "Transferencia de archivo",
            ok,
            if (ok) "Se transfirieron $sizeKb KB en ${"%.1f".format(com.frc.multimedia.util.UiLocale, seconds)} s"
            else "No se completó la transferencia"
        )
        steps += Step(
            "Progreso en el presentador",
            sawProgress && presenter.incoming.value.isEmpty(),
            if (sawProgress) "El presentador mostró el avance y lo cerró al terminar"
            else "El presentador no mostró el avance"
        )
        steps += Step("Apertura automática", opened,
            if (opened) "El presentador abrió el archivo recibido" else "El presentador no abrió el archivo recibido")

        // Segundo envío del mismo archivo: el presentador ya lo tiene, así que
        // no debe volver a copiarlo ni a recibirlo por Bluetooth.
        val copiesBefore = repository.files.value.count { it.name == name }
        presenterState.close()
        remote.sendFile(remoteFile)
        val reused = received != null && waitFor(6000) {
            repository.files.value.count { it.name == name } == copiesBefore &&
                presenterState.content.value?.contentId() == received.id
        }
        val copiesAfter = repository.files.value.count { it.name == name }
        steps += Step(
            "Reenvío sin duplicar",
            reused && copiesAfter == copiesBefore,
            if (reused && copiesAfter == copiesBefore) {
                "El presentador ya lo tenía: no se volvió a copiar ni a enviar"
            } else {
                "Se generaron $copiesAfter copias (había $copiesBefore)"
            }
        )

        repository.files.value.firstOrNull { it.name == name }?.let { repository.delete(it) }
        File(remoteFile.path).delete()
    }

    private suspend fun checkSingleRemote(port: Int) {
        val rejected = withTimeoutOrNull(1500) {
            try {
                Socket(InetAddress.getLoopbackAddress(), port).close()
                false
            } catch (e: Exception) {
                true
            }
        } ?: true
        steps += Step(
            "Un solo remoto",
            rejected,
            if (rejected) "Una segunda conexión fue rechazada" else "Se aceptó una segunda conexión"
        )
    }

    private suspend fun checkReconnection(
        presenter: ConnectionManager,
        remote: ConnectionManager,
        presenterState: ProjectionState,
        remoteState: ProjectionState
    ) {
        presenter.disconnect()
        remote.disconnect()
        delay(300)
        val serverSocket = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val client = Socket(InetAddress.getLoopbackAddress(), serverSocket.localPort)
        val accepted = serverSocket.accept()
        serverSocket.close()
        presenter.attachLink(TcpLink(accepted), isServer = true)
        remote.attachLink(TcpLink(client), isServer = false)
        val song = Song(id = "diagnostico-reconexion", number = "2", title = "Prueba tras reconectar")
        presenterState.open(ProjectionContent.SongContent(song))
        val ok = waitFor { remoteState.content.value?.contentId() == song.id }
        steps += Step(
            "Reconexión",
            ok,
            if (ok) "Tras reconectar se volvió a sincronizar el estado"
            else "La reconexión no sincronizó el estado"
        )
    }

    private suspend fun checkAutoReconnect(
        presenter: ConnectionManager,
        remote: ConnectionManager,
        remoteState: ProjectionState
    ) {
        val expectedId = remoteState.content.value?.contentId()
        val originalBluetoothCheck = remote.bluetoothReadyForReconnect
        remote.bluetoothReadyForReconnect = { true }
        remote.setReconnectActionForTest {
            ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
                val client = Socket(InetAddress.getLoopbackAddress(), server.localPort)
                presenter.attachLink(TcpLink(server.accept()), isServer = true)
                remote.attachLink(TcpLink(client), isServer = false)
            }
        }
        remote.simulateLinkLostForTest()
        remoteState.close()
        val ok = expectedId != null && waitFor(4000) {
            remote.state.value == ConnectionState.CONNECTED && remoteState.content.value?.contentId() == expectedId
        }
        steps += Step(
            "Reconexión automática",
            ok,
            if (ok) "El remoto recuperó la conexión y el contenido"
            else "El remoto no recuperó la conexión o el contenido"
        )
        remote.setReconnectActionForTest(null)
        remote.bluetoothReadyForReconnect = originalBluetoothCheck
    }

    // ------------------------------------------------------------------

    private fun createTestImage(): ImportedFile? {
        return try {
            val name = "prueba_transferencia_${System.currentTimeMillis()}.png"
            val bitmap = Bitmap.createBitmap(700, 700, Bitmap.Config.ARGB_8888)
            val random = java.util.Random(7)
            val pixels = IntArray(700 * 700)
            for (i in pixels.indices) {
                pixels[i] = (0xFF shl 24) or (random.nextInt(0xFFFFFF))
            }
            bitmap.setPixels(pixels, 0, 700, 0, 0, 700, 700)
            val file = File(context.cacheDir, name)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
            bitmap.recycle()
            ImportedFile(
                id = UUID.randomUUID().toString(),
                name = name,
                type = ContentType.IMAGE.wire,
                path = file.absolutePath,
                addedAt = System.currentTimeMillis(),
                slideCount = 1
            )
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun waitFor(timeoutMs: Long = 2500, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            delay(40)
        }
        return condition()
    }
}

private class TcpLink(private val socket: Socket) : Link {
    override val input: InputStream get() = socket.getInputStream()
    override val output: OutputStream get() = socket.getOutputStream()
    override val peerName: String? get() = "bucle local"
    override fun close() {
        runCatching { socket.close() }
    }
}
