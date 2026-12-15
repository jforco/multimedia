package com.frc.multimedia.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frc.multimedia.core.model.ConnectionState
import com.frc.multimedia.ui.AppViewModel

sealed class Screen {
    data object Home : Screen()
    data object Control : Screen()
    data object Settings : Screen()
    data class Editor(val songId: String?) : Screen()

    /** Identificador que se guarda al rotar o matar el proceso. */
    fun route(): String = when (this) {
        Home -> "home"
        Control -> "control"
        Settings -> "settings"
        is Editor -> "editor:${songId ?: ""}"
    }
}

/** Reconstruye la pantalla desde [Screen.route]; un valor desconocido vuelve a Home. */
private fun screenFromRoute(route: String?): Screen = when {
    route == null || route == "home" -> Screen.Home
    route == "control" -> Screen.Control
    route == "settings" -> Screen.Settings
    route.startsWith("editor:") -> Screen.Editor(route.substringAfter("editor:").ifEmpty { null })
    else -> Screen.Home
}

@Composable
fun PresenterNav(vm: AppViewModel) {
    // La ruta se guarda: al rotar (o si el sistema mata el proceso) el
    // presentador vuelve a la misma pantalla, no a la portada.
    var route by rememberSaveable { mutableStateOf(Screen.Home.route()) }
    val screen = screenFromRoute(route)

    BackHandler(enabled = screen != Screen.Home) { route = Screen.Home.route() }

    // En la portada, retroceder solo pregunta si hay algo proyectado: en
    // mitad del culto un toque accidental no debe cortar la proyección.
    val projectedContent by vm.projection.content.collectAsStateWithLifecycle()
    var confirmExit by remember { mutableStateOf(false) }
    val activity = LocalContext.current.findActivity()
    BackHandler(enabled = screen == Screen.Home && projectedContent != null) {
        confirmExit = true
    }

    // El estado de la lista vive aquí (fuera de HomeScreen) para que no se
    // pierda al ir a proyectar o editar una canción y volver.
    var homeTab by rememberSaveable { mutableIntStateOf(0) }
    var homeSearch by rememberSaveable { mutableStateOf("") }
    val songListState = rememberLazyListState()
    val contentListState = rememberLazyListState()

    when (val s = screen) {
        Screen.Home -> HomeScreen(
            vm = vm,
            onNavigate = { route = it.route() },
            tab = homeTab,
            onTabChange = { homeTab = it },
            search = homeSearch,
            onSearchChange = { homeSearch = it },
            songListState = songListState,
            contentListState = contentListState
        )
        Screen.Control -> ControlScreen(vm, isRemote = false, onBack = { route = Screen.Home.route() })
        is Screen.Editor -> SongEditorScreen(vm, songId = s.songId, onDone = { route = Screen.Home.route() })
        Screen.Settings -> SettingsScreen(vm, onBack = { route = Screen.Home.route() })
    }

    if (confirmExit) {
        com.frc.multimedia.ui.components.ConfirmDialog(
            title = "Salir de la app",
            message = "Al salir se cerrará la proyección actual. ¿Salir de todos modos?",
            confirmLabel = "Salir",
            onConfirm = {
                confirmExit = false
                vm.closeProjection()
                activity?.finish()
            },
            onDismiss = { confirmExit = false }
        )
    }
}

/** Busca la Activity que hay detrás de un Context envuelto. */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var current: android.content.Context = this
    while (current is android.content.ContextWrapper) {
        if (current is android.app.Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
fun RemoteNav(vm: AppViewModel, simulated: Boolean = false) {
    val connState by vm.connection.collectAsStateWithLifecycle()
    var showSettings by remember { mutableStateOf(false) }
    BackHandler(enabled = showSettings || simulated) {
        if (showSettings) showSettings = false else vm.setSimulatedRemote(false)
    }
    DisposableEffect(simulated) {
        if (simulated) vm.setSimulatedRemote(true)
        onDispose { if (simulated) vm.setSimulatedRemote(false) }
    }
    when {
        showSettings -> SettingsScreen(vm, onBack = { showSettings = false })
        simulated || connState.state == ConnectionState.CONNECTED -> ControlScreen(
            vm = vm,
            isRemote = true,
            isSimulation = simulated,
            onBack = { /* el remoto permanece en control */ },
            onOpenSettings = { showSettings = true }
        )
        else -> ConnectionScreen(vm, onOpenSettings = { showSettings = true })
    }
}
