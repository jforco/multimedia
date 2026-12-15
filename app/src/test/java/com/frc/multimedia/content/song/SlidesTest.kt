package com.frc.multimedia.content.song

import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.core.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlidesTest {

    private val song = Song(
        id = "s1",
        number = "001",
        title = "Alabado seas Señor",
        stanzas = listOf(
            listOf("Alabado seas Señor", "por tu inmenso amor"),
            listOf("Eres luz en mi camino")
        ),
        chorus = listOf("Alabado, alabado", "sea el Señor")
    )

    @Test
    fun `la secuencia es portada estrofas y coro`() {
        val content = ProjectionContent.SongContent(song)
        assertEquals(4, Slides.count(content))
    }

    @Test
    fun `sin coro no hay diapositiva de coro`() {
        val content = ProjectionContent.SongContent(song.copy(chorus = null))
        assertEquals(3, Slides.count(content))
    }

    @Test
    fun `la primera diapositiva es la portada`() {
        val slide = Slides.songSlide(song, 0)
        assertEquals(SlideKind.COVER, slide.kind)
        assertEquals("Alabado seas Señor", slide.label)
        assertEquals(listOf("001"), slide.lines)
    }

    @Test
    fun `las estrofas van en orden y el coro es la ultima`() {
        assertEquals(SlideKind.STANZA, Slides.songSlide(song, 1).kind)
        assertEquals(SlideKind.STANZA, Slides.songSlide(song, 2).kind)
        assertEquals(SlideKind.CHORUS, Slides.songSlide(song, 3).kind)
        assertEquals(3, Slides.chorusIndex(song))
        assertTrue(Slides.songSlide(song, 3).lines.contains("Alabado, alabado"))
    }

    @Test
    fun `un pdf cuenta sus paginas y una imagen una`() {
        val pdf = com.frc.multimedia.core.model.ImportedFile(
            id = "f1", name = "doc.pdf", type = "PDF", path = "/tmp/doc.pdf", slideCount = 7
        )
        val image = com.frc.multimedia.core.model.ImportedFile(
            id = "f2", name = "foto.png", type = "IMAGE", path = "/tmp/foto.png", slideCount = 1
        )
        assertEquals(7, Slides.count(ProjectionContent.DeckContent(pdf)))
        assertEquals(1, Slides.count(ProjectionContent.ImageContent(image)))
    }
}
