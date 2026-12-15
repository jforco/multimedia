package com.frc.multimedia.data.thumbnail

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.frc.multimedia.content.pdf.PdfPageCache
import com.frc.multimedia.core.model.ContentType
import com.frc.multimedia.core.model.ImportedFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Caché de miniaturas de diapositivas para el control remoto.
 *
 * El presentador genera una miniatura JPEG de la diapositiva actual y la envía
 * por Bluetooth. El remoto no recibe los archivos completos (solo el remoto
 * puede enviarlos al presentador), así que esta es la única forma de que vea
 * una vista previa real de PDF, PPTX e imágenes.
 */
class ThumbnailStore(private val context: Context) {

    private val dir: File
        get() = File(context.cacheDir, "thumbnails").apply { mkdirs() }

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun file(contentId: String, index: Int): File =
        File(dir, "${sanitize(contentId)}_$index.jpg")

    fun load(contentId: String, index: Int): ByteArray? {
        val file = file(contentId, index)
        return if (file.exists()) runCatching { file.readBytes() }.getOrNull() else null
    }

    fun save(contentId: String, index: Int, bytes: ByteArray): File? {
        return try {
            val target = file(contentId, index)
            val temp = File(target.parentFile, "${target.name}.tmp")
            temp.writeBytes(bytes)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.delete()
                return null
            }
            _version.value++
            target
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo guardar la miniatura $contentId#$index", e)
            null
        }
    }

    private fun sanitize(id: String): String =
        id.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)

    companion object {
        const val MAX_WIDTH = 480
        private const val JPEG_QUALITY = 72

        /**
         * Genera la miniatura nativa de PDF e imágenes. Para PPTX devuelve null:
         * ese formato se captura desde el WebView que ya lo está renderizando
         * (ver [com.frc.multimedia.content.pptx.PptxSlideView]).
         */
        suspend fun generate(context: Context, file: ImportedFile, index: Int): ByteArray? {
            return try {
                when (file.contentType) {
                    ContentType.PDF -> pdfThumbnail(file.path, index)
                    ContentType.IMAGE -> imageThumbnail(context, file.path)
                    else -> null
                }
            } catch (e: Exception) {
                Log.e(TAG, "No se pudo generar la miniatura de «${file.name}»#$index", e)
                null
            }
        }
        private fun pdfThumbnail(path: String, index: Int): ByteArray? {
            // Reutiliza el renderizado de 1600 px y lo reduce para el envío.
            val page = PdfPageCache.render(path, index) ?: return null
            return compress(page)
        }

        private suspend fun imageThumbnail(context: Context, path: String): ByteArray? {
            val request = ImageRequest.Builder(context)
                .data(File(path))
                .size(MAX_WIDTH)
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request)
            val drawable = result.drawable ?: return null
            val bitmap = drawable.toBitmap()
            return compress(bitmap)
        }

        private fun compress(bitmap: Bitmap): ByteArray {
            val width = bitmap.width.coerceAtLeast(1)
            val height = bitmap.height.coerceAtLeast(1)
            val targetWidth = minOf(MAX_WIDTH, width)
            val targetHeight = (height.toLong() * targetWidth / width).toInt().coerceAtLeast(1)
            val scaled = if (targetWidth != width || targetHeight != height) {
                Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
            } else {
                bitmap
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            if (scaled !== bitmap) scaled.recycle()
            return out.toByteArray()
        }

        /** Convierte una captura del WebView (ya recortada a la diapositiva) en JPEG. */
        fun compressBitmap(bitmap: Bitmap): ByteArray? {
            return try {
                compress(bitmap)
            } catch (e: Exception) {
                Log.e(TAG, "No se pudo comprimir la miniatura capturada", e)
                null
            }
        }

        /**
         * Captura la vista del WebView y recorta el área de la diapositiva.
         * Debe ejecutarse en el hilo principal.
         */
        fun captureWebView(view: android.webkit.WebView, slideRect: android.graphics.Rect): Bitmap? {
            val width = view.width
            val height = view.height
            if (width <= 0 || height <= 0) return null
            return try {
                val full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(full)
                full.eraseColor(Color.BLACK)
                view.draw(canvas)
                val left = slideRect.left.coerceIn(0, width - 1)
                val top = slideRect.top.coerceIn(0, height - 1)
                val right = slideRect.right.coerceIn(left + 1, width)
                val bottom = slideRect.bottom.coerceIn(top + 1, height)
                val cropped = Bitmap.createBitmap(full, left, top, right - left, bottom - top)
                if (cropped !== full) full.recycle()
                cropped
            } catch (e: Exception) {
                Log.e(TAG, "No se pudo capturar el visor PPTX", e)
                null
            }
        }

        private const val TAG = "AdoroThumb"
    }
}
