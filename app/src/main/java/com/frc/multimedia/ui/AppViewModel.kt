package com.frc.multimedia.ui

import android.app.Application
import android.bluetooth.BluetoothDevice
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.frc.multimedia.AdoroApp
import com.frc.multimedia.connection.LoopbackSelfTest
import com.frc.multimedia.connection.TrustedRemote
import com.frc.multimedia.content.song.Slides
import com.frc.multimedia.core.model.AppSettings
import com.frc.multimedia.core.model.Command
import com.frc.multimedia.core.model.CommandResult
import com.frc.multimedia.core.model.ContentType
import com.frc.multimedia.core.model.IdleMode
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.ProjectorFormat
import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.core.model.Role
import com.frc.multimedia.core.model.Song
import com.frc.multimedia.core.model.TextSize
import com.frc.multimedia.core.model.scale
import com.frc.multimedia.data.AppContainer
import com.frc.multimedia.data.projection.applyTo
import com.frc.multimedia.util.FileInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val container: AppContainer = (application as AdoroApp).container

    val songRepository = container.songRepository
    val contentRepository = container.contentRepository
    val settingsRepository = container.settingsRepository
    val projection = container.projectionState
    val projectorInfo = container.projectorState.info
    private val connectionManager = container.connectionManager
    val thumbnails = container.thumbnailStore

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val songs = songRepository.songs
    val contentFiles = contentRepository.files

    /** Si el catálogo y la biblioteca se pudieron leer (lo observa la portada). */
    val catalogReadable: StateFlow<Boolean> = songRepository.catalogReadable
    val libraryReadable: StateFlow<Boolean> = contentRepository.indexReadable

    /** Si hay una copia anterior del catálogo que se pueda restaurar. */
    suspend fun hasCatalogBackup(): Boolean = withContext(Dispatchers.IO) { songRepository.hasBackup() }

    suspend fun restoreCatalogBackup(): Boolean = withContext(Dispatchers.IO) { songRepository.restoreBackup() }

    suspend fun resetCatalogToFactory(): Boolean = withContext(Dispatchers.IO) { songRepository.resetToFactory() }

    /**
     * Estado de la conexión reunido en un solo flujo. Las pantallas ya no
     * recogen cinco o seis flujos del `ConnectionManager`.
     */
    val connection: StateFlow<ConnectionUi> = combine(
        connectionManager.state,
        connectionManager.remoteDevice,
        connectionManager.transferProgress,
        connectionManager.incoming,
        connectionManager.reconnectMessage
    ) { state, device, progress, incoming, reconnect ->
        ConnectionUi(
            state = state,
            remoteDevice = device,
            transferProgress = progress,
            incoming = incoming,
            reconnectMessage = reconnect
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ConnectionUi())

    /** Avisos de fallo (transferencias, errores) para mostrar en la interfaz. */
    val transferError: SharedFlow<String> = connectionManager.transferError

    /** Avisos para el presentador cuando rechaza a un remoto no vinculado. */
    val connectionNotice: SharedFlow<String> = connectionManager.connectionNotice

    /** Remoto vinculado a este presentador (nulo hasta que conecte el primero). */
    val trustedRemote: StateFlow<TrustedRemote?> = connectionManager.trustedRemote.remote

    fun forgetTrustedRemote() = connectionManager.trustedRemote.forget()

    /** Últimos contenidos proyectados (ids de canciones y de archivos). */
    val recentIds = settingsRepository.recentIds
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // ------------------------------------------------------------------
    // Modo simulación del control remoto (para pruebas sin un segundo equipo)
    // ------------------------------------------------------------------

    private val _simulatedRemote = MutableStateFlow(false)
    val simulatedRemote: StateFlow<Boolean> = _simulatedRemote.asStateFlow()

    /**
     * El presentador debe abrir la ventana de proyección cuando tiene el rol
     * de presentador y no está en modo simulación. Se calcula aquí (y no en la
     * actividad) para que la UI y el ciclo de vida del proyector usen la misma
     * única fuente de verdad.
     */
    val presenting: StateFlow<Boolean> = combine(
        settingsRepository.settings,
        simulatedRemote
    ) { saved, simulated ->
        saved.role == Role.PRESENTER && !simulated
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        viewModelScope.launch {
            // Siembra inicial: el proyector arranca con los ajustes guardados
            // (sin esperar a la primera emisión del DataStore).
            val saved = settingsRepository.settings.first()
            projection.setBackground(saved.backgroundId)
            projection.setTextScale(saved.textSize.scale)
            projection.setIdleMode(saved.idleMode)
            projection.setIdleLogo(saved.idleLogoPath)
            connectionManager.autoReconnect = saved.autoReconnect
            // Un solo colector para los cambios posteriores.
            settingsRepository.settings.collect { current ->
                connectionManager.autoReconnect = current.autoReconnect
                if (current.role == Role.PRESENTER) projection.setTextScale(current.textSize.scale)
                projection.setIdleMode(current.idleMode)
                projection.setIdleLogo(current.idleLogoPath)
            }
        }
        // Guarda el fondo elegido para que se conserve al reabrir la app.
        viewModelScope.launch {
            projection.backgroundId.drop(1).collect { id ->
                settingsRepository.setBackground(id)
            }
        }
    }

    fun setRole(role: Role) {
        viewModelScope.launch {
            connectionManager.disconnect()
            setSimulatedRemote(false)
            settingsRepository.setRole(role)
        }
    }

    fun setSimulatedRemote(enabled: Boolean) {
        if (_simulatedRemote.value == enabled) return
        if (!enabled) projection.close()
        // El flag y el estado de la conexión van juntos: así la simulación se
        // enciende y se apaga desde un único sitio.
        connectionManager.setSimulatedRemote(enabled)
        _simulatedRemote.value = enabled
    }

    fun setProjectorFormat(format: ProjectorFormat) {
        viewModelScope.launch { settingsRepository.setProjectorFormat(format) }
    }

    fun setTextSize(size: TextSize) {
        projection.setTextScale(size.scale)
        viewModelScope.launch { settingsRepository.setTextSize(size) }
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoReconnect(enabled) }
    }

    fun setVolumeKeysNavigate(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setVolumeKeysNavigate(enabled) }
    }

    // ------------------------------------------------------------------
    // Pantalla de reposo del proyector
    // ------------------------------------------------------------------

    /** Qué se ve en el proyector cuando no hay nada proyectado. */
    fun setIdleMode(mode: IdleMode) {
        projection.setIdleMode(mode)
        viewModelScope.launch { settingsRepository.setIdleMode(mode) }
    }

    /**
     * Copia la imagen elegida al almacenamiento de la app y la usa como logo
     * en reposo (así sigue ahí aunque el permiso del archivo caduque).
     */
    fun setIdleLogo(uri: Uri) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val path = runCatching {
                val dir = File(context.filesDir, "idle").apply { mkdirs() }
                val name = FileInfo.resolve(context, uri).name
                val ext = name.substringAfterLast('.', "img").lowercase().take(5)
                val dest = File(dir, "logo.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: return@runCatching null
                dest.absolutePath
            }.getOrNull()
            if (path != null) {
                projection.setIdleLogo(path)
                settingsRepository.setIdleLogo(path)
            }
        }
    }

    /** Vuelve al rótulo de Adoro (sin imagen propia). */
    fun clearIdleLogo() {
        projection.setIdleLogo(null)
        viewModelScope.launch { settingsRepository.setIdleLogo(null) }
    }

    /** Marca la guía inicial como vista (solo se muestra la primera vez). */
    fun completeOnboarding() {
        viewModelScope.launch { settingsRepository.setOnboarded(true) }
    }

    /** Vuelve a mostrar la guía inicial desde Ajustes. */
    fun showOnboardingAgain() {
        viewModelScope.launch { settingsRepository.setOnboarded(false) }
    }

    fun openSong(song: Song) {
        projection.open(ProjectionContent.SongContent(song))
        noteRecent("song:${song.id}")
    }

    fun openFile(file: ImportedFile) {
        val content = if (file.contentType == ContentType.IMAGE) {
            ProjectionContent.ImageContent(file)
        } else {
            ProjectionContent.DeckContent(file)
        }
        projection.open(content)
        noteRecent("file:${file.id}")
    }

    fun songById(id: String): Song? = songRepository.byId(id)

    fun fileById(id: String): ImportedFile? = contentRepository.byId(id)

    /** Miniatura guardada de una diapositiva (la lee la vista previa). */
    fun thumbnailFor(contentId: String, index: Int): File? = thumbnails.file(contentId, index)

    // Operaciones de conexión que la interfaz necesita (el estado va por
    // [connection] y los avisos por [transferError]).
    fun publishThumbnail(fileId: String, index: Int, bytes: ByteArray) {
        connectionManager.publishThumbnail(fileId, index, bytes)
    }

    fun sendFile(file: ImportedFile) = connectionManager.sendFile(file)

    fun disconnect() = connectionManager.disconnect()

    fun connectTo(device: BluetoothDevice) = connectionManager.connectTo(device)

    fun cancelReconnect() = connectionManager.cancelReconnect()

    suspend fun importFile(uri: Uri): Result<ImportedFile> = withContext(Dispatchers.IO) {
        runCatching {
            if (!contentRepository.indexReadable.value) throw IOException("No se pudo leer la biblioteca de archivos.")
            val (name, type) = FileInfo.resolve(getApplication(), uri)
            contentRepository.importFrom(uri, name, type.wire)
                ?: throw IOException("No se pudo abrir «$name». Comprueba que el archivo sea válido y no tenga contraseña.")
        }
    }

    private fun noteRecent(ref: String) {
        viewModelScope.launch { settingsRepository.noteRecent(ref) }
    }

    fun next() = projection.next()
    fun previous() = projection.previous()
    fun goto(index: Int) = projection.goto(index)
    fun setBackground(id: String) = projection.setBackground(id)
    fun setBlack(black: Boolean) = projection.setBlack(black)
    fun closeProjection() = projection.close()

    /**
     * Punto único de entrada de los controles. Si el teléfono es el remoto (o
     * está en simulación) el comando viaja por Bluetooth; si es el presentador
     * se aplica aquí. Antes cada pantalla tenía su propia copia.
     */
    fun dispatch(command: Command) {
        if (settings.value.role == Role.REMOTE || simulatedRemote.value) {
            connectionManager.sendCommand(command)
            return
        }
        val result = command.applyTo(
            projection,
            songRepository.songs.value,
            contentRepository.files.value
        )
        if (result == CommandResult.Applied) {
            // Lo último proyectado alimenta la fila de recientes de la portada.
            when (command) {
                is Command.SelectSong -> noteRecent("song:${command.songId}")
                is Command.SelectFile -> noteRecent("file:${command.fileId}")
                else -> Unit
            }
        }
    }

    fun showCover() = projection.goto(0)

    fun showChorus() {
        val content = projection.content.value as? ProjectionContent.SongContent ?: return
        projection.goto(Slides.chorusIndex(content.song))
    }

    fun slideCount(): Int = Slides.count(projection.content.value ?: return 0)

    // ------------------------------------------------------------------
    // Diagnóstico: prueba de bucle local del protocolo
    // ------------------------------------------------------------------

    private val selfTest = LoopbackSelfTest(application, songRepository, contentRepository)

    private val _selfTestRunning = MutableStateFlow(false)
    val selfTestRunning: StateFlow<Boolean> = _selfTestRunning.asStateFlow()

    private val _selfTestResult = MutableStateFlow<List<LoopbackSelfTest.Step>?>(null)
    val selfTestResult: StateFlow<List<LoopbackSelfTest.Step>?> = _selfTestResult.asStateFlow()

    fun runSelfTest() {
        if (_selfTestRunning.value) return
        viewModelScope.launch {
            _selfTestRunning.value = true
            _selfTestResult.value = null
            val result = selfTest.run()
            _selfTestResult.value = result
            _selfTestRunning.value = false
        }
    }
}
