package com.frc.multimedia.core.model

enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED, ERROR;

    /** Etiqueta en español para mostrar en la interfaz (nunca el nombre del enum). */
    fun label(): String = when (this) {
        DISCONNECTED -> "Desconectado"
        CONNECTING -> "Conectando…"
        CONNECTED -> "Conectado"
        ERROR -> "Error"
    }
}
