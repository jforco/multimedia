package com.frc.multimedia.connection

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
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
import com.frc.multimedia.data.projection.ProjectionState
import com.frc.multimedia.data.projection.applyTo
import com.frc.multimedia.data.thumbnail.ThumbnailStore
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.InputStream
import java.io.IOException
import java.util.UUID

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
    private val thumbnailStore: ThumbnailStore,
    val trustedRemote: TrustedRemoteStore = TrustedRemoteStore(context)
) {
    private val json = AdoroJson.wire
    private val adapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()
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

    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    /** Hay un control remoto conectado (o simulación). */
    val remoteConnected: StateFlow<Boolean> = state
        .map { it == ConnectionState.CONNECTED }
        .stateIn(scope, SharingStarted.Eagerly, false)

    private val _remoteDevice = MutableStateFlow<String?>(null)
    val remoteDevice: StateFlow<String?> = _remoteDevice.asStateFlow()

    private val _isPresenter = MutableStateFlow(false)
    val isPresenter: StateFlow<Boolean> = _isPresenter.asStateFlow()

    val transferProgress: StateFlow<Map<String, Float>> get() = fileTransfer.transferProgress

    /** Progreso de los archivos que llegan al presentador. */
    val incoming: StateFlow<List<IncomingUi>> get() = fileTransfer.incoming

    /** Avisos de fallo (transferencias, errores) para mostrar en la interfaz. */
    val transferError: SharedFlow<String> get() = fileTransfer.transferError

    /** Avisos de seguridad para el presentador (un remoto no vinculado intentó conectar). */
    private val _connectionNotice = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val connectionNotice: SharedFlow<String> = _connectionNotice.asSharedFlow()
    @Volatile private var lastRejectedAt = 0L

    /** Texto del reintento de conexión (control remoto). */
    private val _reconnectMessage = MutableStateFlow<String?>(null)
    val reconnectMessage: StateFlow<String?> = _reconnectMessage.asStateFlow()

    /** Reintentos de la última conexión (lo ajusta el presentador). */
    @Volatile
    var autoReconnect: Boolean = true

    @Volatile
    private var reconnectJob: Job? = null
    @Volatile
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

    @Volatile
    private var reconnectAttempt = 0

    @Volatile
    private var serverSocket: BluetoothServerSocket? = null
    @Volatile
    private var serverJob: Job? = null

    @Volatile
    private var link: Link? = null
    private val linkLock = Any()

    @Volatile
    private var shuttingDown = false

    private val fileTransfer = FileTransfer(
        context = context,
        scope = scope,
        contentRepository = contentRepository,
        send = { type, payload, target -> send(type, payload, target) },
        currentLink = { link },
        isConnected = { _state.value == ConnectionState.CONNECTED },
        selectFile = { fileId -> sendCommand(Command.SelectFile(fileId)) }
    )

    @Volatile
    private var readerJob: Job? = null

    @Volatile
    private var handshakeJob: Job? = null

    @Volatile
    private var keepAliveJob: Job? = null

    @Volatile
    private var stateObserverJob: Job? = null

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
        fileTransfer.onDisconnected()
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
                        Log.w("AdoroConnection", "Intento de reconexión $reconnectAttempt fallido: ${e.javaClass.simpleName}: ${e.message}")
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
        if (!Frames.isValidLength(payload.size)) {
            // El otro extremo cortaría la conexión: mejor no enviarla.
            Log.e("AdoroConnection", "Trama de tipo $type descartada: ${payload.size} bytes superan el máximo")
            return false
        }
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
                    if (!Frames.isValidLength(length)) break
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

    /** Corta a un remoto que no es el vinculado y avisa (como mucho una vez por minuto). */
    private fun rejectRemote(current: Link) {
        val name = current.peerName ?: "un teléfono"
        val now = System.currentTimeMillis()
        if (now - lastRejectedAt > 60_000) {
            lastRejectedAt = now
            _connectionNotice.tryEmit(
                "Se rechazó la conexión de «$name»: este presentador solo acepta a su remoto vinculado. " +
                    "Para cambiarlo, ve a Ajustes → Olvidar remoto."
            )
        }
        disconnectInternal(manual = true, expectedLink = current)
    }

    private fun handleMessage(current: Link, type: Int, payload: ByteArray) {
        if (link !== current) return
        if (type == Protocol.TYPE_HELLO && _isPresenter.value) {
            val hello = runCatching { json.decodeFromString<HelloMessage>(payload.decodeToString()) }.getOrNull()
            if (hello?.appVersion == Protocol.VERSION) {
                val address = current.peerAddress
                when (decideRemote(trustedRemote.remote.value?.address, address)) {
                    RemoteDecision.REJECT -> {
                        rejectRemote(current)
                        return
                    }
                    RemoteDecision.TRUST_NEW -> trustedRemote.trust(address!!, current.peerName)
                    RemoteDecision.ACCEPT -> Unit
                }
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
                    .getOrNull()?.let { fileTransfer.handleOffer(it) }
            }
            Protocol.TYPE_FILE_CHUNK -> if (_isPresenter.value) fileTransfer.handleChunk(payload)
            Protocol.TYPE_FILE_ACK -> if (!_isPresenter.value) {
                runCatching { json.decodeFromString<FileAckMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { fileTransfer.handleAck(it) }
            }
            Protocol.TYPE_FILE_END -> if (_isPresenter.value) {
                runCatching { json.decodeFromString<FileEndMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { fileTransfer.handleEnd(it) }
            }
            Protocol.TYPE_FILE_ABORT -> if (_isPresenter.value) {
                runCatching { json.decodeFromString<FileEndMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { fileTransfer.handleAbort(it) }
            }
            Protocol.TYPE_FILE_DONE -> if (!_isPresenter.value) {
                runCatching { json.decodeFromString<FileDoneMessage>(payload.decodeToString()) }
                    .getOrNull()?.let { fileTransfer.handleDone(it) }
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
                    .getOrNull()?.let { fileTransfer.handleReady(it) }
            }
            Protocol.TYPE_ERROR -> if (!_isPresenter.value) fileTransfer.reportError(payload.decodeToString())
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
    // Transferencia de archivos: ver FileTransfer
    // ------------------------------------------------------------------

    fun sendFile(file: ImportedFile) = fileTransfer.sendFile(file)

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



}
