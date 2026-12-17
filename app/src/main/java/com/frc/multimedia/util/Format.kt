package com.frc.multimedia.util

import java.util.Locale

/** La interfaz está en español: los decimales llevan coma en cualquier teléfono. */
val UiLocale: Locale = Locale.forLanguageTag("es")

/** Tamaño legible de un archivo. */
fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(UiLocale, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
