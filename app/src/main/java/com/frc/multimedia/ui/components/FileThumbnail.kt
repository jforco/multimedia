package com.frc.multimedia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frc.multimedia.core.model.ContentType
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.data.thumbnail.ThumbnailStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Miniatura de un archivo en las listas.
 *
 * Reutiliza la caché de [ThumbnailStore] (la misma que ve el remoto). Si aún no
 * hay miniatura, la genera una sola vez en segundo plano; los PPTX se quedan con
 * el icono del tipo porque solo se capturan desde el WebView al proyectarlos.
 */
@Composable
fun FileThumbnail(
    file: ImportedFile,
    store: ThumbnailStore,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp
) {
    val context = LocalContext.current
    val cached = remember(store.file(file.id, 0)) { store.file(file.id, 0).takeIf { it.exists() } }
    var thumb by remember(file.id) { mutableStateOf(cached) }
    var generating by remember(file.id) { mutableStateOf(thumb == null && file.contentType != ContentType.PPTX) }

    LaunchedEffect(file.id) {
        if (thumb == null && file.contentType != ContentType.PPTX) {
            val bytes = withContext(Dispatchers.IO) {
                ThumbnailStore.generate(context, file, 0)
            }
            if (bytes != null) store.save(file.id, 0, bytes)
            thumb = store.file(file.id, 0).takeIf { it.exists() }
            generating = false
        }
    }

    val model: File? = thumb
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (model != null) {
            LocalImage(
                file = model,
                contentDescription = null,
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop,
                maxSide = LIST_THUMBNAIL_MAX_SIDE
            )
        } else {
            Icon(
                imageVector = when (file.contentType) {
                    ContentType.PDF -> Icons.Default.PictureAsPdf
                    ContentType.IMAGE -> Icons.Default.Image
                    else -> Icons.Default.Slideshow
                },
                contentDescription = null,
                tint = if (generating) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.5f)
            )
        }
    }
}
