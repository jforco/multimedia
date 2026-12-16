package com.frc.multimedia.ui

import com.frc.multimedia.connection.ConnectionManager
import com.frc.multimedia.connection.IncomingUi
import com.frc.multimedia.core.model.ConnectionState

/**
 * Estado de la conexión que ve la interfaz, reunido en un solo flujo.
 *
 * Antes cada pantalla recogía cinco o seis flujos del `ConnectionManager`
 * (estado, dispositivo, progreso, entrantes y reintento). Los avisos de error
 * siguen siendo un `SharedFlow` aparte porque son eventos, no estado.
 */
data class ConnectionUi(
    val state: ConnectionState = ConnectionState.DISCONNECTED,
    val remoteDevice: String? = null,
    val transferProgress: Map<String, Float> = emptyMap(),
    val incoming: List<IncomingUi> = emptyList(),
    val reconnectMessage: String? = null
)