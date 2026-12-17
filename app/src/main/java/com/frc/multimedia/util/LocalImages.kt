package com.frc.multimedia.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import android.util.LruCache
import androidx.annotation.RequiresApi
import java.io.File

/**
 * Decodifica imágenes **locales** (archivos del propio teléfono) reducidas a un
 * lado máximo, respetando la orientación EXIF.
 *
 * Sustituye a Coil: la app nunca carga imágenes de la red, así que no necesita
 * un cargador con pila HTTP (OkHttp), solo abrir archivos.
 */
object LocalImages {
    /** Caché en memoria de las imágenes ya decodificadas (1/16 de la memoria de la app). */
    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 16).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    /**
     * Fuerza la ruta de Android 8 (BitmapFactory + ExifInterface) en cualquier
     * versión. Solo lo usan las pruebas, porque no hay emulador de API 26-27.
     */
    @Volatile
    internal var forceLegacyDecoder = false

    private fun key(file: File, maxSide: Int) = "${file.path}|${file.lastModified()}|$maxSide"

    /** La imagen ya decodificada, si sigue en la caché (se puede llamar desde la UI). */
    fun cached(file: File, maxSide: Int): Bitmap? = cache.get(key(file, maxSide))

    /**
     * Decodifica [file] con su lado mayor reducido a [maxSide] como mucho (nunca
     * se amplía). Devuelve null si no se puede leer. Bloquea: hazlo fuera del hilo principal.
     */
    fun load(file: File, maxSide: Int): Bitmap? {
        val key = key(file, maxSide)
        cache.get(key)?.let { return it }
        val bitmap = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !forceLegacyDecoder) decodeWithDecoder(file, maxSide)
            else decodeWithFactory(file, maxSide)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
        if (bitmap != null) cache.put(key, bitmap)
        return bitmap
    }

    /** `ImageDecoder` ya aplica la orientación EXIF y escala al decodificar. */
    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeWithDecoder(file: File, maxSide: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val largest = maxOf(info.size.width, info.size.height)
            if (largest > maxSide) {
                val scale = maxSide.toFloat() / largest
                decoder.setTargetSize(
                    (info.size.width * scale).toInt().coerceAtLeast(1),
                    (info.size.height * scale).toInt().coerceAtLeast(1)
                )
            }
        }

    /** Camino de Android 8 (API 26-27): `BitmapFactory` y la rotación EXIF a mano. */
    private fun decodeWithFactory(file: File, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val largest = maxOf(bounds.outWidth, bounds.outHeight)
        if (largest <= 0) return null
        val bitmap = BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply {
                inSampleSize = Integer.highestOneBit((largest / maxSide).coerceAtLeast(1))
            }
        ) ?: return null
        val degrees = when (
            ExifInterface(file.path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
            )
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val rotated = Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true
        )
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }
}
