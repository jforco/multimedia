package com.frc.multimedia.core.model

/**
 * Información de la pantalla externa detectada (proyector por USB-C/HDMI).
 * Permite saber si el proyector es 4:3 (antiguo) o 16:9 (moderno) y usar
 * todo su ancho para el contenido importado.
 */
data class ProjectorInfo(
    val connected: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val densityDpi: Int = 0,
    val name: String = "",
    /** La pantalla existe pero el sistema la tiene ocupada (no se puede pintar en ella). */
    val blocked: Boolean = false
) {
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 0f

    val aspectLabel: String
        get() = when {
            !connected -> "Sin proyector"
            aspectRatio == 0f -> "Formato desconocido"
            kotlin.math.abs(aspectRatio - 4f / 3f) < 0.06f -> "4:3"
            kotlin.math.abs(aspectRatio - 16f / 9f) < 0.06f -> "16:9"
            kotlin.math.abs(aspectRatio - 16f / 10f) < 0.06f -> "16:10"
            else -> String.format(com.frc.multimedia.util.UiLocale, "%.2f:1", aspectRatio)
        }

    val resolutionLabel: String
        get() = if (connected) "$width × $height" else "—"
}
