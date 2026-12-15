package com.frc.multimedia.data.catalog

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Comprueba que el catálogo de fábrica (assets/songs/default.json) se puede
 * decodificar con la misma configuración que usa la app. Es la red de
 * seguridad del seed: si el JSON deja de ser válido, este test falla.
 */
class DefaultCatalogTest {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Test
    fun elCatalogoDeFabricaTiene160CancionesYSeDecodifica() {
        val file = File("src/main/assets/songs/default.json")
        val text = file.readText(Charsets.UTF_8)
        val catalog = json.decodeFromString<CatalogFile>(text)
        assertEquals(160, catalog.songs.size)
        assertTrue("factoryRevision debe ser >= 1", catalog.factoryRevision >= 1)
        assertEquals("001", catalog.songs.first().number)
        assertEquals("Te Alabare", catalog.songs.first().title)
    }
}
