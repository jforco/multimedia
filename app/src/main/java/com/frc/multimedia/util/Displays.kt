package com.frc.multimedia.util

import android.content.Context
import android.hardware.display.DisplayManager
import android.util.DisplayMetrics
import android.view.Display

/** Una pantalla que Android expone: la del teléfono o una externa (USB-C → HDMI). */
data class ScreenInfo(
    val id: Int,
    val name: String,
    val width: Int,
    val height: Int,
    val external: Boolean,
    val presentation: Boolean
) {
    val resolution: String get() = "$width × $height"
}

/**
 * Lista las pantallas que el sistema expone en este momento.
 *
 * Si aparece alguna [external], el teléfono está enviando imagen por USB‑C
 * (modo DisplayPort Alt Mode). Si no, o bien el adaptador no es compatible,
 * o el teléfono no admite salida de vídeo por USB‑C.
 */
fun listScreens(context: Context): List<ScreenInfo> {
    val manager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    val presentationIds = manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
        .map { it.displayId }
        .toSet()
    return manager.getDisplays().map { display ->
        val metrics = DisplayMetrics()
        display.getRealMetrics(metrics)
        val width = maxOf(metrics.widthPixels, metrics.heightPixels)
        val height = minOf(metrics.widthPixels, metrics.heightPixels)
        ScreenInfo(
            id = display.displayId,
            name = display.name?.toString()?.takeIf { it.isNotBlank() } ?: "Pantalla ${display.displayId}",
            width = width,
            height = height,
            external = display.displayId != Display.DEFAULT_DISPLAY,
            presentation = display.displayId in presentationIds
        )
    }.sortedBy { it.id }
}
