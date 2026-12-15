package com.frc.multimedia.core.model

import com.frc.multimedia.data.projection.ProjectionState
import com.frc.multimedia.data.projection.applyTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El comando es una sola pieza: se serializa, se reconstruye y se aplica con
 * las mismas reglas en el presentador local, en la simulación y por Bluetooth.
 * Esta prueba es la que impide que vuelvan a aparecer copias divergentes.
 */
class CommandTest {

    private val song = Song(
        id = "s1",
        number = "101",
        title = "Te Alabare",
        stanzas = listOf(listOf("Un verso"), listOf("Otro verso")),
        chorus = listOf("Estribillo")
    )
    private val otherSong = Song(id = "s2", number = "102", title = "Otra", stanzas = listOf(listOf("Verso")))
    private val pdf = ImportedFile("f1", "documento.pdf", "PDF", "/tmp/documento.pdf", slideCount = 3)
    private val image = ImportedFile("f2", "foto.jpg", "IMAGE", "/tmp/foto.jpg", slideCount = 1)

    private val songs = listOf(song, otherSong)
    private val files = listOf(pdf, image)

    private fun ProjectionState.apply(command: Command): CommandResult =
        command.applyTo(this, songs, files)

    @Test
    fun `los once comandos sobreviven al viaje por el cable`() {
        val commands = listOf(
            Command.Next,
            Command.Previous,
            Command.Goto(3),
            Command.SelectSong("s1"),
            Command.SelectFile("f1"),
            Command.SetBackground("celeste"),
            Command.Black,
            Command.Unblack,
            Command.ShowCover,
            Command.Chorus,
            Command.BackToList
        )
        for (command in commands) {
            val name = command.wireName
            val arg = command.wireArg
            assertEquals("no coincide $name", command, Command.fromWire(name, arg))
        }
    }

    @Test
    fun `nombre y argumento son los del protocolo`() {
        assertEquals("NEXT", Command.Next.wireName)
        assertEquals("BACK_TO_LIST", Command.BackToList.wireName)
        assertEquals("7", Command.Goto(7).wireArg)
        assertEquals("s1", Command.SelectSong("s1").wireArg)
        assertEquals("f1", Command.SelectFile("f1").wireArg)
        assertEquals("celeste", Command.SetBackground("celeste").wireArg)
        assertNull(Command.Next.wireArg)
        assertNull(Command.Black.wireArg)
    }

    @Test
    fun `un mensaje del cable que no se entiende se ignora`() {
        assertNull(Command.fromWire("NO_EXISTE", null))
        assertNull(Command.fromWire("GOTO", "abc"))
        assertNull(Command.fromWire("SELECT_SONG", null))
        assertNull(Command.fromWire("SELECT_FILE", null))
        assertNull(Command.fromWire("BACKGROUND", null))
    }

    @Test
    fun `siguiente y anterior recorren la cancion sin salirse`() {
        val state = ProjectionState()
        state.open(ProjectionContent.SongContent(song))
        state.apply(Command.Next)
        assertEquals(1, state.slideIndex.value)
        state.apply(Command.Next)
        assertEquals(2, state.slideIndex.value)
        state.apply(Command.Next)
        assertEquals(3, state.slideIndex.value)
        state.apply(Command.Previous)
        assertEquals(2, state.slideIndex.value)
        state.apply(Command.Previous)
        state.apply(Command.Previous)
        assertEquals(0, state.slideIndex.value)
        // Siguiente no pasa de la última (3 de 4).
        state.apply(Command.Goto(3))
        state.apply(Command.Next)
        assertEquals(3, state.slideIndex.value)
    }

    @Test
    fun `ir a una diapositiva fuera de rango no cambia nada`() {
        val state = ProjectionState()
        state.open(ProjectionContent.SongContent(song), startIndex = 1)
        state.apply(Command.Goto(99))
        assertEquals(1, state.slideIndex.value)
        state.apply(Command.Goto(-1))
        assertEquals(1, state.slideIndex.value)
    }

    @Test
    fun `fondo y negro se aplican al estado`() {
        val state = ProjectionState()
        state.apply(Command.SetBackground("noche"))
        assertEquals("noche", state.backgroundId.value)
        state.apply(Command.Black)
        assertTrue(state.black.value)
        state.apply(Command.Unblack)
        assertEquals(false, state.black.value)
    }

    @Test
    fun `portada vuelve a la primera y coro salta al estribillo`() {
        val state = ProjectionState()
        state.open(ProjectionContent.SongContent(song), startIndex = 2)
        state.apply(Command.ShowCover)
        assertEquals(0, state.slideIndex.value)
        state.apply(Command.Chorus)
        assertEquals(3, state.slideIndex.value)
    }

    @Test
    fun `coro sin cancion proyectada no hace nada`() {
        val state = ProjectionState()
        assertEquals(CommandResult.Applied, state.apply(Command.Chorus))
        assertNull(state.content.value)
    }

    @Test
    fun `seleccionar cancion abre la cancion`() {
        val state = ProjectionState()
        assertEquals(CommandResult.Applied, state.apply(Command.SelectSong("s2")))
        val content = state.content.value as? ProjectionContent.SongContent
        assertEquals("Otra", content?.song?.title)
    }

    @Test
    fun `una cancion que no existe avisa y no cambia el estado`() {
        val state = ProjectionState()
        state.open(ProjectionContent.SongContent(song))
        assertEquals(CommandResult.SongMissing, state.apply(Command.SelectSong("desconocida")))
        assertEquals("Te Alabare", (state.content.value as ProjectionContent.SongContent).song.title)
    }

    @Test
    fun `seleccionar archivo elige visor segun el tipo`() {
        val state = ProjectionState()
        assertEquals(CommandResult.Applied, state.apply(Command.SelectFile("f1")))
        assertTrue(state.content.value is ProjectionContent.DeckContent)
        state.apply(Command.SelectFile("f2"))
        assertTrue(state.content.value is ProjectionContent.ImageContent)
    }

    @Test
    fun `un archivo que no existe avisa y no cambia el estado`() {
        val state = ProjectionState()
        assertEquals(CommandResult.FileMissing, state.apply(Command.SelectFile("desconocido")))
        assertNull(state.content.value)
    }

    @Test
    fun `volver a la lista cierra la proyeccion`() {
        val state = ProjectionState()
        state.open(ProjectionContent.SongContent(song))
        assertEquals(CommandResult.Applied, state.apply(Command.BackToList))
        assertNull(state.content.value)
        assertEquals(0, state.slideIndex.value)
    }
}