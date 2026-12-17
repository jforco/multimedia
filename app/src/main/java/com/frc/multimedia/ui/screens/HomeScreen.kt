package com.frc.multimedia.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frc.multimedia.core.model.ConnectionState
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.Song
import com.frc.multimedia.core.model.matchingSongs
import com.frc.multimedia.core.theme.VerdeOk
import com.frc.multimedia.ui.AppViewModel
import com.frc.multimedia.ui.StatusSurface
import com.frc.multimedia.ui.components.BluetoothOffBanner
import com.frc.multimedia.ui.components.BluetoothPermissionBanner
import com.frc.multimedia.ui.components.ConfirmDialog
import com.frc.multimedia.ui.components.ProjectorBanner
import com.frc.multimedia.ui.components.rememberBluetoothAccess
import com.frc.multimedia.ui.connectionStatusText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: AppViewModel,
    onNavigate: (Screen) -> Unit,
    tab: Int = 0,
    onTabChange: (Int) -> Unit = {},
    search: String = "",
    onSearchChange: (String) -> Unit = {},
    songListState: LazyListState = rememberLazyListState(),
    contentListState: LazyListState = rememberLazyListState()
) {
    var songToDelete by remember { mutableStateOf<Song?>(null) }
    val bluetoothOn by com.frc.multimedia.connection.rememberBluetoothOn()
    val enableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        // El observador de Bluetooth actualiza el estado al volver.
    }
    val songs by vm.songs.collectAsStateWithLifecycle()
    val files by vm.contentFiles.collectAsStateWithLifecycle()
    val recentIds by vm.recentIds.collectAsStateWithLifecycle()
    val content by vm.projection.content.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val connectionState = connection.state
    val remoteDevice = connection.remoteDevice
    val projector by vm.projectorInfo.collectAsStateWithLifecycle()
    val catalogReadable by vm.catalogReadable.collectAsStateWithLifecycle()
    val libraryReadable by vm.libraryReadable.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(Unit) {
        vm.connectionNotice.collect { snackbarHostState.showSnackbar(it) }
    }

    // Permiso de Bluetooth: si se deniega, la portada explica qué falta y
    // ofrece salir a los ajustes de la aplicación para concederlo.
    val bluetooth = rememberBluetoothAccess()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Adoro")
                        Text(
                            connectionStatusText(
                                surface = StatusSurface.HOME,
                                isRemote = false,
                                isSimulation = false,
                                connectionState = connectionState,
                                remoteDevice = remoteDevice,
                                projectorConnected = projector.connected
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (connectionState == ConnectionState.CONNECTED) VerdeOk
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (content != null) {
                        IconButton(onClick = { onNavigate(Screen.Control) }) {
                            Icon(Icons.Default.CastConnected, contentDescription = "Volver al control")
                        }
                    }
                    IconButton(onClick = { onNavigate(Screen.Settings) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Ajustes")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { onTabChange(0) },
                    icon = { Icon(Icons.Default.MusicNote, contentDescription = null) },
                    label = { Text("Canciones") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { onTabChange(1) },
                    icon = { Icon(Icons.Default.Folder, contentDescription = null) },
                    label = { Text("Contenido") }
                )
            }
        },
        floatingActionButton = {
            if (tab == 0) {
                FloatingActionButton(onClick = { onNavigate(Screen.Editor(null)) }) {
                    Icon(Icons.Default.Add, contentDescription = "Nueva canción")
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (!bluetoothOn) {
                    BluetoothOffBanner(
                        onEnable = {
                            runCatching {
                                enableLauncher.launch(
                                    android.content.Intent(
                                        android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE
                                    )
                                )
                            }
                        }
                    )
                }
                if (!bluetooth.granted) {
                    BluetoothPermissionBanner(
                        onRequest = bluetooth.onRequest,
                        onOpenSettings = bluetooth.onOpenSettings
                    )
                }
                ProjectorBanner(
                    info = projector,
                    hasContent = content != null,
                    onDiagnose = { onNavigate(Screen.Settings) }
                )
                if (tab == 0) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!catalogReadable) {
                            CatalogRecoveryBanner(
                                vm = vm,
                                onMessage = { message ->
                                    snackbarScope.launch { snackbarHostState.showSnackbar(message) }
                                }
                            )
                        }
                        // Lo último proyectado, para volver a usarlo sin buscar.
                        if (search.isBlank() && recentIds.isNotEmpty()) {
                            RecentsRow(
                                recentIds = recentIds,
                                songs = songs,
                                files = files,
                                onOpenSong = {
                                    vm.openSong(it)
                                    onNavigate(Screen.Control)
                                },
                                onOpenFile = {
                                    vm.openFile(it)
                                    onNavigate(Screen.Control)
                                }
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        SongList(
                            songs = songs,
                            search = search,
                            onSearch = onSearchChange,
                            listState = songListState,
                            onOpen = {
                                vm.openSong(it)
                                onNavigate(Screen.Control)
                            },
                            onEdit = { onNavigate(Screen.Editor(it.id)) },
                            onDelete = { songToDelete = it }
                        )
                    }
                } else {
                    if (!libraryReadable) {
                        Text("No se pudo leer la biblioteca de archivos.", modifier = Modifier.padding(16.dp))
                    }
                    ContentListScreen(
                        files = files,
                        listState = contentListState,
                        thumbnails = vm.thumbnails,
                        onOpen = {
                            vm.openFile(it)
                            onNavigate(Screen.Control)
                        },
                        onDelete = { file ->
                            snackbarScope.launch {
                                if (vm.projection.content.value?.contentId() == file.id) {
                                    snackbarHostState.showSnackbar("Pon la proyección en reposo antes de borrar este archivo.")
                                } else if (!withContext(Dispatchers.IO) { vm.contentRepository.delete(file) }) {
                                    snackbarHostState.showSnackbar("No se pudo borrar «${file.name}».")
                                }
                            }
                        },
                        onImport = { uri ->
                            snackbarScope.launch {
                                vm.importFile(uri).onFailure {
                                    snackbarHostState.showSnackbar(it.message ?: "No se pudo importar el archivo.")
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    songToDelete?.let { song ->
        ConfirmDialog(
            title = "Borrar canción",
            message = "¿Borrar «${song.title}»? Esta acción no se puede deshacer.",
            onConfirm = {
                if (!vm.songRepository.delete(song.id)) {
                    snackbarScope.launch { snackbarHostState.showSnackbar("No se pudo borrar «${song.title}».") }
                }
                songToDelete = null
            },
            onDismiss = { songToDelete = null }
        )
    }
}

/**
 * Aviso de catálogo ilegible con las dos salidas: restaurar la copia anterior
 * (si existe) o empezar de cero con el catálogo de fábrica. En ambos casos el
 * archivo dañado se conserva aparte (`catalog.corrupt.json`).
 */
@Composable
private fun CatalogRecoveryBanner(vm: AppViewModel, onMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var hasBackup by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { hasBackup = vm.hasCatalogBackup() }

    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Text("No se pudo leer el catálogo guardado.", style = MaterialTheme.typography.titleSmall)
        Text(
            if (hasBackup) "Hay una copia anterior que se puede restaurar."
            else "No hay copia anterior: solo se puede empezar de cero con las canciones de fábrica.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp)
        )
        Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasBackup) {
                androidx.compose.material3.Button(onClick = {
                    scope.launch {
                        onMessage(
                            if (vm.restoreCatalogBackup()) "Copia restaurada."
                            else "No se pudo restaurar la copia."
                        )
                    }
                }) { Text("Restaurar copia") }
            }
            androidx.compose.material3.OutlinedButton(onClick = { confirmReset = true }) {
                Text("Empezar de cero")
            }
        }
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "Empezar de cero",
            message = "Se usará el catálogo de fábrica y se perderán tus canciones propias y ediciones " +
                "(el archivo dañado se conserva aparte). ¿Continuar?",
            onConfirm = {
                confirmReset = false
                scope.launch {
                    onMessage(
                        if (vm.resetCatalogToFactory()) "Catálogo de fábrica restaurado."
                        else "No se pudo reiniciar el catálogo."
                    )
                }
            },
            onDismiss = { confirmReset = false }
        )
    }
}

/** Fila horizontal con lo último proyectado: tocar y volver a proyectar. */
@Composable
private fun RecentsRow(
    recentIds: List<String>,
    songs: List<Song>,
    files: List<ImportedFile>,
    onOpenSong: (Song) -> Unit,
    onOpenFile: (ImportedFile) -> Unit
) {
    val entries = remember(recentIds, songs, files) {
        recentIds.mapNotNull { ref ->
            when {
                ref.startsWith("song:") -> {
                    val song = songs.find { it.id == ref.removePrefix("song:") }
                    song?.let { RecentEntry(it.title, "N.º ${it.number.ifBlank { "—" }}" ) { onOpenSong(it) } }
                }
                ref.startsWith("file:") -> {
                    val file = files.find { it.id == ref.removePrefix("file:") }
                    file?.let { RecentEntry(file.name, file.type) { onOpenFile(it) } }
                }
                else -> null
            }
        }
    }
    if (entries.isEmpty()) return
    Column(modifier = Modifier.padding(top = 8.dp)) {
        Text(
            "Recientes",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(entries) { entry ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.clickable { entry.onClick() }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            entry.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            modifier = Modifier.widthIn(max = 160.dp)
                        )
                        Text(
                            entry.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private data class RecentEntry(
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit
)

@Composable
private fun SongList(
    songs: List<Song>,
    search: String,
    onSearch: (String) -> Unit,
    listState: LazyListState,
    onOpen: (Song) -> Unit,
    onEdit: (Song) -> Unit,
    onDelete: (Song) -> Unit
) {
    val filtered = remember(songs, search) { songs.matchingSongs(search) }
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = onSearch,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("Buscar por número, título o letra") },
            leadingIcon = { Icon(Icons.Default.MusicNote, contentDescription = null) },
            singleLine = true
        )
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(filtered, key = { it.id }) { song ->
                ListItem(
                    headlineContent = { Text(song.title) },
                    supportingContent = {
                        val hasChorus = if (song.hasChorus) " · con coro" else ""
                        Text((if (song.number.isBlank()) "Sin número" else "N.º ${song.number}") + hasChorus)
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onEdit(song) }) {
                                Icon(Icons.Default.Edit, contentDescription = "Editar")
                            }
                            IconButton(onClick = { onDelete(song) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar")
                            }
                        }
                    },
                    modifier = Modifier.clickable { onOpen(song) }
                )
            }
            if (filtered.isEmpty()) {
                item {
                    Text(
                        "Sin resultados",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
