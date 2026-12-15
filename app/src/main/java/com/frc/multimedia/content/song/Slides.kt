package com.frc.multimedia.content.song

import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.core.model.Song

enum class SlideKind { COVER, STANZA, CHORUS }

data class SongSlide(
    val kind: SlideKind,
    val label: String,
    val lines: List<String>
)

/**
 * Convierte una canción en una secuencia de diapositivas:
 * portada, estrofas y coro (el coro es la última, de acceso manual).
 */
object Slides {

    fun count(content: ProjectionContent): Int = when (content) {
        is ProjectionContent.SongContent ->
            1 + content.song.stanzas.size + if (content.song.hasChorus) 1 else 0
        is ProjectionContent.DeckContent -> content.file.slideCount.coerceAtLeast(1)
        is ProjectionContent.ImageContent -> 1
    }

    fun songSlide(song: Song, index: Int): SongSlide {
        return when {
            index <= 0 -> SongSlide(SlideKind.COVER, song.title, listOf(song.number))
            index <= song.stanzas.size ->
                SongSlide(SlideKind.STANZA, "Estrofa $index", song.stanzas[index - 1])
            else -> SongSlide(SlideKind.CHORUS, "Coro", song.chorus ?: emptyList())
        }
    }

    fun chorusIndex(song: Song): Int = 1 + song.stanzas.size
}
