package com.frc.multimedia.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongSearchTest {
    private val first = Song("1", "001", "Cuán grande es Él", stanzas = listOf(listOf("Cántale al Señor")))
    private val second = Song("2", "010", "Adoración", chorus = listOf("Gloria a Dios"))
    private val unnumbered = Song("3", "", "Aleluya")
    private val songs = listOf(unnumbered, second, first)

    @Test
    fun `encuentra una cancion por titulo y por numero`() {
        assertEquals(listOf(first), songs.matchingSongs("Cuán grande"))
        assertEquals(listOf(second), songs.matchingSongs("010"))
    }

    @Test
    fun `encuentra titulos sin tilde y sin distinguir mayusculas`() {
        assertEquals(listOf(first), songs.matchingSongs("  CUAN grande es EL  "))
    }

    @Test
    fun `busca tambien en estrofas y coro`() {
        assertEquals(listOf(first), songs.matchingSongs("cantale al senor"))
        assertEquals(listOf(second), songs.matchingSongs("Gloria a Dios"))
    }

    @Test
    fun `una consulta sin coincidencias devuelve una lista vacia`() {
        assertTrue(songs.matchingSongs("no existe esta cancion").isEmpty())
    }

    @Test
    fun `una consulta en blanco conserva el orden por numero`() {
        assertEquals(listOf(first, second, unnumbered), songs.matchingSongs("  \t "))
    }

    @Test
    fun `acepta tildes compuestas y descompuestas y un catalogo vacio`() {
        assertEquals(listOf(first), songs.matchingSongs("cua\u0301n"))
        assertTrue(emptyList<Song>().matchingSongs("cuan").isEmpty())
    }
}
