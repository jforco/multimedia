package com.frc.multimedia.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.theme.VerdeOk
import com.frc.multimedia.data.thumbnail.ThumbnailStore
import com.frc.multimedia.ui.components.ConfirmDialog
import com.frc.multimedia.ui.components.ContentFilter
import com.frc.multimedia.ui.components.ContentFilterRow
import com.frc.multimedia.ui.components.ContentSort
import com.frc.multimedia.ui.components.FileThumbnail
import com.frc.multimedia.ui.components.filterAndSortFiles
import com.frc.multimedia.util.FileInfo
import com.frc.multimedia.util.formatSize

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContentListScreen(
    files: List<ImportedFile>,
    onOpen: (ImportedFile) -> Unit,
    onDelete: (ImportedFile) -> Unit,
    onImport: (Uri) -> Unit,
    listState: LazyListState = rememberLazyListState(),
    thumbnails: ThumbnailStore? = null
) {
    var fileToDelete by remember { mutableStateOf<ImportedFile?>(null) }
    var filesToDelete by remember { mutableStateOf<List<ImportedFile>?>(null) }
    var filter by remember { mutableStateOf(ContentFilter.ALL) }
    var sort by remember { mutableStateOf(ContentSort.FECHA) }
    var selection by remember { mutableStateOf<Set<String>>(emptySet()) }

    val visible = remember(files, filter, sort) { filterAndSortFiles(files, filter, sort) }
    val selectedFiles = remember(files, selection) { files.filter { it.id in selection } }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImport(uri)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Archivos importados", style = MaterialTheme.typography.titleMedium)
            Button(onClick = {
                launcher.launch(FileInfo.pickerMimes)
            }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("Importar")
            }
        }

        if (selection.isEmpty()) {
            ContentFilterRow(
                filter = filter,
                onFilterChange = { filter = it },
                sort = sort,
                onSortChange = { sort = it }
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${selection.size} seleccionado(s)",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { selection = emptySet() }) {
                    Icon(Icons.Default.Close, contentDescription = "Cancelar selección")
                }
                IconButton(onClick = { filesToDelete = selectedFiles }) {
                    Icon(Icons.Default.Delete, contentDescription = "Borrar seleccionados")
                }
            }
        }

        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(visible, key = { it.id }) { file ->
                val isSelected = file.id in selection
                ListItem(
                    headlineContent = { Text(file.name) },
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
                    leadingContent = {
                        if (selection.isNotEmpty()) {
                            Checkbox(checked = isSelected, onCheckedChange = { checked ->
                                selection = if (checked) {
                                    selection + file.id
                                } else {
                                    selection - file.id
                                }
                            })
                        } else if (thumbnails != null) {
                            FileThumbnail(file = file, store = thumbnails)
                        }
                    },
                    trailingContent = {
                        if (selection.isEmpty()) {
                            IconButton(onClick = { fileToDelete = file }) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar")
                            }
                        } else if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = VerdeOk)
                        }
                    },
                    modifier = Modifier.combinedClickable(
                        onClick = {
                            if (selection.isEmpty()) {
                                onOpen(file)
                            } else {
                                selection = if (isSelected) selection - file.id else selection + file.id
                            }
                        },
                        onLongClick = {
                            selection = if (isSelected) selection - file.id else selection + file.id
                        }
                    )
                )
            }
            if (visible.isEmpty()) {
                item {
                    Text(
                        if (files.isEmpty()) {
                            "No hay contenido importado. Importa un PPTX, un PDF o una imagen."
                        } else {
                            "No hay archivos de este tipo."
                        },
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    fileToDelete?.let { file ->
        ConfirmDialog(
            title = "Borrar archivo",
            message = "¿Borrar «${file.name}»? Se eliminará la copia guardada en la app " +
                "y esta acción no se puede deshacer.",
            onConfirm = {
                onDelete(file)
                fileToDelete = null
            },
            onDismiss = { fileToDelete = null }
        )
    }

    filesToDelete?.let { selected ->
        ConfirmDialog(
            title = "Borrar archivos",
            message = "¿Borrar ${selected.size} archivo(s)? Se eliminarán sus copias guardadas " +
                "en la app y esta acción no se puede deshacer.",
            onConfirm = {
                selected.forEach { onDelete(it) }
                selection = emptySet()
                filesToDelete = null
            },
            onDismiss = { filesToDelete = null }
        )
    }
}
