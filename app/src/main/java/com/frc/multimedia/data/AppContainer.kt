package com.frc.multimedia.data

import android.content.Context
import com.frc.multimedia.connection.ConnectionManager
import com.frc.multimedia.data.catalog.SongRepository
import com.frc.multimedia.data.content.ContentRepository
import com.frc.multimedia.data.projection.ProjectionState
import com.frc.multimedia.data.projection.ProjectorState
import com.frc.multimedia.data.settings.SettingsRepository
import com.frc.multimedia.data.thumbnail.ThumbnailStore

/**
 * Contenedor de dependencias simple (sin framework de DI) compartido por toda la app.
 */
class AppContainer(context: Context) {
    val songRepository = SongRepository(context)
    val settingsRepository = SettingsRepository(context)
    val contentRepository = ContentRepository(context)
    val projectionState = ProjectionState()
    val projectorState = ProjectorState()
    val thumbnailStore = ThumbnailStore(context)
    val connectionManager = ConnectionManager(
        context = context,
        projectionState = projectionState,
        songRepository = songRepository,
        contentRepository = contentRepository,
        thumbnailStore = thumbnailStore
    )
}