package com.frc.multimedia.data.catalog

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frc.multimedia.core.AdoroJson
import com.frc.multimedia.core.model.Song
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

@RunWith(AndroidJUnit4::class)
class SongCatalogTest {

    private lateinit var catalog: SongCatalog
    private lateinit var context: Context
    private lateinit var directory: File

    @Before
    fun setUp() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        directory = Files.createTempDirectory(appContext.cacheDir.toPath(), "songs-test-").toFile()
        context = object : ContextWrapper(appContext) {
            override fun getFilesDir(): File = directory
            override fun getCacheDir(): File = directory
        }
        catalog = SongCatalog(context)
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun song(id: String, title: String, number: String = "001") = Song(
        id = id,
        number = number,
        title = title,
        stanzas = listOf(listOf("primera línea")),
        chorus = listOf("coro")
    )

    @Test
    fun guardarYRecargarConservaLasCanciones() {
        catalog.save(listOf(song("a", "Alabado"), song("b", "Cuán grande", "002")))
        val loaded = catalog.load()
        assertEquals(2, loaded.size)
        assertEquals("Alabado", loaded.first().title)
        assertEquals(listOf("coro"), loaded.first().chorus)
    }

    @Test
    fun exportarEImportarMantieneElCatalogo() {
        catalog.save(listOf(song("a", "Alabado")))
        val file = File(context.cacheDir, "catalogo.json")
        val uri = Uri.fromFile(file)
        assertTrue(catalog.exportTo(uri))
        catalog.save(listOf(song("b", "Otra", "002")))
        val result = catalog.importFrom(uri, overwrite = false)
        assertEquals(1, result.added)
        assertEquals(2, catalog.load().size)
    }

    @Test
    fun importarConElMismoIdentificadorActualizaLaCancion() {
        catalog.save(listOf(song("a", "Alabado")))
        val file = File(context.cacheDir, "catalogo2.json")
        val uri = Uri.fromFile(file)
        val exportCatalog = SongCatalog(context)
        exportCatalog.save(listOf(song("a", "Alabado editado")))
        assertTrue(exportCatalog.exportTo(uri))

        val result = catalog.importFrom(uri, overwrite = true)
        assertEquals(1, result.updated)
        assertEquals("Alabado editado", catalog.load().first().title)
        assertEquals(1, catalog.load().size)
    }

    @Test
    fun importarUnArchivoIlegibleNoRompeElCatalogo() {
        catalog.save(listOf(song("a", "Alabado")))
        val file = File(context.cacheDir, "roto.json")
        file.writeText("{ esto no es json")
        val result = catalog.importFrom(Uri.fromFile(file), overwrite = false)
        assertTrue(result.error != null)
        assertEquals(1, catalog.load().size)
    }

    @Test
    fun alActualizarFusionaLaFabricaYRespetaLasEdiciones() {
        // Un catálogo guardado por una versión anterior (sin factoryRevision):
        // una canción de fábrica editada y una propia.
        val edited = song("default-001", "Mi versión").copy(updatedAt = 123L)
        val mine = song("user-1", "Mía").copy(isUserCreated = true, updatedAt = 5L)
        val file = File(directory, "songs/catalog.json")
        file.parentFile!!.mkdirs()
        file.writeText(
            AdoroJson.storage.encodeToString(CatalogFile(factoryRevision = 0, songs = listOf(edited, mine)))
        )

        val loaded = SongCatalog(context).load()

        assertTrue("debe incluir las 160 de fábrica y la propia", loaded.size == 161)
        assertEquals("Mi versión", loaded.first { it.id == "default-001" }.title)
        assertEquals("Mía", loaded.first { it.id == "user-1" }.title)
        // Una segunda lectura ya no vuelve a fusionar.
        assertEquals(161, SongCatalog(context).load().size)
    }

    @Test
    fun noSobrescribeUnCatalogoQueNoSePuedeLeer() {
        catalog.save(listOf(song("a", "Alabado")))
        val file = File(directory, "songs/catalog.json")
        file.writeText("{ilegible")
        assertTrue(!SongRepository(context).addOrUpdate(song("b", "Otra")))
        assertEquals("{ilegible", file.readText())
    }
}
