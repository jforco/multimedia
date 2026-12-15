package com.frc.multimedia.ui.screens

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frc.multimedia.connection.BluetoothPermissions
import com.frc.multimedia.core.model.ConnectionState
import com.frc.multimedia.ui.AppViewModel
import com.frc.multimedia.ui.components.rememberBluetoothAccess
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionScreen(vm: AppViewModel, onOpenSettings: () -> Unit = {}) {
    val context = LocalContext.current
    val connection by vm.connection.collectAsStateWithLifecycle()
    val connectionState = connection.state
    val reconnectMessage = connection.reconnectMessage
    val settings by vm.settings.collectAsStateWithLifecycle()
    var pairedDevices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var foundDevices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var bluetoothMessage by remember { mutableStateOf<String?>(null) }
    val bluetooth = rememberBluetoothAccess()
    val bluetoothOn by com.frc.multimedia.connection.rememberBluetoothOn()

    fun refreshDevices() {
        if (bluetooth.granted) pairedDevices = getPairedDevices()
    }

    fun onDeviceFound(device: BluetoothDevice) {
        if (foundDevices.none { it.address == device.address }) {
            foundDevices = foundDevices + device
        }
        refreshDevices()
    }

    fun beginScan() {
        foundDevices = emptyList()
        scanning = startScan()
        bluetoothMessage = if (scanning) null else "No se pudo iniciar la búsqueda. Abre los ajustes de Bluetooth."
    }

    val scanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) beginScan()
        else bluetoothMessage = "Concede el permiso para buscar o empareja desde los ajustes de Bluetooth."
    }

    val enableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshDevices()
    }

    LifecycleResumeEffect(context) {
        refreshDevices()
        onPauseOrDispose {}
    }

    LaunchedEffect(bluetooth.granted, bluetoothOn) {
        if (bluetooth.granted && bluetoothOn) {
            refreshDevices()
        } else if (!bluetooth.granted) {
            bluetooth.onRequest()
        }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == BluetoothDevice.ACTION_FOUND && scanning) {
                    val device: BluetoothDevice? =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                    device?.let { onDeviceFound(it) }
                } else if (intent.action == BluetoothAdapter.ACTION_DISCOVERY_FINISHED && scanning) {
                    scanning = false
                    refreshDevices()
                } else if (intent.action == BluetoothDevice.ACTION_BOND_STATE_CHANGED) {
                    refreshDevices()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose {
            context.unregisterReceiver(receiver)
            if (scanning) stopScan()
        }
    }

    LaunchedEffect(scanning) {
        if (scanning) {
            delay(25_000)
            stopScan()
            scanning = false
        }
    }

    fun requestScan() {
        hasSearched = true
        if (BluetoothPermissions.hasScan(context)) {
            beginScan()
        } else {
            scanLauncher.launch(BluetoothPermissions.scanPermission)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Conectar al presentador") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Ajustes")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp)
        ) {
            if (!bluetoothOn) {
                BluetoothOffCard(
                    onEnable = {
                        runCatching {
                            enableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                        }
                    }
                )
                Text(
                    reconnectMessage ?: "Enciende el Bluetooth para buscar al presentador.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                if (reconnectMessage != null) {
                    TextButton(onClick = { vm.cancelReconnect() }) { Text("Cancelar") }
                }
            } else {
                Text(
                    "Estado: ${connectionState.label()}",
                    style = MaterialTheme.typography.titleMedium
                )
                if (connectionState == ConnectionState.ERROR) {
                    Text("Comprueba que Adoro esté abierto en el presentador.", style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Teléfonos emparejados",
                        style = MaterialTheme.typography.titleSmall
                    )
                    TextButton(onClick = { requestScan() }, enabled = bluetooth.granted && !scanning) {
                        if (scanning) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .size(18.dp)
                                    .padding(end = 4.dp),
                                strokeWidth = 2.dp
                            )
                            Text(" Buscando…")
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(" Buscar dispositivos")
                        }
                    }
                }
                TextButton(onClick = { enableLauncher.launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) {
                    Text("Abrir ajustes de Bluetooth")
                }
                bluetoothMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (!bluetooth.granted) {
                    Button(onClick = { bluetooth.onRequest() }) {
                        Text("Conceder permiso Bluetooth")
                    }
                }
                if (connectionState == ConnectionState.CONNECTING) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    reconnectMessage ?: "Conectando al presentador…",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "Si no responde, acércate al presentador o cancela y vuelve a conectar.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { vm.cancelReconnect() }) {
                                Text("Cancelar")
                            }
                        }
                    }
                }
                val allDevices = remember(pairedDevices, foundDevices) {
                    (pairedDevices + foundDevices).distinctBy { it.address }
                }
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(allDevices, key = { it.address }) { device ->
                        val bonded = pairedDevices.any { it.address == device.address }
                        ListItem(
                            headlineContent = { Text(deviceName(device)) },
                            supportingContent = {
                                Text(
                                    if (bonded) device.address
                                    else "${device.address} · sin emparejar"
                                )
                            },
                            trailingContent = {
                                Button(
                                    onClick = {
                                        if (scanning) {
                                            stopScan()
                                            scanning = false
                                        }
                                        if (bonded) {
                                            vm.connectTo(device)
                                        } else {
                                            bluetoothMessage = if (pair(device)) null
                                            else "No se pudo emparejar. Abre los ajustes de Bluetooth."
                                        }
                                    },
                                    enabled = bluetooth.granted && connectionState != ConnectionState.CONNECTING
                                ) {
                                    Text(if (bonded) "Conectar" else "Emparejar")
                                }
                            }
                        )
                    }
                    if (allDevices.isEmpty()) {
                        item {
                            // Antes de buscar, se explica el camino en 3 pasos:
                            // es la primera pantalla que ve quien usa el remoto.
                            if (!hasSearched && !scanning) {
                                GuidedConnectionSteps()
                            } else {
                                Text(
                                    if (scanning) "Buscando dispositivos cercanos…"
                                    else "No se encontró ningún teléfono. Pulsa «Buscar dispositivos».",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Reconexión automática",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Si se corta el enlace, se vuelve a conectar solo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoReconnect,
                        onCheckedChange = { vm.setAutoReconnect(it) }
                    )
                }
            }
        }
    }
}

