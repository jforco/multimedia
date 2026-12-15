package com.frc.multimedia.projection

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.frc.multimedia.core.model.Backgrounds
import com.frc.multimedia.core.model.IdleMode
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.ProjectorInfo
import com.frc.multimedia.core.theme.AdoroTheme
import com.frc.multimedia.data.projection.ProjectionState
import com.frc.multimedia.data.projection.ProjectorState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Detecta la pantalla externa (USB-C/HDMI) y muestra el contenido proyectado en
 * un [android.app.Presentation], dejando el teléfono libre como centro de control.
 *
 * La detección de la resolución permite saber si el proyector es 4:3 (antiguo) o
 * 16:9 (moderno). Las canciones se muestran siempre en 4:3; el contenido
 * importado usa todo el ancho disponible del proyector.
 */
class ProjectionManager(
    private val context: Context,
    private val state: ProjectionState,
    private val projectorState: ProjectorState,
    private val onPptxThumbnail: ((ImportedFile, Int, ByteArray) -> Unit)? = null,
    private val remoteConnected: StateFlow<Boolean> = MutableStateFlow(false)
) {
    private val displayManager =
        context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private val handler = Handler(Looper.getMainLooper())
    private var presentation: AdoroPresentation? = null
    private var scope: CoroutineScope? = null
    private var stateJob: Job? = null

    private val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refresh()
        override fun onDisplayRemoved(displayId: Int) = refresh()
        override fun onDisplayChanged(displayId: Int) = refresh()
    }

    fun start() {
        if (stateJob != null) return
        displayManager.registerDisplayListener(listener, handler)
        val job = SupervisorJob()
        val newScope = CoroutineScope(job + Dispatchers.Main.immediate)
        scope = newScope
        stateJob = newScope.launch {
            combine(state.content, state.idleMode) { _, _ -> Unit }.collect { refresh() }
        }
    }

    fun stop() {
        val running = stateJob ?: return
        stateJob = null
        running.cancel()
        // El ámbito se crea en cada start(): si no se cancela, cada ciclo
        // dejaría una corrutina viva escuchando el estado de proyección.
        scope?.cancel()
        scope = null
        displayManager.unregisterDisplayListener(listener)
        presentation?.dismiss()
        presentation = null
        projectorState.update(ProjectorInfo())
    }

    fun findExternalDisplay(): Display? {
        // Primero las pantallas de presentación (salida HDMI/DP Alt Mode).
        val presentation = displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }
        if (presentation != null) return presentation
        // Respaldo: algunas ROMs exponen la salida externa como una pantalla
        // secundaria normal, sin la marca de presentación.
        return displayManager.getDisplays()
            .firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }
    }

    private fun updateInfo(display: Display?, blocked: Boolean = false) {
        if (display == null) {
            projectorState.update(ProjectorInfo())
            return
        }
        val metrics = DisplayMetrics()
        display.getRealMetrics(metrics)
        val w = maxOf(metrics.widthPixels, metrics.heightPixels)
        val h = minOf(metrics.widthPixels, metrics.heightPixels)
        projectorState.update(
            ProjectorInfo(
                connected = true,
                width = w,
                height = h,
                densityDpi = metrics.densityDpi,
                name = display.name,
                blocked = blocked
            )
        )
    }

    private fun refresh() {
        val display = findExternalDisplay()
        val current = presentation
        var blocked = false
        if (display == null || (state.content.value == null && state.idleMode.value == IdleMode.OFF)) {
            current?.dismiss()
            presentation = null
        } else if (current == null || !current.isShowing || current.display.displayId != display.displayId) {
            current?.dismiss()
            presentation = try {
                AdoroPresentation(context, display, state, onPptxThumbnail, remoteConnected)
                    .also { it.show() }
            } catch (e: WindowManager.InvalidDisplayException) {
                // La pantalla existe pero no se puede pintar en ella: normalmente
                // el sistema la está usando (espejo de pantalla) y es privada.
                Log.w("AdoroProjection", "No se pudo abrir la pantalla externa", e)
                blocked = true
                null
            }
        }
        updateInfo(display, blocked)
        Log.i(
            "AdoroProjection",
            "pantallas: " + displayManager.getDisplays().joinToString(", ") {
                "#${it.displayId} ${it.name} ${it.mode.physicalWidth}x${it.mode.physicalHeight}"
            } + " | externa usada: ${display?.name ?: "ninguna"} | bloqueada: $blocked"
        )
    }
}

class AdoroPresentation(
    context: Context,
    display: Display,
    private val state: ProjectionState,
    private val onPptxThumbnail: ((ImportedFile, Int, ByteArray) -> Unit)? = null,
    private val remoteConnected: StateFlow<Boolean> = MutableStateFlow(false)
) : android.app.Presentation(context, display) {

    private val lifecycleOwner = PresentationLifecycleOwner()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleOwner.onCreate()
        // El lifecycle se destruye solo cuando la ventana se cierra de verdad.
        // En onDetachedFromWindow no sirve: una ventana puede desvincularse y
        // volver a mostrarse (cambio de pantalla), y un LifecycleRegistry no
        // puede pasar de DESTROYED a STARTED.
        setOnDismissListener { lifecycleOwner.onDestroy() }
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Compose necesita un ViewTreeLifecycleOwner en la ventana; un Presentation
        // no lo aporta por sí solo (por eso antes se caía al proyectar).
        window?.decorView?.setViewTreeLifecycleOwner(lifecycleOwner)
        window?.decorView?.setViewTreeSavedStateRegistryOwner(lifecycleOwner)
        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        }
        setContentView(composeView)
        composeView.setContent {
            AdoroTheme {
                val content by state.content.collectAsStateWithLifecycle()
                val index by state.slideIndex.collectAsStateWithLifecycle()
                val bgId by state.backgroundId.collectAsStateWithLifecycle()
                val black by state.black.collectAsStateWithLifecycle()
                val textScale by state.textScale.collectAsStateWithLifecycle()
                val idleMode by state.idleMode.collectAsStateWithLifecycle()
                val idleLogo by state.idleLogoPath.collectAsStateWithLifecycle()
                val connected by remoteConnected.collectAsStateWithLifecycle()
                ProjectionScreen(
                    content = content,
                    index = index,
                    background = Backgrounds.byId(bgId),
                    black = black,
                    textScale = textScale,
                    idleMode = idleMode,
                    idleLogoPath = idleLogo,
                    // La miniatura del PPTX solo hace falta si hay remoto:
                    // sin ella el visor usa el renderizado por hardware (más fluido).
                    onPptxThumbnail = if (connected) onPptxThumbnail else null
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleOwner.onStart()
        lifecycleOwner.onResume()
    }

    override fun onStop() {
        lifecycleOwner.onPause()
        lifecycleOwner.onStop()
        super.onStop()
    }
}

/** LifecycleOwner mínimo para la ventana secundaria del proyector. */
private class PresentationLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private var destroyed = false
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun onStart() = registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    fun onResume() = registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    fun onPause() = registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
    fun onStop() = registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)

    fun onDestroy() {
        if (destroyed) return
        destroyed = true
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    }
}
