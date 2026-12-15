package com.frc.multimedia.data.projection

import com.frc.multimedia.core.model.IdleMode
import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.content.song.Slides
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Estado del contenido que se proyecta. El presentador es la fuente de verdad;
 * el remoto recibe copias de este estado.
 */
class ProjectionState {

    private val _content = MutableStateFlow<ProjectionContent?>(null)
    val content: StateFlow<ProjectionContent?> = _content.asStateFlow()

    private val _slideIndex = MutableStateFlow(0)
    val slideIndex: StateFlow<Int> = _slideIndex.asStateFlow()

    private val _backgroundId = MutableStateFlow("celeste")
    val backgroundId: StateFlow<String> = _backgroundId.asStateFlow()

    private val _black = MutableStateFlow(false)
    val black: StateFlow<Boolean> = _black.asStateFlow()

    private val _textScale = MutableStateFlow(1f)
    val textScale: StateFlow<Float> = _textScale.asStateFlow()

    /** Qué se ve en el proyector cuando no hay nada proyectado. */
    private val _idleMode = MutableStateFlow(IdleMode.LOGO)
    val idleMode: StateFlow<IdleMode> = _idleMode.asStateFlow()

    /** Ruta de la imagen del logo en reposo (nula si se usa el rótulo de Adoro). */
    private val _idleLogoPath = MutableStateFlow<String?>(null)
    val idleLogoPath: StateFlow<String?> = _idleLogoPath.asStateFlow()

    fun setIdleMode(mode: IdleMode) {
        _idleMode.value = mode
    }

    fun setIdleLogo(path: String?) {
        _idleLogoPath.value = path
    }

    fun open(content: ProjectionContent, startIndex: Int = 0) {
        _content.value = content
        _slideIndex.value = startIndex.coerceIn(0, Slides.count(content) - 1)
    }

    fun next() = goto(_slideIndex.value + 1)

    fun previous() = goto(_slideIndex.value - 1)

    fun goto(index: Int) {
        val content = _content.value ?: return
        if (index !in 0 until Slides.count(content) || index == _slideIndex.value) return
        _slideIndex.value = index
    }

    fun setBackground(id: String) {
        _backgroundId.value = id
    }

    fun setBlack(black: Boolean) {
        _black.value = black
    }

    fun setTextScale(scale: Float) {
        _textScale.value = scale
    }

    fun close() {
        _content.value = null
        _slideIndex.value = 0
        _black.value = false
    }
}
