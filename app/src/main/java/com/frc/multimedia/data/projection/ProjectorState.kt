package com.frc.multimedia.data.projection

import com.frc.multimedia.core.model.ProjectorInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Estado observable del proyector externo conectado. */
class ProjectorState {
    private val _info = MutableStateFlow(ProjectorInfo())
    val info: StateFlow<ProjectorInfo> = _info.asStateFlow()

    fun update(info: ProjectorInfo) {
        _info.value = info
    }
}
