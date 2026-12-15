package com.frc.multimedia.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frc.multimedia.content.song.Slides
import com.frc.multimedia.core.model.Background
import com.frc.multimedia.core.model.Backgrounds
import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.core.model.Song
import com.frc.multimedia.projection.ProjectionScreen
import com.frc.multimedia.ui.AppViewModel
import com.frc.multimedia.ui.components.ConfirmDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongEditorScreen(vm: AppViewModel, songId: String?, onDone: () -> Unit) {
    val existing = remember(songId) { songId?.let { vm.songRepository.byId(it) } }
    val initialTitle = existing?.title ?: ""
    val initialNumber = existing?.number ?: ""
    val initialStanzas = existing?.stanzas?.joinToString("\n\n") { stanza -> stanza.joinToString("\n") } ?: ""
    val initialChorus = existing?.chorus?.joinToString("\n") ?: ""
    var title by remember { mutableStateOf(initialTitle) }
    var number by remember { mutableStateOf(initialNumber) }
    var stanzasText by remember { mutableStateOf(initialStanzas) }
    var chorusText by remember { mutableStateOf(initialChorus) }
    var error by remember { mutableStateOf<String?>(null) }
    var showPreview by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    // Si hay cambios sin guardar, salir (flecha o retroceso) pregunta antes:
    // un tecleo accidental no debe borrar lo escrito durante el servicio.
    val dirty = title != initialTitle || number != initialNumber ||
        stanzasText != initialStanzas || chorusText != initialChorus
    fun requestExit() {
        if (dirty) confirmDiscard = true else onDone()
    }
    BackHandler(enabled = dirty) { confirmDiscard = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Nueva canción" else "Editar canción") },
                navigationIcon = {
                    IconButton(onClick = { requestExit() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Título") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = number,
                onValueChange = { number = it },
                label = { Text("Número (opcional)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                singleLine = true
            )
            OutlinedTextField(
                value = stanzasText,
                onValueChange = { stanzasText = it },
                label = { Text("Estrofas (separa cada estrofa con una línea vacía)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(220.dp)
            )
            OutlinedTextField(
                value = chorusText,
                onValueChange = { chorusText = it },
                label = { Text("Coro (opcional)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(120.dp)
            )
            if (error != null) {
                Text(
                    error ?: "",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showPreview = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null)
                    Text("Vista previa", modifier = Modifier.padding(start = 8.dp))
                }
                Button(
                    onClick = {
                        if (title.isBlank()) {
                            error = "El título es obligatorio"
                            return@Button
                        }
                        val stanzas = stanzasText
                            .split(Regex("\\n\\s*\\n"))
                            .map { block -> block.lines().map { it.trimEnd() }.filter { it.isNotBlank() } }
                            .filter { it.isNotEmpty() }
                        val chorus = chorusText.lines()
                            .map { it.trimEnd() }
                            .filter { it.isNotBlank() }
                            .takeIf { it.isNotEmpty() }
                        val song = Song(
                            id = existing?.id ?: "user-${System.currentTimeMillis()}",
                            number = number.trim(),
                            title = title.trim(),
                            stanzas = stanzas,
                            chorus = chorus,
                            isUserCreated = existing?.isUserCreated ?: true,
                            updatedAt = System.currentTimeMillis()
                        )
                        if (vm.songRepository.addOrUpdate(song)) onDone()
                        else error = "No se pudo guardar la canción."
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Guardar")
                }
            }
        }
    }

    if (showPreview) {
        val backgroundId by vm.projection.backgroundId.collectAsStateWithLifecycle()
        val textScale by vm.projection.textScale.collectAsStateWithLifecycle()
        SongPreviewDialog(
            title = title,
            number = number,
            stanzasText = stanzasText,
            chorusText = chorusText,
            background = Backgrounds.byId(backgroundId),
            textScale = textScale,
            onDismiss = { showPreview = false }
        )
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = "Descartar cambios",
            message = "Tienes cambios sin guardar. Si sales ahora, se perderán.",
            confirmLabel = "Descartar",
            onConfirm = {
                confirmDiscard = false
                onDone()
            },
            onDismiss = { confirmDiscard = false }
        )
    }
}

/** Vista previa 4:3 de la canción tal como se verá en el proyector. */
@Composable
private fun SongPreviewDialog(
    title: String,
    number: String,
    stanzasText: String,
    chorusText: String,
    background: Background,
    textScale: Float,
    onDismiss: () -> Unit
) {
    val stanzas = remember(stanzasText) {
        stanzasText
            .split(Regex("\\n\\s*\\n"))
            .map { block -> block.lines().map { it.trimEnd() }.filter { it.isNotBlank() } }
            .filter { it.isNotEmpty() }
    }
    val chorus = remember(chorusText) {
        chorusText.lines().map { it.trimEnd() }.filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }
    }
    val song = remember(title, number, stanzas, chorus) {
        Song(
            id = "preview",
            number = number.trim(),
            title = title.trim().ifBlank { "Sin título" },
            stanzas = stanzas,
            chorus = chorus,
            isUserCreated = true
        )
    }
    val content = remember(song) { ProjectionContent.SongContent(song) }
    val total = remember(content) { Slides.count(content) }
    var index by remember { mutableStateOf(0) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Vista previa 4:3", style = MaterialTheme.typography.titleMedium)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .padding(vertical = 12.dp)
                        .background(Color.Black, RoundedCornerShape(12.dp))
                ) {
                    ProjectionScreen(
                        content = content,
                        index = index.coerceIn(0, (total - 1).coerceAtLeast(0)),
                        background = background,
                        black = false,
                        textScale = textScale
                    )
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items((0 until total).toList()) { slideIndex ->
                        val selected = slideIndex == index
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { index = slideIndex },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${slideIndex + 1}",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Cerrar")
                }
            }
        }
    }
}
