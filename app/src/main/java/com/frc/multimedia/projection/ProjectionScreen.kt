package com.frc.multimedia.projection

import androidx.compose.runtime.Composable
import com.frc.multimedia.core.model.Background
import com.frc.multimedia.core.model.IdleMode
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.ui.components.ContentRenderer
import com.frc.multimedia.ui.components.RenderMode

/**
 * Contenido de la ventana del proyector (pantalla externa).
 *
 * Es el mismo renderizador que usa la vista previa del teléfono, con el modo
 * [RenderMode.Projector]: es la única ventana que puede capturar el PPTX.
 */
@Composable
fun ProjectionScreen(
    content: ProjectionContent?,
    index: Int,
    background: Background,
    black: Boolean,
    textScale: Float = 1f,
    idleMode: IdleMode = IdleMode.LOGO,
    idleLogoPath: String? = null,
    onPptxThumbnail: ((ImportedFile, Int, ByteArray) -> Unit)? = null
) {
    ContentRenderer(
        content = content,
        index = index,
        background = background,
        black = black,
        mode = RenderMode.Projector,
        textScale = textScale,
        idleMode = idleMode,
        idleLogoPath = idleLogoPath,
        onPptxThumbnail = onPptxThumbnail
    )
}