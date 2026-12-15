package com.frc.multimedia.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Cómo pinta la vista previa PPTX en el teléfono del presentador.
 *
 * - [VIEWER]: la vista previa abre su propio visor (un WebView por diapositiva).
 * - [CAPTURE]: la vista previa se sirve de la captura que ya hace la ventana
 *   del proyector, para no cargar la presentación dos veces en el mismo equipo.
 */
enum class PptxPreviewState { VIEWER, CAPTURE }

/**
 * Máquina de estados de la vista previa PPTX.
 *
 * Cuando la ventana del proyector está capturando (hay pantalla externa y remoto
 * conectado), la vista previa entra en [PptxPreviewState.CAPTURE] y reutiliza esas
 * capturas. Si la ventana no entrega la captura de la diapositiva actual en
 * [timeoutMs], se vuelve al visor local: así nunca se queda una vista previa
 * congelada o mostrando la diapositiva equivocada.
 *
 * [update] y [captureReady] deben llamarse desde el hilo principal; el
 * temporizador usa el ámbito que se inyecta (en pruebas, tiempo virtual).
 */
class PptxPreviewMode(
    private val scope: CoroutineScope,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS
) {

    private val _state = MutableStateFlow(PptxPreviewState.VIEWER)
    val state: StateFlow<PptxPreviewState> = _state.asStateFlow()

    private var slideKey: String? = null
    private var timeoutJob: Job? = null

    /**
     * Actualiza el modo con la situación actual de la ventana.
     *
     * @param windowCapturing la ventana del proyector existe y está capturando.
     * @param key identificador de la diapositiva actual (`contenido#índice`).
     */
    fun update(windowCapturing: Boolean, key: String?) {
        if (!windowCapturing) {
            // Sin ventana no hay capturas: se vuelve al visor local.
            reset()
            return
        }
        if (key == slideKey) return
        slideKey = key
        if (key == null) {
            reset()
            return
        }
        _state.value = PptxPreviewState.CAPTURE
        startTimeout(key)
    }

    /** La ventana confirmó que la captura de [key] ya está disponible. */
    fun captureReady(key: String) {
        if (key != slideKey || _state.value != PptxPreviewState.CAPTURE) return
        timeoutJob?.cancel()
        timeoutJob = null
    }

    private fun reset() {
        slideKey = null
        timeoutJob?.cancel()
        timeoutJob = null
        _state.value = PptxPreviewState.VIEWER
    }

    private fun startTimeout(key: String) {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(timeoutMs)
            // Si mientras tanto cambió la diapositiva, este temporizador ya no
            // importa: el nuevo tendrá el suyo.
            if (slideKey == key && _state.value == PptxPreviewState.CAPTURE) {
                _state.value = PptxPreviewState.VIEWER
            }
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 4_000L
    }
}
