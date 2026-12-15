package com.frc.multimedia.content.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Caché de páginas PDF renderizadas como bitmap.
 *
 * Cada página se dibuja con su lado largo a [LONG_SIDE] px (suficiente para un
 * proyector Full HD) y la caché admite varias páginas a la vez, de modo que la
 * precarga de la siguiente ([prefetchAround]) evita el parpadeo al avanzar.
 */
object PdfPageCache {
    private const val TAG = "AdoroPdf"
    private const val LONG_SIDE = 1920
    private const val MAX_CACHE_BYTES = 64 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /** Un solo render a la vez: evita duplicar trabajo y picos de memoria. */
    private val renderLock = Any()

    private fun key(path: String, pageIndex: Int) = "$path#$pageIndex"

    fun render(path: String, pageIndex: Int): Bitmap? {
        val key = key(path, pageIndex)
        cache.get(key)?.let { return it }
        synchronized(renderLock) {
            // Otro hilo puede haberla dibujado mientras se esperaba el turno.
            cache.get(key)?.let { return it }
            return renderUncached(path, pageIndex, key)
        }
    }

    /** Deja listas en la caché las páginas vecinas (siguiente primero). */
    fun prefetchAround(path: String, pageIndex: Int) {
        render(path, pageIndex + 1)
        if (pageIndex > 0) render(path, pageIndex - 1)
    }

    /** Libera las páginas de un archivo (al borrarlo de la biblioteca). */
    fun evict(path: String) {
        val prefix = "$path#"
        cache.snapshot().keys.filter { it.startsWith(prefix) }.forEach { cache.remove(it) }
    }

    private fun renderUncached(path: String, pageIndex: Int, key: String): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    if (pageIndex !in 0 until renderer.pageCount) return null
                    renderer.openPage(pageIndex).use { page ->
                        val scale = LONG_SIDE.toFloat() / maxOf(page.width, page.height).coerceAtLeast(1)
                        val width = (page.width * scale).toInt().coerceAtLeast(1)
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        cache.put(key, bitmap)
                        bitmap
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo renderizar la página $pageIndex de $path", e)
            null
        }
    }

    fun pageCount(path: String): Int {
        val file = File(path)
        if (!file.exists()) return 0
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { it.pageCount }
            }
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo leer el número de páginas de $path", e)
            0
        }
    }
}

@Composable
fun PdfPageView(
    path: String,
    pageIndex: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit
) = key(path, pageIndex) {
    var loading by remember { mutableStateOf(true) }
    val bitmap by produceState<Bitmap?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { PdfPageCache.render(path, pageIndex) }
        loading = false
    }
    // Con la página ya en pantalla, se dibujan en segundo plano las vecinas.
    LaunchedEffect(bitmap != null) {
        if (bitmap != null) withContext(Dispatchers.IO) { PdfPageCache.prefetchAround(path, pageIndex) }
    }
    Box(modifier = modifier.background(ComposeColor.Black), contentAlignment = Alignment.Center) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Página PDF ${pageIndex + 1}",
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        } else if (loading) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        } else {
            Text("No se pudo mostrar esta página del PDF.", color = ComposeColor.White, textAlign = TextAlign.Center)
        }
    }
}
