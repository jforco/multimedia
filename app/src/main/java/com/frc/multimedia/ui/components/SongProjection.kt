package com.frc.multimedia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.frc.multimedia.content.song.SlideKind
import com.frc.multimedia.content.song.Slides
import com.frc.multimedia.core.model.Background
import com.frc.multimedia.core.model.Song

/**
 * Proyección de una canción: siempre 4:3 (letterbox) aunque el proyector sea
 * 16:9. La usan la ventana del proyector y la vista previa del teléfono.
 */
@Composable
internal fun SongProjection(
    song: Song,
    index: Int,
    background: Background,
    textScale: Float,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        // Las canciones siempre se proyectan en 4:3, aunque el proyector sea 16:9.
        val aspect = 4f / 3f
        val width = if (maxWidth / maxHeight > aspect) maxHeight * aspect else maxWidth
        val height = width / aspect

        Box(
            modifier = Modifier
                .size(width, height)
                .background(Brush.verticalGradient(background.colors))
        ) {
            val slide = Slides.songSlide(song, index)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(width * 0.055f, height * 0.06f),
                contentAlignment = Alignment.Center
            ) {
                val heightPx = constraints.maxHeight.toFloat()
                val cover = slide.kind == SlideKind.COVER
                val basePx = when (slide.kind) {
                    SlideKind.COVER -> heightPx * 0.115f
                    SlideKind.CHORUS -> heightPx * 0.082f
                    SlideKind.STANZA -> if (slide.lines.size > 6) heightPx * 0.058f else heightPx * 0.075f
                } * textScale
                val fontSp = with(LocalDensity.current) { basePx.toSp() }
                val textStyle = if (cover) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (slide.kind == SlideKind.CHORUS) {
                        Text(
                            text = "CORO",
                            color = background.textColor.copy(alpha = 0.7f),
                            fontSize = fontSp * 0.42f,
                            modifier = Modifier.padding(bottom = height * 0.025f)
                        )
                    }
                    BasicText(
                        text = if (cover) slide.label else slide.lines.joinToString("\n"),
                        modifier = Modifier.weight(1f, fill = false),
                        style = textStyle.copy(color = background.textColor, textAlign = TextAlign.Center, lineHeight = 1.22.em),
                        autoSize = TextAutoSize.StepBased(minFontSize = 1.sp, maxFontSize = fontSp.value.coerceAtLeast(1f).sp)
                    )
                    val number = slide.lines.firstOrNull()
                    if (cover && !number.isNullOrBlank()) {
                        Text(
                            text = number,
                            color = background.textColor.copy(alpha = 0.85f),
                            fontSize = fontSp * 0.45f,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = height * 0.03f)
                        )
                    }
                }
            }
        }
    }
}