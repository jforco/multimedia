package com.frc.multimedia.core.model

/**
 * Qué se ve en el proyector cuando no hay nada proyectado (reposo).
 *
 * - [LOGO]: el logo de la iglesia (imagen elegida o el rótulo de Adoro).
 * - [BLACK]: pantalla negra, sin cerrar la señal del proyector.
 * - [OFF]: se cierra la ventana de proyección.
 */
enum class IdleMode {
    LOGO,
    BLACK,
    OFF;

    fun label(): String = when (this) {
        LOGO -> "Logo"
        BLACK -> "Negra"
        OFF -> "Cerrar"
    }

    fun description(): String = when (this) {
        LOGO -> "Se ve el logo de la iglesia"
        BLACK -> "Pantalla negra"
        OFF -> "Adoro cierra la ventana de proyección"
    }
}
