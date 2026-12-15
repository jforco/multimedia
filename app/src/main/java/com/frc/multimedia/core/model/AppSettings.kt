package com.frc.multimedia.core.model

enum class Role { NONE, PRESENTER, REMOTE }

enum class ProjectorFormat { AUTO, RATIO_4_3, RATIO_16_9 }

enum class TextSize { NORMAL, LARGE, EXTRA_LARGE }

/** Escala que aplica el proyector al tamaño de letra de las canciones. */
val TextSize.scale: Float
    get() = when (this) {
        TextSize.NORMAL -> 1f
        TextSize.LARGE -> 1.15f
        TextSize.EXTRA_LARGE -> 1.3f
    }

data class AppSettings(
    val role: Role = Role.NONE,
    val backgroundId: String = "celeste",
    val projectorFormat: ProjectorFormat = ProjectorFormat.AUTO,
    val textSize: TextSize = TextSize.NORMAL,
    val autoReconnect: Boolean = true,
    val volumeKeysNavigate: Boolean = true,
    val onboarded: Boolean = false,
    val idleMode: IdleMode = IdleMode.LOGO,
    val idleLogoPath: String? = null
)
