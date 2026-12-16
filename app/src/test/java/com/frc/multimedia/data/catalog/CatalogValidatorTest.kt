package com.frc.multimedia.data.catalog

import com.frc.multimedia.core.AdoroJson
import com.frc.multimedia.core.model.Song
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CatalogValidatorTest {

    private fun song(id: String = "a", title: String = "Titulo") =
        Song(id = id, number = "001", title = title, stanzas = listOf(listOf("linea")))

    private fun check(vararg songs: Song, version: Int = 1) =
        CatalogValidator.validate(CatalogFile(version = version, songs = songs.toList()))

    @Test
    fun aceptaUnCatalogoNormal() {
        assertNull(check(song("a"), song("b")))
    }

    @Test
    fun aceptaUnCatalogoVacio() {
        assertNull(check())
    }

    @Test
    fun elCatalogoDeFabricaPasaLaValidacion() {
        val text = File("src/main/assets/songs/default.json").readText()
        val file = AdoroJson.storage.decodeFromString<CatalogFile>(text)
        assertNull(CatalogValidator.validate(file))
        assertTrue(text.length < CatalogValidator.MAX_FILE_BYTES / 10)
    }

    @Test
    fun rechazaIdentificadoresRepetidos() {
        assertTrue(check(song("a"), song("a", "Otra"))!!.contains("repetido"))
    }

    @Test
    fun rechazaIdentificadorOTituloVacios() {
        assertNotNull(check(song(id = " ")))
        assertNotNull(check(song(title = "")))
    }

    @Test
    fun rechazaCamposDemasiadoLargos() {
        assertNotNull(check(song(id = "x".repeat(CatalogValidator.MAX_ID + 1))))
        assertNotNull(check(song(title = "x".repeat(CatalogValidator.MAX_TITLE + 1))))
        val longLine = song().copy(stanzas = listOf(listOf("x".repeat(CatalogValidator.MAX_LINE_LENGTH + 1))))
        assertNotNull(check(longLine))
    }

    @Test
    fun rechazaDemasiadasEstrofasOCanciones() {
        val manyStanzas = song().copy(stanzas = List(CatalogValidator.MAX_STANZAS + 1) { listOf("l") })
        assertNotNull(check(manyStanzas))
        val many = (0..CatalogValidator.MAX_SONGS).map { song("id$it") }
        assertNotNull(CatalogValidator.validate(CatalogFile(songs = many)))
    }

    @Test
    fun rechazaUnaVersionMasNuevaDelFormato() {
        assertTrue(check(song(), version = CatalogValidator.SUPPORTED_VERSION + 1)!!.contains("versión"))
    }
}
