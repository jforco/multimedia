package com.frc.multimedia.util

import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File
import java.util.UUID

/** Carga de imágenes locales (sustituye a Coil): reducción, orientación y errores. */
@RunWith(Parameterized::class)
class LocalImagesTest(private val legacy: Boolean) {
    companion object {
        /** Se prueba la ruta moderna (ImageDecoder) y la de Android 8 (BitmapFactory). */
        @JvmStatic
        @Parameterized.Parameters(name = "rutaAntigua={0}")
        fun modes() = listOf(false, true)
    }

    private lateinit var dir: File

    @Before
    fun setUp() {
        LocalImages.forceLegacyDecoder = legacy
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        dir = File(cache, "localimages-${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        LocalImages.forceLegacyDecoder = false
        dir.deleteRecursively()
    }

    private fun jpeg(name: String, width: Int, height: Int, orientation: Int? = null): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
        }
        val file = File(dir, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        if (orientation != null) {
            ExifInterface(file.path).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }
        }
        return file
    }

    @Test
    fun reduceLaImagenAlLadoMaximoSinDeformarla() {
        val bitmap = LocalImages.load(jpeg("grande.jpg", 400, 200), 100)
        assertNotNull(bitmap)
        assertEquals(100, bitmap!!.width)
        assertEquals(50, bitmap.height)
    }

    @Test
    fun nuncaAmpliaUnaImagenPequena() {
        val bitmap = LocalImages.load(jpeg("pequena.jpg", 60, 40), 2048)
        assertNotNull(bitmap)
        assertEquals(60, bitmap!!.width)
        assertEquals(40, bitmap.height)
    }

    @Test
    fun respetaLaOrientacionExif() {
        // Una foto de 400×200 con «girar 90°» se ve como 200×400 (vertical).
        val bitmap = LocalImages.load(
            jpeg("girada.jpg", 400, 200, ExifInterface.ORIENTATION_ROTATE_90), 2048
        )
        assertNotNull(bitmap)
        assertTrue("debía quedar vertical", bitmap!!.height > bitmap.width)
        assertEquals(200, bitmap.width)
        assertEquals(400, bitmap.height)
    }

    @Test
    fun unArchivoQueNoEsImagenDevuelveNull() {
        val file = File(dir, "texto.png").apply { writeText("esto no es una imagen") }
        assertNull(LocalImages.load(file, 100))
        assertNull(LocalImages.load(File(dir, "no-existe.png"), 100))
    }

    @Test
    fun laSegundaCargaSaleDeLaCache() {
        val file = jpeg("cache.jpg", 120, 80)
        assertNull(LocalImages.cached(file, 100))
        val first = LocalImages.load(file, 100)
        assertNotNull(first)
        assertTrue(LocalImages.cached(file, 100) === first)
    }
}
