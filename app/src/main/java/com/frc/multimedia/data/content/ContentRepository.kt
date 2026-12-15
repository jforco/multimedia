package com.frc.multimedia.data.content

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.AtomicFile
import android.util.Log
import android.util.Xml
import com.frc.multimedia.content.pdf.PdfPageCache
import com.frc.multimedia.core.AdoroJson
import com.frc.multimedia.core.model.ContentType
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.util.readTextOrNull
import com.frc.multimedia.util.sha256
import com.frc.multimedia.util.writeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.net.URI
import java.util.UUID
import java.util.zip.ZipFile

private const val TAG = "AdoroContent"

/**
 * Contenido importado por el usuario.
 *
 * Cada archivo se guarda una sola vez: se calcula su SHA-256 y, si el
 * teléfono ya tiene ese contenido (porque se importó antes o porque llegó
 * desde el control remoto), se reutiliza la copia existente en lugar de
 * duplicarla.
 */
class ContentRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val contentDir: File
        get() = File(context.filesDir, "content")

    private val index = AtomicFile(File(contentDir, "index.json"))
    private val indexLock = Any()

    private val _files = MutableStateFlow<List<ImportedFile>>(emptyList())
    val files: StateFlow<List<ImportedFile>> = _files.asStateFlow()

    /** Si el índice se pudo leer; lo observa la interfaz para avisar. */
    private val _indexReadable = MutableStateFlow(true)
    val indexReadable: StateFlow<Boolean> = _indexReadable.asStateFlow()

    init {
        _indexReadable.value = try {
            _files.value = index.readTextOrNull()?.let { AdoroJson.storage.decodeFromString(it) } ?: emptyList()
            true
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo leer el índice de contenido importado", e)
            false
        }
        if (_indexReadable.value) scope.launch { hashMissingFiles() }
    }

    private fun saveIndex(files: List<ImportedFile>) {
        index.writeText(AdoroJson.storage.encodeToString(files))
        _files.value = files
    }

    fun byId(id: String): ImportedFile? = _files.value.firstOrNull { it.id == id }

    /** Busca un archivo con el mismo contenido (SHA-256). */
    fun byHash(hash: String): ImportedFile? {
        if (hash.isBlank()) return null
        return _files.value.firstOrNull { it.hash.equals(hash, ignoreCase = true) && File(it.path).isFile }
    }

    fun filesOfType(type: String): List<ImportedFile> =
        _files.value.filter { it.type == type }.sortedByDescending { it.addedAt }

    /**
     * Importa un archivo desde un URI de Android.
     *
     * - Si el teléfono ya tiene ese contenido, no se copia nada: se devuelve
     *   el archivo existente (no hay duplicados).
     * - Si no, se guarda una copia en el almacenamiento de la app y se
     *   registra con su tamaño y su hash.
     */
    fun importFrom(
        uri: Uri,
        displayName: String,
        type: String,
        expectedHash: String = ""
    ): ImportedFile? {
        if (!indexReadable.value) return null
        val temp = File(contentDir, "import-${UUID.randomUUID()}.tmp")
        return try {
            contentDir.mkdirs()
            if (!ContentLimits.hasRoomFor(contentDir, 0)) throw ContentRejectedException(ContentLimits.noSpaceMessage)
            var bytes = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        bytes += read
                        if (bytes > ContentLimits.MAX_FILE_BYTES) {
                            throw ContentRejectedException(ContentLimits.tooLargeMessage)
                        }
                    }
                }
            } ?: return null
            val hash = sha256(temp) ?: return null
            if (expectedHash.isNotEmpty() && !hash.equals(expectedHash, ignoreCase = true)) return null

            val slideCount = when (ContentType.fromWire(type)) {
                ContentType.PDF -> PdfPageCache.pageCount(temp.path)
                ContentType.PPTX -> countPptxSlides(temp)
                ContentType.IMAGE -> if (canDecodeImage(temp)) 1 else 0
                null -> 0
            }
            if (slideCount == 0) return null

            synchronized(indexLock) {
                byHash(hash)?.let { existing ->
                    if (existing.slideCount == slideCount) return existing
                    val corrected = existing.copy(slideCount = slideCount)
                    saveIndex(_files.value.map { if (it.id == existing.id) corrected else it })
                    return corrected
                }
                val id = UUID.randomUUID().toString()
                val dir = File(contentDir, id).apply { mkdirs() }
                val safeName = displayName.replace(Regex("[^A-Za-z0-9._ -]"), "_")
                    .take(180).takeUnless { it.isBlank() || it == "." || it == ".." } ?: "archivo"
                val dest = File(dir, safeName)
                try {
                    if (!temp.renameTo(dest)) temp.copyTo(dest)
                    val file = ImportedFile(
                        id = id, name = displayName, type = type, path = dest.absolutePath,
                        addedAt = System.currentTimeMillis(), slideCount = slideCount, size = bytes, hash = hash
                    )
                    saveIndex(_files.value + file)
                    file
                } catch (e: Exception) {
                    dir.deleteRecursively()
                    throw e
                }
            }
        } catch (e: ContentRejectedException) {
            // Se avisa al usuario con el motivo (tamaño o espacio).
            Log.w(TAG, "«$displayName» rechazado: ${e.message}")
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo importar «$displayName»", e)
            null
        } finally {
            temp.delete()
        }
    }

    fun delete(file: ImportedFile): Boolean = synchronized(indexLock) {
        if (!indexReadable.value) return false
        val stored = byId(file.id) ?: return true
        try {
            saveIndex(_files.value.filterNot { it.id == stored.id })
            PdfPageCache.evict(stored.path)
            File(stored.path).parentFile?.deleteRecursively() != false
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo eliminar «${stored.name}» del índice", e)
            false
        }
    }

    /** Guarda el hash y el tamaño calculados de un archivo ya importado. */
    fun updateHash(id: String, hash: String, size: Long) = synchronized(indexLock) {
        if (!indexReadable.value) return@synchronized
        val file = byId(id) ?: return@synchronized
        if (file.hash.isBlank()) {
            try {
                saveIndex(_files.value.map { if (it.id == id) it.copy(hash = hash, size = size) else it })
            } catch (e: Exception) {
                Log.e(TAG, "No se pudo guardar el hash de «${file.name}»", e)
            }
        }
    }

    /** Calcula el hash de los archivos heredados que aún no lo tienen. */
    private fun hashMissingFiles() {
        _files.value.filter { it.hash.isBlank() }.forEach { file ->
            val source = File(file.path)
            hashFile(source)?.let { hash -> updateHash(file.id, hash, source.length()) }
        }
    }

    private fun hashFile(file: File): String? {
        val hash = sha256(file)
        if (hash == null) Log.e(TAG, "No se pudo calcular el hash de ${file.path}")
        return hash
    }

    private fun canDecodeImage(file: File): Boolean {
        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val largestSide = maxOf(info.size.width, info.size.height)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(Integer.highestOneBit((largestSide / 512).coerceAtLeast(1)))
                decoder.setOnPartialImageListener { false }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val largestSide = maxOf(bounds.outWidth, bounds.outHeight)
            if (largestSide <= 0) return false
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
                inSampleSize = Integer.highestOneBit((largestSide / 512).coerceAtLeast(1))
            }) ?: return false
        }
        bitmap.recycle()
        return true
    }

    private fun countPptxSlides(file: File): Int = ZipFile(file).use { zip ->
        val slideIds = mutableListOf<String>()
        var inSlideList = false
        zip.readXml("ppt/presentation.xml") { xml ->
            when (xml.eventType) {
                XmlPullParser.START_TAG -> when {
                    xml.depth == 2 -> inSlideList = xml.name == "sldIdLst"
                    xml.depth == 3 && inSlideList && xml.name == "sldId" -> {
                        val id = xml.getAttributeValue("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
                            ?: xml.getAttributeValue("http://purl.oclc.org/ooxml/officeDocument/relationships", "id")
                        slideIds += requireNotNull(id)
                    }
                }
                XmlPullParser.END_TAG -> if (xml.depth == 2) inSlideList = false
            }
        }
        if (slideIds.isEmpty()) return@use 0

        val slideParts = mutableMapOf<String, String>()
        val base = URI("/ppt/presentation.xml")
        zip.readXml("ppt/_rels/presentation.xml.rels") { xml ->
            if (xml.eventType == XmlPullParser.START_TAG && xml.depth == 2 && xml.name == "Relationship" &&
                xml.getAttributeValue(null, "Type")?.endsWith("/slide") == true &&
                xml.getAttributeValue(null, "TargetMode") != "External"
            ) {
                val id = requireNotNull(xml.getAttributeValue(null, "Id"))
                val target = base.resolve(requireNotNull(xml.getAttributeValue(null, "Target"))).normalize()
                if (target.scheme == null && target.authority == null) slideParts[id] = target.path.removePrefix("/")
            }
        }
        if (slideIds.all { id -> slideParts[id]?.let { zip.getEntry(it)?.isDirectory == false } == true }) slideIds.size
        else 0
    }

    private fun ZipFile.readXml(path: String, onEvent: (XmlPullParser) -> Unit) {
        val entry = requireNotNull(getEntry(path))
        getInputStream(entry).use { input ->
            val xml = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                setInput(input, null)
            }
            while (xml.next() != XmlPullParser.END_DOCUMENT) onEvent(xml)
        }
    }
}
