package com.frc.multimedia

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.frc.multimedia.connection.rememberBluetoothOn
import com.frc.multimedia.core.model.Command
import com.frc.multimedia.core.model.ConnectionState
import com.frc.multimedia.core.model.Role
import com.frc.multimedia.core.theme.AdoroTheme
import com.frc.multimedia.data.AppContainer
import com.frc.multimedia.projection.ProjectionManager
import com.frc.multimedia.ui.AppViewModel
import com.frc.multimedia.ui.components.rememberBluetoothAccess
import com.frc.multimedia.ui.screens.OnboardingScreen
import com.frc.multimedia.ui.screens.PresenterNav
import com.frc.multimedia.ui.screens.RemoteNav
import com.frc.multimedia.ui.screens.RoleScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private companion object {
        const val PREFS = "adoro_ui"
        const val KEY_NOTIFICATIONS_ASKED = "notifications_asked"
    }

    private lateinit var projectionManager: ProjectionManager
    private lateinit var container: AppContainer
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container = (application as AdoroApp).container
        projectionManager = ProjectionManager(
            context = this,
            state = container.projectionState,
            projectorState = container.projectorState,
            onPptxThumbnail = { file, index, bytes ->
                container.connectionManager.publishThumbnail(file.id, index, bytes)
            },
            remoteConnected = container.connectionManager.remoteConnected
        )
        // Solo se recoge mientras la actividad está visible: si el usuario la
        // manda al fondo no tiene sentido seguir tocando la ventana ni el
        // proyector desde aquí.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                appViewModel.presenting.collect { presenting ->
                    if (presenting) {
                        val settings = appViewModel.settings.value
                        container.projectionState.setIdleMode(settings.idleMode)
                        container.projectionState.setIdleLogo(settings.idleLogoPath)
                        projectionManager.start()
                    } else {
                        projectionManager.stop()
                    }
                }
            }
        }
        // Mientras hay contenido proyectado, la pantalla del teléfono no se
        // apaga: el presentador no puede quedarse sin controles a mitad del culto.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.projectionState.content.collect { content ->
                    if (content != null) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }
        }
        setContent {
            AdoroTheme {
                val vm: AppViewModel = viewModel()
                val settings by vm.settings.collectAsStateWithLifecycle()
                val simulated by vm.simulatedRemote.collectAsStateWithLifecycle()

                // El ciclo de vida del presentador (permiso, servidor RFCOMM y
                // cierre) vive aquí, junto al ProjectionManager, y no en la
                // navegación: así no depende de qué pantalla esté visible.
                val bluetooth = rememberBluetoothAccess()
                val bluetoothOn by rememberBluetoothOn()
                var permissionRequested by remember { mutableStateOf(false) }
                // Notificación del servicio del presentador (Android 13+): se pide una
                // sola vez; si se rechaza, el servicio funciona igual sin mostrarla.
                val notificationLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { PresenterService.restart(this@MainActivity) }
                LaunchedEffect(settings.role, simulated, bluetooth.granted, bluetoothOn) {
                    if (settings.role == Role.PRESENTER && !simulated) {
                        if (bluetooth.granted) {
                            container.connectionManager.setPresenterMode(true)
                            // Mantiene vivo el proceso mientras espera al remoto o proyecta.
                            PresenterService.start(this@MainActivity)
                            if (shouldAskNotifications()) {
                                markNotificationsAsked()
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else if (!permissionRequested) {
                            permissionRequested = true
                            bluetooth.onRequest()
                        }
                    } else {
                        // Al dejar de ser presentador se cierra el servidor
                        // RFCOMM (antes lo hacía la navegación al salir).
                        container.connectionManager.setPresenterMode(false)
                        PresenterService.stop(this@MainActivity)
                    }
                }
                DisposableEffect(Unit) {
                    onDispose {
                        container.connectionManager.stop()
                        PresenterService.stop(this@MainActivity)
                    }
                }

                when {
                    settings.role == Role.NONE -> RoleScreen(onRoleSelected = { vm.setRole(it) })
                    !settings.onboarded -> OnboardingScreen(onDone = { vm.completeOnboarding() })
                    simulated -> RemoteNav(vm, simulated = true)
                    settings.role == Role.PRESENTER -> PresenterNav(vm)
                    else -> RemoteNav(vm)
                }
            }
        }
    }

    private fun shouldAskNotifications(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED &&
            !getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_NOTIFICATIONS_ASKED, false)

    private fun markNotificationsAsked() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_NOTIFICATIONS_ASKED, true).apply()
    }

    override fun onDestroy() {
        if (::projectionManager.isInitialized) projectionManager.stop()
        super.onDestroy()
    }

    /**
     * Con la opción activada, las teclas de volumen cambian de diapositiva:
     * arriba = siguiente, abajo = anterior. Solo cuando hay algo proyectado,
     * para no quitarle el control de volumen al usuario.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val vm = appViewModel
        val settings = vm.settings.value
        val command = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> Command.Next
            KeyEvent.KEYCODE_VOLUME_DOWN -> Command.Previous
            else -> return super.onKeyDown(keyCode, event)
        }
        if (!settings.volumeKeysNavigate || vm.projection.content.value == null) return super.onKeyDown(keyCode, event)
        if (vm.simulatedRemote.value) {
            container.connectionManager.sendCommand(command)
            return true
        }
        when (settings.role) {
            Role.PRESENTER -> if (command == Command.Next) vm.next() else vm.previous()
            Role.REMOTE -> {
                if (vm.connection.value.state != ConnectionState.CONNECTED) return super.onKeyDown(keyCode, event)
                container.connectionManager.sendCommand(command)
            }
            Role.NONE -> return super.onKeyDown(keyCode, event)
        }
        return true
    }
}
