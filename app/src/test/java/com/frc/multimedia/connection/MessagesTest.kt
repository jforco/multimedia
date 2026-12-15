package com.frc.multimedia.connection

import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.Song
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun `el estado de una cancion sobrevive al viaje por el bluetooth`() {
        val song = Song(
            id = "s1",
            number = "001",
            title = "Alabado seas Señor",
            stanzas = listOf(listOf("Alabado seas Señor")),
            chorus = listOf("sea el Señor")
        )
        val message = StateMessage(
            contentType = "SONG",
            contentId = "s1",
            title = song.title,
            slideIndex = 2,
            slideCount = 3,
            backgroundId = "celeste",
            black = false,
            song = song
        )
        val decoded = json.decodeFromString<StateMessage>(json.encodeToString(message))
        assertEquals(message, decoded)
    }

    @Test
    fun `el estado de un archivo importado sobrevive al viaje`() {
        val file = ImportedFile(
            id = "f1",
            name = "presentación.pptx",
            type = "PPTX",
            path = "/datos/f1/presentación.pptx",
            slideCount = 12,
            size = 4096L,
            hash = "abc123"
        )
        val message = StateMessage(
            contentType = "PPTX",
            contentId = "f1",
            title = file.name,
            slideIndex = 0,
            slideCount = 12,
            backgroundId = "celeste",
            black = true,
            file = file
        )
        val decoded = json.decodeFromString<StateMessage>(json.encodeToString(message))
        assertEquals(file, decoded?.file)
        assertTrue(decoded?.black == true)
    }

    @Test
    fun `la oferta de archivo lleva el hash para no duplicar`() {
        val offer = FileOfferMessage(
            transferId = "t1",
            name = "documento.pdf",
            type = "PDF",
            size = 2048L,
            slideCount = 3,
            hash = "hash123"
        )
        val decoded = json.decodeFromString<FileOfferMessage>(json.encodeToString(offer))
        assertEquals("hash123", decoded.hash)
        assertEquals(2048L, decoded.size)
    }

    @Test
    fun `la respuesta de archivo listo indica si hay que enviarlo`() {
        val skip = json.decodeFromString<FileReadyMessage>(
            json.encodeToString(FileReadyMessage("t1", ready = false, fileId = "f9"))
        )
        assertEquals(false, skip.ready)
        assertEquals("f9", skip.fileId)

        val accept = json.decodeFromString<FileReadyMessage>(
            json.encodeToString(FileReadyMessage("t1", ready = true))
        )
        assertEquals(true, accept.ready)
    }

    @Test
    fun `los comandos traveled con su argumento`() {
        val decoded = json.decodeFromString<CommandMessage>(
            json.encodeToString(CommandMessage("GOTO", "3"))
        )
        assertEquals("GOTO", decoded.command)
        assertEquals("3", decoded.arg)
    }
}
