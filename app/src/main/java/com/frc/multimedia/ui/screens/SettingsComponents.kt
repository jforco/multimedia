package com.frc.multimedia.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.frc.multimedia.connection.LoopbackSelfTest
import com.frc.multimedia.core.theme.VerdeOk
import com.frc.multimedia.util.ScreenInfo
import com.frc.multimedia.util.listScreens

/**
 * Sección de los ajustes: separación, título y explicación opcional.
 * Sustituye el `Spacer(24.dp) + Text(titleMedium)` que se repetía.
 */
@Composable
internal fun SettingSection(
    title: String,
    description: String? = null,
    content: @Composable () -> Unit
) {
    Spacer(Modifier.height(24.dp))
    Text(title, style = MaterialTheme.typography.titleMedium)
    if (description != null) {
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
        )
    } else {
        Spacer(Modifier.height(8.dp))
    }
    content()
}

/**
 * Diagnóstico: prueba de bucle local, simulación del remoto y comprobación de
 * la salida de vídeo. Antes ocupaba la mitad de `SettingsScreen`.
 */
@Composable
internal fun DiagnosticsSection(
    selfTestRunning: Boolean,
    selfTestResult: List<LoopbackSelfTest.Step>?,
    simulatedRemote: Boolean,
    onRunSelfTest: () -> Unit,
    onToggleSimulation: () -> Unit
) {
    val context = LocalContext.current
    var screens by remember { mutableStateOf<List<ScreenInfo>?>(null) }
    SettingSection(
        title = "Diagnóstico",
        description = "Comprueba en este teléfono el protocolo del presentador y el remoto " +
            "(estado, comandos, miniaturas y envío de archivos) sin necesidad de un segundo equipo."
    ) {
        ListItem(
            headlineContent = { Text("Probar conexión local") },
            supportingContent = {
                Text(
                    if (selfTestRunning) "Ejecutando la prueba…"
                    else "Ejecuta una prueba automática del protocolo"
                )
            },
            leadingContent = {
                Icon(Icons.Default.BluetoothSearching, contentDescription = null)
            },
            modifier = Modifier.clickable(enabled = !selfTestRunning) { onRunSelfTest() }
        )
        ListItem(
            headlineContent = {
                Text(if (simulatedRemote) "Salir de la simulación" else "Simular control remoto")
            },
            supportingContent = {
                Text(
                    "Muestra en este teléfono la vista que verá el remoto (con las miniaturas " +
                        "recibidas) y aplica los comandos en local"
                )
            },
            leadingContent = {
                Icon(Icons.Default.PhoneAndroid, contentDescription = null)
            },
            trailingContent = {
                if (simulatedRemote) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = VerdeOk)
                }
            },
            modifier = Modifier.clickable { onToggleSimulation() }
        )

        ListItem(
            headlineContent = { Text("Comprobar salida de vídeo") },
            supportingContent = {
                Text(
                    if (screens == null) {
                        "Mira si el teléfono está enviando imagen por el USB‑C"
                    } else {
                        "Resultado de la última comprobación"
                    }
                )
            },
            leadingContent = {
                Icon(Icons.Default.Tv, contentDescription = null)
            },
            modifier = Modifier.clickable { screens = listScreens(context) }
        )

        val screenList = screens
        if (screenList != null) {
            Spacer(Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val external = screenList.filter { it.external }
                    Text(
                        if (external.isEmpty()) {
                            "El teléfono NO ve ninguna pantalla externa"
                        } else {
                            "El teléfono SÍ está enviando imagen por USB‑C"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (external.isEmpty()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            VerdeOk
                        }
                    )
                    Text(
                        if (external.isEmpty()) {
                            "O este teléfono no admite salida de vídeo por USB‑C, o el adaptador " +
                                "no es compatible con el teléfono. Prueba con otro adaptador " +
                                "DisplayPort Alt Mode o con otro teléfono."
                        } else {
                            "El proyector debe tener seleccionada la entrada HDMI. " +
                                "En Ajustes se ve la resolución detectada."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    screenList.forEach { screen ->
                        Text(
                            "· ${screen.name} · ${screen.resolution}" +
                                if (screen.external) " (externa)" else " (esta pantalla)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }

        if (selfTestResult != null) {
            Spacer(Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    selfTestResult.forEach { step ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (step.ok) Icons.Default.CheckCircle else Icons.Default.Error,
                                contentDescription = null,
                                tint = if (step.ok) VerdeOk else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.padding(start = 12.dp)) {
                                Text(step.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    step.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Interruptor con título y explicación, reutilizado en los ajustes. */
@Composable
internal fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Tarjeta de rol (presentador/remoto) seleccionable. */
@Composable
internal fun RoleCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (selected) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(18.dp)
                    )
                }
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Opción ancha (chip) para elegir entre pocos valores. */
@Composable
internal fun OptionChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}