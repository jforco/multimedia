package com.frc.multimedia.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NavigateBefore
import androidx.compose.material.icons.filled.NavigateNext
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frc.multimedia.content.song.Slides
import com.frc.multimedia.core.model.Backgrounds
import com.frc.multimedia.core.model.Command
import com.frc.multimedia.core.model.ConnectionState
import com.frc.multimedia.core.model.ContentType
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.core.model.Song
import com.frc.multimedia.core.model.matchingSongs
import com.frc.multimedia.core.theme.VerdeOk
import com.frc.multimedia.ui.AppViewModel
import com.frc.multimedia.ui.PptxPreviewMode
import com.frc.multimedia.ui.PptxPreviewState
import com.frc.multimedia.ui.StatusSurface
import com.frc.multimedia.ui.components.ContentFilter
import com.frc.multimedia.ui.components.ContentFilterRow
import com.frc.multimedia.ui.components.ContentRenderer
import com.frc.multimedia.ui.components.ContentSort
import com.frc.multimedia.ui.components.FileThumbnail
import com.frc.multimedia.ui.components.RenderMode
import com.frc.multimedia.ui.components.filterAndSortFiles
import com.frc.multimedia.ui.connectionStatusText
import com.frc.multimedia.util.FileInfo
import com.frc.multimedia.util.formatSize
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlScreen(
    vm: AppViewModel,
    isRemote: Boolean,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {},
    isSimulation: Boolean = false
) {
    val content by vm.projection.content.collectAsStateWithLifecycle()
    val slideIndex by vm.projection.slideIndex.collectAsStateWithLifecycle()
    val backgroundId by vm.projection.backgroundId.collectAsStateWithLifecycle()
    val black by vm.projection.black.collectAsStateWithLifecycle()
    val idleMode by vm.projection.idleMode.collectAsStateWithLifecycle()
    val idleLogo by vm.projection.idleLogoPath.collectAsStateWithLifecycle()
    val textScale by vm.projection.textScale.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val connectionState = connection.state
    val remoteDevice = connection.remoteDevice
    val transferProgress = connection.transferProgress
    val incoming = connection.incoming
    val projector by vm.projectorInfo.collectAsStateWithLifecycle()
    val thumbVersion by vm.thumbnails.version.collectAsStateWithLifecycle()

    val background = Backgrounds.byId(backgroundId)
    val count = content?.let { Slides.count(it) } ?: 0

    // La ventana del proyector solo captura el PPTX cuando hay remoto
    // conectado (si no, el visor de la ventana usa renderizado por hardware).
    // En ese caso la vista previa reutiliza esas capturas en vez de abrir un
    // segundo visor en este mismo teléfono.
    val windowCapturing = !isRemote &&
        projector.connected && !projector.blocked &&
        connectionState == ConnectionState.CONNECTED
    // Solo el PPTX se sirve de la captura: PDF e imágenes ya comparten su
    // renderizado nativo entre vista previa y ventana.
    val pptxKey = (content as? ProjectionContent.DeckContent)
        ?.takeIf { it.file.contentType == ContentType.PPTX }
        ?.let { "${it.file.id}#$slideIndex" }
    val previewScope = rememberCoroutineScope()
    // Se inicializa con el estado actual (no en un efecto) para que, si la
    // ventana ya está capturando, ni siquiera se llegue a crear el visor
    // local en el primer frame.
    val pptxPreview = remember {
        PptxPreviewMode(previewScope).also { it.update(windowCapturing, pptxKey) }
    }
    val pptxState by pptxPreview.state.collectAsStateWithLifecycle()
    val useCapture = windowCapturing && pptxState == PptxPreviewState.CAPTURE

    val thumbnail = remember(content, slideIndex, thumbVersion, isRemote, useCapture) {
        val current = content
        if ((isRemote || useCapture) && current != null) {
            vm.thumbnails.file(current.contentId(), slideIndex).takeIf { it.exists() }
        } else {
            null
        }
    }
    // Entra en modo captura al abrirse la ventana; si la captura de la
    // diapositiva actual no llega en 4 s, vuelve al visor local (así nunca
    // se queda una vista previa congelada o equivocada).
    LaunchedEffect(windowCapturing, pptxKey, thumbVersion, useCapture) {
        pptxPreview.update(windowCapturing, pptxKey)
        if (useCapture && pptxKey != null && thumbnail != null) {
            pptxPreview.captureReady(pptxKey)
        }
    }
    val publishThumbnail: ((ImportedFile, Int, ByteArray) -> Unit)? =
        if (isRemote || connectionState != ConnectionState.CONNECTED) null
        else { file, index, bytes ->
            vm.publishThumbnail(file.id, index, bytes)
        }
    var showBackgrounds by remember { mutableStateOf(false) }
    var showSongs by remember { mutableStateOf(false) }
    var showFiles by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var confirmDisconnect by remember { mutableStateOf(false) }
    var showGoto by remember { mutableStateOf(false) }
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()

    // La tira sigue sola a la diapositiva actual (importa en PDFs largos).
    val stripState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(slideIndex) {
        if (count > 0) {
            stripState.animateScrollToItem(slideIndex.coerceIn(0, (count - 1).coerceAtLeast(0)))
        }
    }

    // Errores de importación o de transferencia: nunca en silencio.
    LaunchedEffect(Unit) {
        vm.transferError.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            snackbarScope.launch {
                vm.importFile(uri).onSuccess { imported ->
                    if (isRemote) vm.sendFile(imported) else vm.openFile(imported)
                }.onFailure {
                    snackbarHostState.showSnackbar(it.message ?: "No se pudo importar el archivo.")
                }
            }
        }
    }

    val send: (Command) -> Unit = { command -> vm.dispatch(command) }

    val transferValue = transferProgress.values.maxOrNull()

    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            if (isRemote) "Control remoto" else "Control de proyección",
                            maxLines = 1,
                            style = MaterialTheme.typography.titleMedium
                        )
                        val status = connectionStatusText(
                            surface = StatusSurface.CONTROL,
                            isRemote = isRemote,
                            isSimulation = isSimulation,
                            connectionState = connectionState,
                            remoteDevice = remoteDevice,
                            projectorConnected = projector.connected
                        )
                        Text(
                            status,
                            maxLines = 1,
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                !isRemote && !projector.connected -> MaterialTheme.colorScheme.error
                                !isSimulation && connectionState == ConnectionState.CONNECTED -> VerdeOk
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                },
                navigationIcon = {
                    if (!isRemote) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Volver")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showSongs = true }) {
                        Icon(Icons.Default.LibraryMusic, contentDescription = "Elegir canción")
                    }
                    IconButton(onClick = { showFiles = true }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Elegir contenido")
                    }
                    if (isRemote) {
                        // Subir y desconectar van en un menú: un toque accidental
                        // en pleno servicio no debe cortar la conexión.
                        androidx.compose.material3.DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            if (!isSimulation) androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Subir archivo y enviar") },
                                leadingIcon = { Icon(Icons.Default.FileUpload, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    filePicker.launch(FileInfo.pickerMimes)
                                }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Ajustes") },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenSettings()
                                }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(if (isSimulation) "Salir de la simulación" else "Desconectar") },
                                leadingIcon = { Icon(Icons.Default.LinkOff, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    if (isSimulation) vm.setSimulatedRemote(false) else confirmDisconnect = true
                                }
                            )
                        }
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Más opciones")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                ContentRenderer(
                    content = content,
                    index = slideIndex,
                    background = background,
                    black = black,
                    mode = when {
                        isRemote -> RenderMode.RemotePreview
                        useCapture -> RenderMode.Capture
                        else -> RenderMode.LocalPreview
                    },
                    textScale = textScale,
                    thumbnail = thumbnail,
                    idleMode = idleMode,
                    idleLogoPath = idleLogo,
                    onPptxThumbnail = publishThumbnail
                )
            }

            if (transferValue != null) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(
                        "Enviando archivo… ${(transferValue * 100).toInt()} %",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { transferValue },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            incoming.forEach { item ->
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(
                        "Recibiendo «${item.name}»… ${(item.progress * 100).toInt()} %",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { item.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (content == null) {
                            "En reposo"
                        } else {
                            "Diapositiva ${if (count == 0) 0 else slideIndex + 1} de $count"
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (black) {
                        // Aviso imposible de pasar por alto si se olvida el negro.
                        Text(
                            " · PANTALLA NEGRA",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (count > 1) {
                        TextButton(onClick = { showGoto = true }) {
                            Text("Ir a…", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                if (content is ProjectionContent.SongContent) {
                    val song = (content as ProjectionContent.SongContent).song
                    Text(
                        song.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ControlButton(
                        icon = Icons.Default.NavigateBefore,
                        label = "Anterior",
                        enabled = slideIndex > 0,
                        modifier = Modifier.weight(1f)
                    ) { send(Command.Previous) }
                    ControlButton(
                        icon = Icons.Default.NavigateNext,
                        label = "Siguiente",
                        enabled = slideIndex + 1 < count,
                        modifier = Modifier.weight(1f)
                    ) { send(Command.Next) }
                    ControlButton(
                        icon = Icons.Default.MusicNote,
                        label = "Coro",
                        enabled = (content as? ProjectionContent.SongContent)?.song?.hasChorus == true,
                        modifier = Modifier.weight(1f)
                    ) { send(Command.Chorus) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ControlButton(
                        icon = Icons.Default.Home,
                        label = "Portada",
                        enabled = slideIndex > 0,
                        modifier = Modifier.weight(1f)
                    ) { send(Command.ShowCover) }
                    ControlButton(
                        icon = Icons.Default.Stop,
                        label = if (black) "Quitar negro" else "Pantalla negra",
                        modifier = Modifier.weight(1f)
                    ) { send(if (black) Command.Unblack else Command.Black) }
                    ControlButton(
                        icon = Icons.Default.Palette,
                        label = "Fondo",
                        enabled = content is ProjectionContent.SongContent,
                        modifier = Modifier.weight(1f)
                    ) { showBackgrounds = true }
                }
                // Reposo: deja de proyectarse lo que hubiera y el proyector
                // vuelve a la pantalla de reposo (logo, negra o apagada).
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ControlButton(
                        icon = Icons.Default.Bedtime,
                        label = "Reposo",
                        enabled = content != null,
                        modifier = Modifier.weight(1f)
                    ) { send(Command.BackToList) }
                }
            }

            LazyRow(
                state = stripState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed((0 until count).toList()) { index, _ ->
                    val selected = index == slideIndex
                    val chorusIndex = (content as? ProjectionContent.SongContent)
                        ?.let { Slides.chorusIndex(it.song) }
                    val isChorus = chorusIndex == index
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(
                                when {
                                    selected -> MaterialTheme.colorScheme.primary
                                    isChorus -> MaterialTheme.colorScheme.tertiaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { send(Command.Goto(index)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.titleSmall,
                                color = when {
                                    selected -> MaterialTheme.colorScheme.onPrimary
                                    isChorus -> MaterialTheme.colorScheme.onTertiaryContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            if (isChorus) {
                                Text(
                                    "coro",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGoto && count > 0) {
        GotoDialog(
            total = count,
            current = slideIndex + 1,
            onGo = { number ->
                showGoto = false
                send(Command.Goto((number - 1).coerceIn(0, count - 1)))
            },
            onDismiss = { showGoto = false }
        )
    }

    if (confirmDisconnect) {
        com.frc.multimedia.ui.components.ConfirmDialog(
            title = "Desconectar",
            message = "¿Desconectar del presentador? El teléfono dejará de controlar la proyección.",
            confirmLabel = "Desconectar",
            onConfirm = {
                confirmDisconnect = false
                vm.disconnect()
            },
            onDismiss = { confirmDisconnect = false }
        )
    }

    if (showBackgrounds) {
        BackgroundDialog(
            selectedId = backgroundId,
            onSelect = {
                send(Command.SetBackground(it))
                showBackgrounds = false
            },
            onDismiss = { showBackgrounds = false }
        )
    }

    if (showSongs) {
        SongPickerDialog(
            vm = vm,
            onSelect = { song ->
                send(Command.SelectSong(song.id))
                showSongs = false
            },
            onDismiss = { showSongs = false }
        )
    }

    if (showFiles) {
        FilePickerDialog(
            vm = vm,
            onSelect = { file ->
                if (isRemote && !isSimulation) {
                    vm.sendFile(file)
                } else {
                    send(Command.SelectFile(file.id))
                }
                showFiles = false
            },
            onDismiss = { showFiles = false }
        )
    }
}

@Composable
private fun ControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val view = androidx.compose.ui.platform.LocalView.current
    Surface(
        color = if (enabled) MaterialTheme.colorScheme.surfaceVariant
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .height(72.dp)
            .clickable(enabled = enabled) {
                // El presentador mira al público: el toque debe notificarse.
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(28.dp)
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun BackgroundDialog(
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Elegir fondo") },
        text = {
            Column {
                Backgrounds.all.forEach { bg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(bg.id) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(Brush.verticalGradient(bg.colors), RoundedCornerShape(8.dp))
                        )
                        Text(
                            bg.name,
                            modifier = Modifier.padding(start = 12.dp),
                            color = if (bg.id == selectedId) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
private fun SongPickerDialog(
    vm: AppViewModel,
    onSelect: (Song) -> Unit,
    onDismiss: () -> Unit
) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val filtered = remember(songs, query) { songs.matchingSongs(query) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Elegir canción", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar por número, título o letra") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(filtered, key = { it.id }) { song ->
                        ListItem(
                            headlineContent = { Text(song.title) },
                            supportingContent = {
                                Text(
                                    if (song.number.isBlank()) "Sin número"
                                    else "N.º ${song.number}"
                                )
                            },
                            modifier = Modifier.clickable { onSelect(song) }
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
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Cancelar")
                }
            }
        }
    }
}

@Composable
private fun FilePickerDialog(
    vm: AppViewModel,
    onSelect: (ImportedFile) -> Unit,
    onDismiss: () -> Unit
) {
    val files by vm.contentFiles.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(ContentFilter.ALL) }
    var sort by remember { mutableStateOf(ContentSort.FECHA) }
    var query by remember { mutableStateOf("") }
    val visible = remember(files, filter, sort, query) {
        val q = query.trim().lowercase()
        filterAndSortFiles(files, filter, sort).filter {
            q.isEmpty() || it.name.lowercase().contains(q)
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.7f)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Contenido importado", style = MaterialTheme.typography.titleLarge)
                Text(
                    "PPTX, PDF e imágenes. En el remoto se envía el archivo completo al presentador.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar por nombre") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                )
                ContentFilterRow(
                    filter = filter,
                    onFilterChange = { filter = it },
                    sort = sort,
                    onSortChange = { sort = it },
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(visible, key = { it.id }) { file ->
                        ListItem(
                            headlineContent = { Text(file.name) },
                            leadingContent = {
                                FileThumbnail(file = file, store = vm.thumbnails, size = 48.dp)
                            },
                            supportingContent = {
                                Text(
                                    buildString {
                                        append(file.type)
                                        append(" · ")
                                        append("${file.slideCount} diapositiva(s)")
                                        if (file.size > 0) {
                                            append(" · ")
                                            append(formatSize(file.size))
                                        }
                                    }
                                )
                            },
                            modifier = Modifier.clickable { onSelect(file) }
                        )
                    }
                    if (visible.isEmpty()) {
                        item {
                            Text(
                                if (files.isEmpty()) {
                                    "No hay archivos importados en este teléfono. Sube uno con el menú de la barra superior."
                                } else {
                                    "No hay archivos de este tipo."
                                },
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Cancelar")
                }
            }
        }
    }
}

/** Salta directo a una diapositiva o página (útil en PDFs largos). */
@Composable
private fun GotoDialog(
    total: Int,
    current: Int,
    onGo: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(current.toString()) }
    val number = text.filter { it.isDigit() }.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ir a la diapositiva") },
        text = {
            Column {
                Text(
                    "De 1 a $total",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { input -> text = input.filter { it.isDigit() }.take(4) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = number != null && number in 1..total,
                onClick = { number?.let(onGo) }
            ) {
                Text("Ir")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
