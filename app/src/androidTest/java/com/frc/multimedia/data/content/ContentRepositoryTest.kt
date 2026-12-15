package com.frc.multimedia.data.content

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class ContentRepositoryTest {

    private lateinit var repository: ContentRepository
    private lateinit var directory: File
    private lateinit var testContext: Context

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        directory = Files.createTempDirectory(context.cacheDir.toPath(), "content-test-").toFile()
        testContext = object : ContextWrapper(context) {
            override fun getFilesDir(): File = directory
        }
        repository = ContentRepository(testContext)
    }

    private fun sourceFile(name: String, content: ByteArray): Uri {
        val file = File(directory, name)
        file.writeBytes(content)
        return Uri.fromFile(file)
    }

    private fun png(width: Int): ByteArray = ByteArrayOutputStream().use { output ->
        val bitmap = Bitmap.createBitmap(width, 4, Bitmap.Config.ARGB_8888)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        output.toByteArray()
    }

    @Test
    fun importaUnArchivoYGuardaSuHashYTamano() {
        val bytes = png(128)
        val uri = sourceFile("origen.bin", bytes)
        val imported = repository.importFrom(uri, "origen.bin", "IMAGE")
        assertNotNull(imported)
        assertTrue(imported!!.hash.isNotBlank())
        assertEquals(bytes.size.toLong(), imported.size)
        assertEquals(1, repository.files.value.count { it.id == imported.id })
    }

    @Test
    fun elMismoContenidoNoSeDuplica() {
        val bytes = png(32)
        val first = repository.importFrom(sourceFile("a.bin", bytes), "a.bin", "IMAGE")!!
        val second = repository.importFrom(sourceFile("b.bin", bytes), "b.bin", "IMAGE")!!
        // El mismo contenido devuelve la entrada existente, sin copia nueva.
        assertEquals(first.id, second.id)
        assertEquals(1, repository.files.value.count { it.hash == first.hash })
    }

    @Test
    fun contenidosDistintosSiSeGuardanPorSeparado() {
        val first = repository.importFrom(sourceFile("c.bin", png(64)), "c.bin", "IMAGE")!!
        val second = repository.importFrom(sourceFile("d.bin", png(65)), "d.bin", "IMAGE")!!
        assertTrue(first.id != second.id)
        assertEquals(2, repository.files.value.count { it.hash.isNotBlank() && it.id in listOf(first.id, second.id) })
    }

    @Test
    fun borrarEliminaElArchivoYSuEntrada() {
        val imported = repository.importFrom(sourceFile("e.bin", png(32)), "e.bin", "IMAGE")!!
        val path = imported.path
        repository.delete(imported)
        assertNull(repository.byId(imported.id))
        assertTrue(!File(path).exists())
    }

    @Test
    fun elHashPermiteBuscarElArchivoPorContenido() {
        val imported = repository.importFrom(sourceFile("f.bin", png(128)), "f.bin", "IMAGE")!!
        assertEquals(imported.id, repository.byHash(imported.hash)?.id)
        assertNull(repository.byHash(""))
    }

    @Test
    fun noGuardaUnPdfIlegibleNiUnArchivoConHashIncorrecto() {
        assertNull(repository.importFrom(sourceFile("roto.pdf", byteArrayOf(1, 2)), "roto.pdf", "PDF"))
        assertNull(repository.importFrom(sourceFile("foto.png", png(8)), "foto.png", "IMAGE", "0".repeat(64)))
        assertTrue(repository.files.value.isEmpty())
    }

    @Test
    fun rechazaUnPngConDimensionesValidasYPixelesDanados() {
        // PNG de 64 × 64 con una cabecera correcta y un bloque IDAT inválido.
        val bytes = Base64.decode(
            "iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAIAAAAlC+aJAAAAIElEQVR4nP///////////////////////////////////////x6S5XYAAAAASUVORK5CYII=",
            Base64.DEFAULT
        )
        assertNull(repository.importFrom(sourceFile("rota.png", bytes), "rota.png", "IMAGE"))
        assertTrue(repository.files.value.isEmpty())
    }

    @Test
    fun unPptxCuentaSoloLasDiapositivasDeclaradas() {
        val parts = mapOf(
            "ppt/presentation.xml" to """
                <p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                    xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                    <p:sldIdLst><p:sldId id="256" r:id="rId1"/><p:sldId id="257" r:id="rId2"/></p:sldIdLst>
                </p:presentation>
            """.trimIndent(),
            "ppt/_rels/presentation.xml.rels" to """
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide1.xml"/>
                    <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="/ppt/slides/slide2.xml"/>
                </Relationships>
            """.trimIndent(),
            "ppt/slides/slide1.xml" to "<sld/>",
            "ppt/slides/slide2.xml" to "<sld/>",
            "ppt/slides/slide99.xml" to "<sld/>"
        )
        val file = File(directory, "diapositivas.pptx")
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((path, contents) in parts) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(contents.toByteArray())
                zip.closeEntry()
            }
        }
        val imported = repository.importFrom(Uri.fromFile(file), file.name, "PPTX")
        assertEquals(2, imported?.slideCount)
    }

    @Test
    fun unIndiceIlegibleSeConserva() {
        val index = File(directory, "content/index.json")
        index.parentFile?.mkdirs()
        index.writeText("[ilegible")
        val reopened = ContentRepository(testContext)
        assertTrue(!reopened.indexReadable.value)
        assertNull(reopened.importFrom(sourceFile("foto.png", png(8)), "foto.png", "IMAGE"))
        assertEquals("[ilegible", index.readText())
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }
}
