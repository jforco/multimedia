package com.frc.multimedia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frc.multimedia.content.image.ImageSlide
import com.frc.multimedia.content.pdf.PdfPageView
import com.frc.multimedia.content.pptx.PptxSlideView
import com.frc.multimedia.core.model.Background
import com.frc.multimedia.core.model.ContentType
import com.frc.multimedia.core.model.IdleMode
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.ProjectionContent
import java.io.File

/**
 * Dónde se pinta el contenido y de dónde salen los recursos.
 *
 * - [Projector]: la ventana del proyector. Es la única que renderiza el PPTX
 *   con el visor y, si hace falta, lo captura.
 * - [LocalPreview]: la vista previa del presentador, con su propio visor.
 * - [RemotePreview]: la vista previa del remoto, con la miniatura que manda
 *   el presentador.
 * - [Capture]: la vista previa del presentador cuando la ventana del proyector
 *   ya está capturando ese PPTX; reutiliza esa captura en vez de abrir un
 *   segundo visor en el mismo teléfono.
 */
enum class RenderMode { Projector, LocalPreview, RemotePreview, Capture }

/**
 * Único renderizador de contenido proyectado. Lo usan la ventana del proyector
 * y la vista previa del teléfono; antes había dos `when` casi idénticos que
 * podían divergir.
 */
@Composable
fun ContentRenderer(
    content: ProjectionContent?,
    index: Int,
    background: Background,
    black: Boolean,
    mode: RenderMode,
    modifier: Modifier = Modifier,
    textScale: Float = 1f,
    idleMode: IdleMode = IdleMode.LOGO,
    idleLogoPath: String? = null,
    thumbnail: File? = null,
    onPptxThumbnail: ((ImportedFile, Int, ByteArray) -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (content == null) {
            // Reposo: se ve lo mismo que en el proyector.
            IdleScreen(mode = idleMode, logoPath = idleLogoPath)
        } else when (content) {
            is ProjectionContent.SongContent -> SongProjection(
                song = content.song,
                index = index,
                background = background,
                textScale = textScale,
                // La vista previa lleva un margen; la ventana del proyector no.
                modifier = if (mode == RenderMode.Projector) Modifier else Modifier.padding(12.dp)
            )
            is ProjectionContent.DeckContent -> DeckContent(
                file = content.file,
                index = index,
                mode = mode,
                thumbnail = thumbnail,
                onPptxThumbnail = onPptxThumbnail
            )
            is ProjectionContent.ImageContent -> ImageContent(
                file = content.file,
                mode = mode,
                thumbnail = thumbnail
            )
        }
        if (black) {
            // Superpuesta en vez de un return anticipado: el contenido de
            // debajo (y su visor PPTX) sigue vivo, así que al quitar el negro
            // no hay que recargar la presentación entera.
            Box(Modifier.fillMaxSize().background(Color.Black))
        }
    }
}

@Composable
private fun DeckContent(
    file: ImportedFile,
    index: Int,
    mode: RenderMode,
    thumbnail: File?,
    onPptxThumbnail: ((ImportedFile, Int, ByteArray) -> Unit)?
) {
    // Se comprueba siempre (no dentro de un `if`) para no cambiar el número de
    // `remember` entre recomposiciones.
    val existsLocally = remember(file.path) { File(file.path).exists() }
    when {
        mode == RenderMode.RemotePreview || mode == RenderMode.Capture -> {
            // Remoto: miniatura del presentador. Presentador con remoto: la
            // captura de la ventana. Si aún no hay imagen, marcador.
            if (thumbnail != null) {
                LocalImage(
                    file = thumbnail,
                    contentDescription = file.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    maxSide = THUMBNAIL_MAX_SIDE
                )
            } else {
                RemotePlaceholder(file.name, "Diapositiva ${index + 1} de ${file.slideCount}")
            }
        }
        mode == RenderMode.LocalPreview && !existsLocally ->
            RemotePlaceholder(file.name, "Archivo no disponible en este teléfono")
        else -> when (file.contentType) {
            ContentType.PDF -> PdfPageView(
                path = file.path,
                pageIndex = index,
                modifier = Modifier.fillMaxSize()
            )
            ContentType.PPTX -> PptxSlideView(
                path = file.path,
                slideIndex = index,
                modifier = Modifier.fillMaxSize(),
                onThumbnail = onPptxThumbnail?.let { callback -> { bytes -> callback(file, index, bytes) } }
            )
            else -> ImageSlide(File(file.path), file.name)
        }
    }
}

@Composable
private fun ImageContent(
    file: ImportedFile,
    mode: RenderMode,
    thumbnail: File?
) {
    val localFile = remember(file.path) { File(file.path) }
    val model = when {
        localFile.exists() -> localFile
        mode == RenderMode.RemotePreview || mode == RenderMode.Capture -> thumbnail
        else -> localFile
    }
    if (model != null) {
        ImageSlide(model, file.name)
    } else {
        RemotePlaceholder(file.name, null)
    }
}

/** Marcador cuando no hay imagen que mostrar (remoto sin miniatura todavía). */
@Composable
private fun RemotePlaceholder(name: String, detail: String?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                name,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            } else {
                Text(
                    "Recibiendo vista previa…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}