/** Estado vacío de la pantalla de conexión: el camino en 3 pasos. */
@Composable
private fun GuidedConnectionSteps() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.BluetoothSearching,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Conectar en 3 pasos",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            ConnectionStep(1, "En el presentador, abre los ajustes de Bluetooth y elige «Vincular dispositivo nuevo».")
            ConnectionStep(2, "Busca y empareja el presentador, aquí o en los ajustes de Bluetooth.")
            ConnectionStep(3, "Vuelve a Adoro en ambos teléfonos y pulsa «Conectar».")
        }
    }
}

@Composable
private fun ConnectionStep(number: Int, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "$number",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
private fun BluetoothOffCard(onEnable: () -> Unit) {    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.BluetoothDisabled,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Bluetooth apagado",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            Text(
                "El control remoto necesita el Bluetooth para hablar con el presentador.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            Button(onClick = onEnable) {
                Icon(Icons.Default.Bluetooth, contentDescription = null)
                Text("Activar Bluetooth", modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

private fun getPairedDevices(): List<BluetoothDevice> {
    val adapter = BluetoothAdapter.getDefaultAdapter() ?: return emptyList()
    return try { adapter.bondedDevices.orEmpty().toList() } catch (_: SecurityException) { emptyList() }
}

private fun startScan(): Boolean {
    val adapter = BluetoothAdapter.getDefaultAdapter() ?: return false
    return try { adapter.isDiscovering || adapter.startDiscovery() } catch (_: SecurityException) { false }
}

private fun stopScan() {
    try { BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery() } catch (_: SecurityException) { }
}

private fun pair(device: BluetoothDevice): Boolean =
    try { device.createBond() } catch (_: SecurityException) { false }

private fun deviceName(device: BluetoothDevice): String =
    try { device.name ?: "Dispositivo sin nombre" } catch (_: SecurityException) { "Dispositivo sin nombre" }

