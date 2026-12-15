package com.frc.multimedia.data.catalog

import com.frc.multimedia.core.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FactoryMergeTest {

    private fun factory(id: String, title: String) =
        Song(id = id, number = id.takeLast(3), title = title, stanzas = listOf(listOf("línea")))

    @Test
    fun anadeLasCancionesDeFabricaQueFaltan() {
        val result = FactoryMerge.merge(
            saved = listOf(factory("default-001", "Uno")),
            factory = listOf(factory("default-001", "Uno"), factory("default-002", "Dos"))
        )
        assertEquals(listOf("default-001", "default-002"), result.songs.map { it.id })
        assertEquals(1, result.added)
        assertEquals(0, result.updated)
    }

    @Test
    fun renuevaUnaCancionDeFabricaQueElUsuarioNoHaTocado() {
        val result = FactoryMerge.merge(
            saved = listOf(factory("default-001", "Titulo viejo")),
            factory = listOf(factory("default-001", "Título corregido"))
        )
        assertEquals("Título corregido", result.songs.single().title)
        assertEquals(1, result.updated)
        assertEquals(0, result.added)
    }

    @Test
    fun noPisaUnaCancionDeFabricaEditadaPorElUsuario() {
        val edited = factory("default-001", "Mi versión").copy(updatedAt = 1_700_000_000_000L)
        val result = FactoryMerge.merge(
            saved = listOf(edited),
            factory = listOf(factory("default-001", "Título de fábrica"))
        )
        assertSame(edited, result.songs.single())
        assertEquals(0, result.updated)
    }

    @Test
    fun noTocaLasCancionesCreadasPorElUsuario() {
        val mine = factory("user-1", "Mía").copy(isUserCreated = true, updatedAt = 5L)
        val result = FactoryMerge.merge(
            saved = listOf(mine),
            factory = listOf(factory("default-001", "Uno"))
        )
        assertEquals(listOf("user-1", "default-001"), result.songs.map { it.id })
        assertSame(mine, result.songs.first())
    }

    @Test
    fun ignoraEnLaFabricaUnaCancionMarcadaComoDelUsuario() {
        val result = FactoryMerge.merge(
            saved = emptyList(),
            factory = listOf(factory("x", "X").copy(isUserCreated = true))
        )
        assertEquals(0, result.songs.size)
    }

    @Test
    fun noCambiaNadaSiElCatalogoYaEstaAlDia() {
        val songs = listOf(factory("default-001", "Uno"), factory("default-002", "Dos"))
        val result = FactoryMerge.merge(saved = songs, factory = songs)
        assertEquals(songs, result.songs)
        assertEquals(0, result.added + result.updated)
    }
}
