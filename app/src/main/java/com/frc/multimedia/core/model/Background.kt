package com.frc.multimedia.core.model

import androidx.compose.ui.graphics.Color

data class Background(
    val id: String,
    val name: String,
    val colors: List<Color>,
    val textColor: Color = Color.White
)

/** Fondos predefinidos de la app. */
object Backgrounds {
    val all = listOf(
        Background("celeste", "Celeste", listOf(Color(0xFF29ABE2), Color(0xFF1677B8))),
        Background("azul", "Azul profundo", listOf(Color(0xFF0B2A3A), Color(0xFF1677B8))),
        Background("negro", "Negro", listOf(Color(0xFF000000), Color(0xFF000000))),
        Background("morado", "Morado", listOf(Color(0xFF6A3D9A), Color(0xFF3D1E5A))),
        Background("verde", "Verde", listOf(Color(0xFF1B7A4A), Color(0xFF0B3D24))),
        Background("gris", "Gris", listOf(Color(0xFF3A4A5A), Color(0xFF1A2530))),
        Background("rojo", "Rojo", listOf(Color(0xFFB03030), Color(0xFF5A1010))),
        Background("blanco", "Blanco", listOf(Color(0xFFFFFFFF), Color(0xFFE8F4FB)), Color(0xFF0B2A3A))
    )

    fun byId(id: String): Background = all.firstOrNull { it.id == id } ?: all.first()
}
