package com.frc.multimedia.ui

import com.frc.multimedia.core.model.ConnectionState

/** Dónde se muestra el estado: la portada o la pantalla de control. */
enum class StatusSurface { HOME, CONTROL }

/**
 * Texto único del estado de conexión. Mantiene las mismas frases que tenía
 * cada pantalla para no cambiar la interfaz ni las pruebas de UI.
 */
fun connectionStatusText(
    surface: StatusSurface,
    isRemote: Boolean,
    isSimulation: Boolean,
    connectionState: ConnectionState,
    remoteDevice: String?,
    projectorConnected: Boolean
): String = when (surface) {
    StatusSurface.HOME -> when (connectionState) {
        ConnectionState.CONNECTED -> "Remoto conectado: ${remoteDevice ?: "teléfono"}"
        ConnectionState.CONNECTING -> "Sin remoto conectado"
        else -> "Control local disponible"
    }

    StatusSurface.CONTROL -> when {
        isSimulation -> "Simulación local"
        !isRemote && !projectorConnected -> "Proyector desconectado"
        isRemote && connectionState == ConnectionState.CONNECTED -> "Conectado al presentador"
        isRemote && connectionState == ConnectionState.CONNECTING -> "Conectando…"
        isRemote -> "Sin conexión"
        connectionState == ConnectionState.CONNECTED -> "Remoto: ${remoteDevice ?: "conectado"}"
        connectionState == ConnectionState.CONNECTING -> "Sin remoto conectado"
        else -> "Control local disponible"
    }
}
