package com.frc.multimedia.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frc.multimedia.core.model.Backgrounds
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.Song
import com.frc.multimedia.core.model.matchingSongs
import com.frc.multimedia.ui.AppViewModel
import com.frc.multimedia.ui.components.ContentFilter
import com.frc.multimedia.ui.components.ContentFilterRow
import com.frc.multimedia.ui.components.ContentSort
import com.frc.multimedia.ui.components.FileThumbnail
import com.frc.multimedia.ui.components.filterAndSortFiles
import com.frc.multimedia.util.formatSize

// Diálogos y botón de ControlScreen, movidos tal cual a un archivo propio.

@Composable
internal fun ControlButton(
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
internal fun BackgroundDialog(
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
internal fun SongPickerDialog(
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
internal fun FilePickerDialog(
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
internal fun GotoDialog(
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
