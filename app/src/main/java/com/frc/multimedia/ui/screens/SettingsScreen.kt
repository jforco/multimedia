package com.frc.multimedia.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frc.multimedia.core.model.IdleMode
import com.frc.multimedia.core.model.ProjectorFormat
import com.frc.multimedia.core.model.Role
import com.frc.multimedia.core.model.TextSize
import com.frc.multimedia.core.theme.VerdeOk
import com.frc.multimedia.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val projector by vm.projectorInfo.collectAsStateWithLifecycle()
    val selfTestRunning by vm.selfTestRunning.collectAsStateWithLifecycle()
    val selfTestResult by vm.selfTestResult.collectAsStateWithLifecycle()
    val simulatedRemote by vm.simulatedRemote.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val projecting by vm.projection.content.collectAsStateWithLifecycle()
    var catalogMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var pendingRole by remember { mutableStateOf<Role?>(null) }

    // Cambiar de rol en pleno servicio arruinaría la proyección: se confirma
    // solo cuando hay algo proyectado (si no, el cambio es directo).
    fun requestRole(role: Role) {
        if (role == settings.role) return
        if (projecting != null) pendingRole = role else vm.setRole(role)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) scope.launch {
            val saved = withContext(Dispatchers.IO) { vm.songRepository.exportTo(uri) }
            catalogMessage = if (saved) "Catálogo exportado." else "No se pudo exportar el catálogo."
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) scope.launch {
            // El catálogo importado manda sobre las canciones con el mismo
            // identificador: así una edición viaja tal cual a otro teléfono.
            val result = withContext(Dispatchers.IO) { vm.songRepository.importFrom(uri, overwrite = true) }
            catalogMessage = if (result.error != null) {
                "No se pudo importar: ${result.error}"
            } else {
                "Catálogo importado: ${result.updated} actualizadas, ${result.added} nuevas"
            }
        }
    }

    val logoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) vm.setIdleLogo(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajustes") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text("Rol de este teléfono", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoleCard(
                    title = "Presentador",
                    subtitle = "Conectado al proyector",
                    selected = settings.role == Role.PRESENTER,
                    modifier = Modifier.weight(1f)
                ) { requestRole(Role.PRESENTER) }
                RoleCard(
                    title = "Remoto",
                    subtitle = "Control por Bluetooth",
                    selected = settings.role == Role.REMOTE,
                    modifier = Modifier.weight(1f)
                ) { requestRole(Role.REMOTE) }
            }

            SettingSection("Control") {
                SettingSwitch(
                    title = "Usar volumen para cambiar de diapositiva",
                    subtitle = "Sube el volumen para avanzar y bájalo para retroceder",
                    checked = settings.volumeKeysNavigate
                ) { vm.setVolumeKeysNavigate(it) }
                SettingSwitch(
                    title = "Reconexión automática",
                    subtitle = "Si se corta el enlace Bluetooth, se vuelve a conectar solo",
                    checked = settings.autoReconnect
                ) { vm.setAutoReconnect(it) }
            }

            SettingSection("Ayuda") {
                OutlinedButton(
                    onClick = { vm.showOnboardingAgain() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Ver la guía de inicio")
                }
            }

            if (settings.role == Role.PRESENTER) {
                val trusted by vm.trustedRemote.collectAsStateWithLifecycle()
                SettingSection(
                    "Remoto vinculado",
                    "El primer teléfono que se conecta queda vinculado y solo ese puede controlar este presentador."
                ) {
                    Text(
                        trusted?.let { "Vinculado a «${it.name}»" } ?: "Todavía no hay remoto vinculado",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (trusted != null) {
                        OutlinedButton(
                            onClick = { vm.forgetTrustedRemote() },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        ) {
                            Text("Olvidar remoto")
                        }
                    }
                }
                SettingSection("Proyector") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Tv,
                            contentDescription = null,
                            tint = if (projector.connected) VerdeOk else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Column(modifier = Modifier.padding(start = 16.dp)) {
                            Text(
                                if (projector.connected) {
                                    "Proyector detectado · ${projector.aspectLabel}"
                                } else {
                                    "No se detecta proyector"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                if (projector.connected) {
                                    "${projector.resolutionLabel} · ${projector.name}"
                                } else {
                                    "Conecta el cable USB-C → HDMI y enciende el proyector."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (projector.connected && projector.blocked) {
                                Text(
                                    "El sistema tiene ocupada esa salida (espejo de pantalla): " +
                                        "cierra el espejo de pantalla del teléfono para que Adoro pueda pintar.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
                if (!projector.connected) {
                    Text(
                        "Si el cable ya está puesto y sigue sin detectarse: el adaptador tiene que " +
                            "ser del tipo DisplayPort Alt Mode (los que solo funcionan con portátiles " +
                            "no sirven en el teléfono) y este teléfono debe admitir salida de vídeo " +
                            "por USB‑C. Puedes comprobarlo en «Diagnóstico → Comprobar salida de vídeo».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                Text(
                    "La app detecta automáticamente si el proyector es 4:3 (antiguo) o 16:9 (moderno). " +
                        "Las canciones se proyectan siempre en 4:3; el contenido importado (PPTX, PDF e imágenes) " +
                        "se ajusta a la pantalla conservando sus proporciones.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                }

                SettingSection(
                    "Pantalla en reposo",
                    "Qué se ve en el proyector cuando no hay ninguna canción ni archivo proyectado."
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IdleMode.entries.forEach { mode ->
                        OptionChip(
                            label = mode.label(),
                            selected = settings.idleMode == mode,
                            modifier = Modifier.weight(1f)
                        ) { vm.setIdleMode(mode) }
                    }
                }
                Text(
                    settings.idleMode.description(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                if (settings.idleMode == IdleMode.LOGO) {
                    ListItem(
                        headlineContent = { Text("Elegir imagen del logo") },
                        supportingContent = {
                            Text(
                                if (settings.idleLogoPath != null) {
                                    "Hay una imagen propia: se muestra en el proyector"
                                } else {
                                    "Sin imagen: se ve el rótulo de Adoro"
                                }
                            )
                        },
                        leadingContent = { Icon(Icons.Default.Image, contentDescription = null) },
                        modifier = Modifier.clickable { logoLauncher.launch(arrayOf("image/*")) }
                    )
                    if (settings.idleLogoPath != null) {
                        ListItem(
                            headlineContent = { Text("Quitar la imagen") },
                            supportingContent = { Text("Vuelve a mostrarse el rótulo de Adoro") },
                            leadingContent = { Icon(Icons.Default.Delete, contentDescription = null) },
                            modifier = Modifier.clickable { vm.clearIdleLogo() }
                        )
                    }
                }
                }

                SettingSection("Tamaño de letra de las canciones") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextSize.entries.forEach { size ->
                            OptionChip(
                                label = when (size) {
                                    TextSize.NORMAL -> "Normal"
                                    TextSize.LARGE -> "Grande"
                                    TextSize.EXTRA_LARGE -> "Extra grande"
                                },
                                selected = settings.textSize == size,
                                modifier = Modifier.weight(1f)
                            ) { vm.setTextSize(size) }
                        }
                    }
                }
            }

            SettingSection(
                "Catálogo de canciones",
                "Tus canciones y ediciones se guardan en este teléfono y no se sobrescriben " +
                    "al instalar una nueva versión de la app."
            ) {
                ListItem(
                    headlineContent = { Text("Exportar catálogo") },
                    supportingContent = { Text("Archivo JSON para importar en otro teléfono") },
                    leadingContent = { Icon(Icons.Default.FileUpload, contentDescription = null) },
                    modifier = Modifier.clickable { exportLauncher.launch("adoro_catalogo.json") }
                )
                ListItem(
                    headlineContent = { Text("Importar catálogo") },
                    supportingContent = {
                        Text(
                            "Actualiza las canciones con el mismo identificador y añade las nuevas; " +
                                "no borra las que no estén en el archivo"
                        )
                    },
                    leadingContent = { Icon(Icons.Default.FileDownload, contentDescription = null) },
                    modifier = Modifier.clickable {
                        importLauncher.launch(arrayOf("application/json", "text/plain"))
                    }
                )
                catalogMessage?.let { message ->
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            DiagnosticsSection(
                selfTestRunning = selfTestRunning,
                selfTestResult = selfTestResult,
                simulatedRemote = simulatedRemote,
                onRunSelfTest = { vm.runSelfTest() },
                onToggleSimulation = { vm.setSimulatedRemote(!simulatedRemote) }
            )

            Spacer(Modifier.height(24.dp))
            Text(
                "Adoro · Proyector de iglesia\nFunciona sin internet. Bluetooth solo para el control remoto.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    pendingRole?.let { role ->
        com.frc.multimedia.ui.components.ConfirmDialog(
            title = "Cambiar de rol",
            message = "Hay contenido proyectado en este momento. " +
                "Al cambiar de rol se cerrará la proyección. ¿Continuar?",
            confirmLabel = "Cambiar",
            onConfirm = {
                pendingRole = null
                vm.closeProjection()
                vm.setRole(role)
            },
            onDismiss = { pendingRole = null }
        )
    }
}
