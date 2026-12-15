package com.frc.multimedia.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.frc.multimedia.core.model.ProjectorInfo

/**
 * Fila de aviso de estado: icono, título, detalle y una o dos acciones.
 * Se coloca en la portada, encima del contenido, para que un problema que
 * impide proyectar no pase desapercibido.
 */
@Composable
internal fun StatusBanner(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        actions()
    }
}

/** Aviso de que el Bluetooth está apagado: sin él no hay control remoto. */
@Composable
fun BluetoothOffBanner(onEnable: () -> Unit) {
    StatusBanner(
        icon = Icons.Default.BluetoothDisabled,
        title = "Bluetooth apagado",
        subtitle = "El control remoto no podrá conectarse."
    ) {
        Button(onClick = onEnable) { Text("Activar") }
    }
}

/**
 * Aviso del estado del proyector en la portada.
 *
 * @param info estado de la pantalla externa detectada.
 * @param hasContent hay contenido proyectando ahora mismo.
 * @param onDiagnose lleva a la pantalla de Diagnóstico (Ajustes → Diagnóstico).
 */
@Composable
fun ProjectorBanner(
    info: ProjectorInfo,
    hasContent: Boolean,
    onDiagnose: () -> Unit
) {
    if (info.connected && !info.blocked) return
    StatusBanner(
        icon = if (info.blocked) Icons.Default.Warning else Icons.Default.LinkOff,
        title = when {
            info.blocked -> "Salida de vídeo ocupada"
            hasContent -> "Proyector desconectado"
            else -> "Sin proyector conectado"
        },
        subtitle = when {
            info.blocked ->
                "Android está usando la pantalla externa: la proyección no puede mostrarse."
            hasContent ->
                "La proyección continúa en la pantalla del teléfono."
            else ->
                "Conecta el proyector por USB-C o HDMI para proyectar."
        }
    ) {
        Button(onClick = onDiagnose) { Text("Diagnóstico") }
    }
}

/**
 * Aviso de permiso de Bluetooth denegado, con salida a los ajustes de la
 * aplicación (donde el sistema deja concederlo de forma permanente).
 */
@Composable
fun BluetoothPermissionBanner(
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit
) {
    StatusBanner(
        icon = Icons.Default.Bluetooth,
        title = "Permiso de Bluetooth denegado",
        subtitle = "Sin él, el control remoto no podrá conectarse."
    ) {
        Button(onClick = onRequest) { Text("Permitir") }
        TextButton(onClick = onOpenSettings) { Text("Ir a ajustes") }
    }
}
