package com.frc.multimedia.ui.components

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.frc.multimedia.connection.BluetoothPermissions

/** Permiso de Bluetooth y las acciones para conseguirlo. */
data class BluetoothAccess(
    val granted: Boolean,
    val onRequest: () -> Unit,
    val onOpenSettings: () -> Unit
)

/**
 * Permiso de Bluetooth con una sola implementación.
 *
 * Se refresca al volver a la app (el usuario puede concederlo o revocarlo
 * desde los ajustes del sistema) y ofrece pedirlo o abrir los ajustes de la
 * aplicación. Antes había tres copias de este flujo (Home, Nav y Connection).
 */
@Composable
fun rememberBluetoothAccess(): BluetoothAccess {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(BluetoothPermissions.hasConnect(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    LifecycleResumeEffect(context) {
        granted = BluetoothPermissions.hasConnect(context)
        onPauseOrDispose {}
    }

    return remember(context, granted, permissionLauncher) {
        BluetoothAccess(
            granted = granted,
            onRequest = { permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) },
            onOpenSettings = {
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
            }
        )
    }
}