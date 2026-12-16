package com.frc.multimedia.connection

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frc.multimedia.core.model.ConnectionState
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.core.model.Song
import com.frc.multimedia.data.catalog.SongRepository
import com.frc.multimedia.data.content.ContentLimits
import com.frc.multimedia.data.content.ContentRepository
import com.frc.multimedia.data.projection.ProjectionState
import com.frc.multimedia.data.thumbnail.ThumbnailStore
import com.frc.multimedia.util.sha256
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class ConnectionReadinessTest {
    private lateinit var directory: File
    private lateinit var manager: ConnectionManager
    private lateinit var contentRepository: ContentRepository
    private val projection = ProjectionState()
    private val json = Json { encodeDefaults = true }
    private val idle = StateMessage("NONE", "", "", 0, 0, "celeste", false)
    private val song = Song("test", title = "Prueba", stanzas = listOf(listOf("Estrofa")))

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        directory = Files.createTempDirectory(app.cacheDir.toPath(), "connection-test-").toFile()
        val context = object : ContextWrapper(app) {
            override fun getFilesDir(): File = directory
            override fun getCacheDir(): File = directory
        }
        contentRepository = ContentRepository(context)
        manager = ConnectionManager(context, projection, SongRepository(context), contentRepository, ThumbnailStore(context))
        manager.bluetoothEnabled = false
    }

    @After
    fun tearDown() {
        manager.stop()
        directory.deleteRecursively()
    }

    @Test
    fun remotoConfirmaLaConexionAlRecibirUnEstadoValido() = runBlocking {
        Peer().use { peer ->
            manager.attachLink(peer.link, isServer = false)
            assertEquals(Protocol.TYPE_HELLO, peer.readFrame().first)
            assertEquals(ConnectionState.CONNECTING, manager.state.value)
            val active = StateMessage("SONG", song.id, song.title, 1, 2, "morado", true, song = song)
            peer.writeFrame(Protocol.TYPE_STATE, json.encodeToString(active))
            awaitState(ConnectionState.CONNECTED)
            assertEquals(song.id, projection.content.value?.contentId())
            assertEquals(1, projection.slideIndex.value)
            assertEquals(true, projection.black.value)
        }
    }

    @Test
    fun aceptaUnPresentadorEnReposo() = runBlocking {
        Peer().use { peer ->
            manager.attachLink(peer.link, isServer = false)
            peer.readFrame()
            peer.writeFrame(Protocol.TYPE_STATE, json.encodeToString(idle))
            awaitState(ConnectionState.CONNECTED)
            assertNull(projection.content.value)
        }
    }

    @Test
    fun estadoMalformadoOIncoherenteNoConfirmaElEnlace() = runBlocking {
        manager.handshakeTimeoutMillis = 750
        Peer().use { peer ->
            manager.attachLink(peer.link, isServer = false)
            peer.readFrame()
            peer.writeFrame(Protocol.TYPE_STATE, "{invalido")
            peer.writeFrame(Protocol.TYPE_STATE, json.encodeToString(idle.copy(contentType = "SONG")))
            peer.writeFrame(Protocol.TYPE_STATE, json.encodeToString(idle.copy(contentId = "incoherente")))
            awaitState(ConnectionState.ERROR)
            assertNull(projection.content.value)
            assertEquals(-1, peer.readByte())
        }
    }

    @Test
    fun presentadorEsperaUnSaludoCompatibleAntesDeEjecutarComandos() = runBlocking {
        Peer().use { peer ->
            projection.open(ProjectionContent.SongContent(song))
            manager.attachLink(peer.link, isServer = true)
            peer.writeFrame(Protocol.TYPE_HELLO, json.encodeToString(HelloMessage(appVersion = Protocol.VERSION + 1)))
            peer.writeFrame(Protocol.TYPE_CMD, json.encodeToString(CommandMessage("NEXT")))
            peer.writeFrame(Protocol.TYPE_HELLO, json.encodeToString(HelloMessage()))

            awaitState(ConnectionState.CONNECTED)
            val (type, payload) = peer.readFrame()
            assertEquals(Protocol.TYPE_STATE, type)
            assertEquals(0, json.decodeFromString<StateMessage>(payload).slideIndex)
            peer.writeFrame(Protocol.TYPE_CMD, json.encodeToString(CommandMessage("NEXT")))
            assertEquals(1, withTimeout(3000) { projection.slideIndex.first { it == 1 } })
        }
    }

    @Test
    fun cancelarDuranteLaConfirmacionCierraElSocketYElTemporizador() = runBlocking {
        manager.handshakeTimeoutMillis = 600
        Peer().use { peer ->
            manager.attachLink(peer.link, isServer = false)
            peer.readFrame()
            manager.cancelReconnect()
            assertEquals(-1, peer.readByte())
            delay(650)
            assertEquals(ConnectionState.DISCONNECTED, manager.state.value)
        }
    }

    @Test
    fun reanudaLaConexionCuandoBluetoothVuelve() = runBlocking {
        val bluetoothOn = AtomicBoolean(false)
        val paused = CompletableDeferred<Unit>()
        val attempt = CompletableDeferred<Unit>()
        manager.bluetoothReadyForReconnect = {
            bluetoothOn.get().also { if (!it) paused.complete(Unit) }
        }
        Peer().use { second ->
            manager.setReconnectActionForTest {
                manager.attachLink(second.link, isServer = false)
                attempt.complete(Unit)
            }
            Peer().use { first -> confirmIdle(first) }

            withTimeout(3000) { paused.await() }
            assertEquals(ConnectionState.DISCONNECTED, manager.state.value)
            withTimeout(3000) { manager.reconnectMessage.first { it?.contains("Activa Bluetooth") == true } }
            assertNull(withTimeoutOrNull(250) { attempt.await() })
            bluetoothOn.set(true)
            withTimeout(4500) { attempt.await() }
            assertEquals(Protocol.TYPE_HELLO, second.readFrame().first)
            second.writeFrame(Protocol.TYPE_STATE, json.encodeToString(idle))
            awaitState(ConnectionState.CONNECTED)
        }
    }

    @Test
    fun desconectarMientrasBluetoothEstaApagadoCancelaElReintento() = runBlocking {
        val bluetoothOn = AtomicBoolean(false)
        val paused = CompletableDeferred<Unit>()
        val attempt = CompletableDeferred<Unit>()
        manager.bluetoothReadyForReconnect = {
            bluetoothOn.get().also { if (!it) paused.complete(Unit) }
        }
        manager.setReconnectActionForTest { attempt.complete(Unit) }
        Peer().use { peer -> confirmIdle(peer) }
        withTimeout(3000) { paused.await() }
        manager.disconnect()
        bluetoothOn.set(true)
        assertNull(withTimeoutOrNull(2300) { attempt.await() })
        assertEquals(ConnectionState.DISCONNECTED, manager.state.value)
        assertNull(manager.reconnectMessage.value)
    }

    @Test
    fun unaTransferenciaInterrumpidaSeLimpiaYSePuedeReenviar() = runBlocking {
        projection.open(ProjectionContent.SongContent(song), startIndex = 1)
        val bytes = ByteArrayOutputStream().use { output ->
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            try {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                output.toByteArray()
            } finally {
                bitmap.recycle()
            }
        }
        val hash = sha256(ByteArrayInputStream(bytes))
        val offer = FileOfferMessage("primer-envio", "imagen.png", "IMAGE", bytes.size.toLong(), 1, hash)
        val tempDir = File(directory, "incoming")

        Peer().use { peer ->
            connectPresenter(peer)
            peer.writeFrame(Protocol.TYPE_FILE_OFFER, json.encodeToString(offer))
            assertTrue(json.decodeFromString<FileReadyMessage>(peer.readPayload(Protocol.TYPE_FILE_READY)).ready)
            val half = bytes.size / 2
            peer.writeFrame(Protocol.TYPE_FILE_CHUNK, Frames.encodeChunk(offer.transferId, 0, bytes, half))
            val ack = json.decodeFromString<FileAckMessage>(peer.readPayload(Protocol.TYPE_FILE_ACK))
            assertEquals(half.toLong(), ack.offset)
            assertEquals(half.toLong(), tempDir.listFiles()?.single()?.length())
        }
        awaitState(ConnectionState.DISCONNECTED)
        assertTrue(tempDir.listFiles().orEmpty().isEmpty())
        assertTrue(manager.incoming.value.isEmpty())
        assertTrue(contentRepository.files.value.isEmpty())
        assertEquals(song.id, projection.content.value?.contentId())
        assertEquals(1, projection.slideIndex.value)

        Peer().use { peer ->
            connectPresenter(peer)
            val retry = offer.copy(transferId = "reenvio")
            peer.writeFrame(Protocol.TYPE_FILE_OFFER, json.encodeToString(retry))
            assertTrue(json.decodeFromString<FileReadyMessage>(peer.readPayload(Protocol.TYPE_FILE_READY)).ready)
            peer.writeFrame(Protocol.TYPE_FILE_CHUNK, Frames.encodeChunk(retry.transferId, 0, bytes, bytes.size))
            peer.readPayload(Protocol.TYPE_FILE_ACK)
            peer.writeFrame(Protocol.TYPE_FILE_END, json.encodeToString(FileEndMessage(retry.transferId)))
            val done = json.decodeFromString<FileDoneMessage>(peer.readPayload(Protocol.TYPE_FILE_DONE))
            assertTrue(done.success)
            val imported = contentRepository.files.value.single()
            assertEquals(imported.id, done.fileId)
            assertEquals(hash, imported.hash)
            peer.writeFrame(Protocol.TYPE_FILE_OFFER, json.encodeToString(offer.copy(transferId = "mismo-archivo")))
            val duplicate = json.decodeFromString<FileReadyMessage>(peer.readPayload(Protocol.TYPE_FILE_READY))
            assertEquals(FileReadyMessage("mismo-archivo", ready = false, fileId = imported.id), duplicate)
            assertEquals(1, contentRepository.files.value.size)
        }
    }

    @Test
    fun unaOfertaMayorQueElMaximoSeRechazaSinPedirDatos() = runBlocking {
        val hash = sha256(ByteArrayInputStream(ByteArray(16)))
        val offer = FileOfferMessage(
            "demasiado-grande", "enorme.pdf", "PDF", ContentLimits.MAX_FILE_BYTES + 1, 1, hash
        )
        Peer().use { peer ->
            connectPresenter(peer)
            peer.writeFrame(Protocol.TYPE_FILE_OFFER, json.encodeToString(offer))
            // Lo primero (y único) que contesta es FILE_DONE con el motivo; nunca FILE_READY.
            val types = mutableListOf<Int>()
            var done: FileDoneMessage? = null
            while (done == null) {
                val (type, payload) = peer.readFrame()
                types += type
                if (type == Protocol.TYPE_FILE_DONE) done = json.decodeFromString<FileDoneMessage>(payload)
            }
            assertTrue(!done.success)
            assertEquals(ContentLimits.tooLargeMessage, done.error)
            assertTrue(Protocol.TYPE_FILE_READY !in types)
            assertTrue(manager.incoming.value.isEmpty())
            assertTrue(File(directory, "incoming").listFiles().orEmpty().isEmpty())
            assertTrue(contentRepository.files.value.isEmpty())
            // La conexión sigue viva: un rechazo no es un error de enlace.
            assertEquals(ConnectionState.CONNECTED, manager.state.value)
        }
    }

    @Test
    fun unaOfertaDentroDelLimiteSeAcepta() = runBlocking {
        val hash = sha256(ByteArrayInputStream(ByteArray(16)))
        val offer = FileOfferMessage("dentro-del-limite", "pequeno.pdf", "PDF", 1024, 1, hash)
        Peer().use { peer ->
            connectPresenter(peer)
            peer.writeFrame(Protocol.TYPE_FILE_OFFER, json.encodeToString(offer))
            assertTrue(json.decodeFromString<FileReadyMessage>(peer.readPayload(Protocol.TYPE_FILE_READY)).ready)
        }
    }

    @Test
    fun elRemotoNoEnviaUnArchivoMayorQueElMaximo() = runBlocking {
        // Archivo disperso: ocupa casi nada en disco pero mide más que el máximo.
        val big = File(directory, "enorme.pdf")
        java.io.RandomAccessFile(big, "rw").use { it.setLength(ContentLimits.MAX_FILE_BYTES + 1) }
        val file = ImportedFile("id", "enorme.pdf", "PDF", big.path, size = big.length())
        Peer().use { peer ->
            confirmIdle(peer)
            val error = CompletableDeferred<String>()
            // UNDISPATCHED: el flujo no repite emisiones; hay que estar suscrito antes de enviar.
            val collector = launch(start = CoroutineStart.UNDISPATCHED) { error.complete(manager.transferError.first()) }
            manager.sendFile(file)
            val message = withTimeout(4000) { error.await() }
            collector.cancel()
            assertTrue(message, message.contains(ContentLimits.tooLargeMessage))
            // No llegó ninguna oferta al presentador.
            assertEquals(ConnectionState.CONNECTED, manager.state.value)
        }
    }

    @Test
    fun unaTramaMayorQueElMaximoCortaLaConexion() = runBlocking {
        Peer().use { peer ->
            connectPresenter(peer)
            peer.writeRawHeader(Protocol.MAX_FRAME + 1, Protocol.TYPE_CMD)
            awaitState(ConnectionState.DISCONNECTED)
        }
    }

    private suspend fun connectPresenter(peer: Peer) {
        manager.attachLink(peer.link, isServer = true)
        peer.writeFrame(Protocol.TYPE_HELLO, json.encodeToString(HelloMessage()))
        awaitState(ConnectionState.CONNECTED)
        peer.readPayload(Protocol.TYPE_STATE)
    }

    private suspend fun confirmIdle(peer: Peer) {
        manager.attachLink(peer.link, isServer = false)
        peer.readFrame()
        peer.writeFrame(Protocol.TYPE_STATE, json.encodeToString(idle))
        awaitState(ConnectionState.CONNECTED)
    }

    private suspend fun awaitState(expected: ConnectionState) {
        withTimeout(4000) { manager.state.first { it == expected } }
    }

    private class Peer : AutoCloseable {
        private val connection = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            Socket(InetAddress.getLoopbackAddress(), server.localPort) to server.accept()
        }
        private val client = connection.first
        private val peer = connection.second.apply { soTimeout = 4000 }
        private val input = DataInputStream(peer.getInputStream())
        private val output = DataOutputStream(peer.getOutputStream())

        val link: Link = object : Link {
            override val input get() = client.getInputStream()
            override val output get() = client.getOutputStream()
            override val peerName = "Prueba local"
            override fun close() = client.close()
        }

        fun readFrame(): Pair<Int, String> {
            val size = input.readInt()
            val type = input.readUnsignedByte()
            val bytes = ByteArray(size)
            input.readFully(bytes)
            return type to bytes.decodeToString()
        }

        fun readByte(): Int = input.read()

        fun readPayload(type: Int): String {
            repeat(8) {
                val (receivedType, payload) = readFrame()
                if (receivedType == type) return payload
            }
            throw AssertionError("No se recibió la trama $type")
        }

        fun writeRawHeader(length: Int, type: Int) {
            output.write(Frames.header(length, type))
            output.flush()
        }

        fun writeFrame(type: Int, payload: String) = writeFrame(type, payload.encodeToByteArray())

        fun writeFrame(type: Int, payload: ByteArray) {
            output.write(Frames.header(payload.size, type))
            output.write(payload)
            output.flush()
        }

        override fun close() {
            peer.close()
            client.close()
        }
    }
}
