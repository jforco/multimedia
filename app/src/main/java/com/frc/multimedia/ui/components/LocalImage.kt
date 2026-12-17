package com.frc.multimedia.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.frc.multimedia.util.LocalImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Imagen de un archivo local, decodificada fuera del hilo principal y reducida a
 * [maxSide] píxeles. No usa la red (ver [LocalImages]).
 *
 * [onError] / [onSuccess] avisan del resultado de cada carga.
 */
@Composable
fun LocalImage(
    file: File,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    maxSide: Int = DEFAULT_MAX_SIDE,
    onError: () -> Unit = {},
    onSuccess: () -> Unit = {}
) {
    val onErrorNow by rememberUpdatedState(onError)
    val onSuccessNow by rememberUpdatedState(onSuccess)
    // `lastModified` va en la clave: el logo se guarda siempre como «logo.<ext>»
    // y al cambiarlo la ruta es la misma.
    val stamp = file.lastModified()
    var image by remember(file.path, stamp, maxSide) {
        mutableStateOf(LocalImages.cached(file, maxSide)?.asImageBitmap())
    }
    LaunchedEffect(file.path, stamp, maxSide) {
        if (image != null) {
            onSuccessNow()
            return@LaunchedEffect
        }
        val bitmap = withContext(Dispatchers.IO) { LocalImages.load(file, maxSide) }
        if (bitmap != null) {
            image = bitmap.asImageBitmap()
            onSuccessNow()
        } else {
            onErrorNow()
        }
    }
    image?.let {
        Image(
            bitmap = it,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale
        )
    }
}

/** Suficiente para un proyector 1080p sin gastar memoria de más con fotos de 12 Mpx. */
const val DEFAULT_MAX_SIDE = 2048

/** Las miniaturas del presentador miden 480 px de ancho. */
const val THUMBNAIL_MAX_SIDE = 720

/** Las de las listas se dibujan a 56 dp. */
const val LIST_THUMBNAIL_MAX_SIDE = 256
