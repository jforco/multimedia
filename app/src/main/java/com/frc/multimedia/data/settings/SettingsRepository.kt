package com.frc.multimedia.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.frc.multimedia.core.model.AppSettings
import com.frc.multimedia.core.model.IdleMode
import com.frc.multimedia.core.model.ProjectorFormat
import com.frc.multimedia.core.model.Role
import com.frc.multimedia.core.model.TextSize
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "adoro_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ROLE = stringPreferencesKey("role")
        val BACKGROUND = stringPreferencesKey("background")
        val PROJECTOR_FORMAT = stringPreferencesKey("projector_format")
        val TEXT_SIZE = stringPreferencesKey("text_size")
        val AUTO_RECONNECT = stringPreferencesKey("auto_reconnect")
        val VOLUME_KEYS = stringPreferencesKey("volume_keys")
        val RECENT_IDS = stringPreferencesKey("recent_ids")
        val ONBOARDED = stringPreferencesKey("onboarded")
        val IDLE_MODE = stringPreferencesKey("idle_mode")
        val IDLE_LOGO = stringPreferencesKey("idle_logo")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            role = prefs[Keys.ROLE]?.let { runCatching { Role.valueOf(it) }.getOrNull() } ?: Role.NONE,
            backgroundId = prefs[Keys.BACKGROUND] ?: "celeste",
            projectorFormat = prefs[Keys.PROJECTOR_FORMAT]?.let { runCatching { ProjectorFormat.valueOf(it) }.getOrNull() }
                ?: ProjectorFormat.AUTO,
            textSize = prefs[Keys.TEXT_SIZE]?.let { runCatching { TextSize.valueOf(it) }.getOrNull() } ?: TextSize.NORMAL,
            autoReconnect = prefs[Keys.AUTO_RECONNECT]?.toBooleanStrictOrNull() ?: true,
            volumeKeysNavigate = prefs[Keys.VOLUME_KEYS]?.toBooleanStrictOrNull() ?: true,
            onboarded = prefs[Keys.ONBOARDED]?.toBooleanStrictOrNull() ?: false,
            idleMode = prefs[Keys.IDLE_MODE]?.let { runCatching { IdleMode.valueOf(it) }.getOrNull() }
                ?: IdleMode.LOGO,
            idleLogoPath = prefs[Keys.IDLE_LOGO]?.takeIf { it.isNotBlank() }
        )
    }

    /** Identificadores de lo último proyectado, del más reciente al más antiguo. */
    val recentIds: Flow<List<String>> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.RECENT_IDS]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
    }

    /** Anota un contenido como reciente y lo pone el primero (máximo 5). */
    suspend fun noteRecent(id: String) = context.settingsDataStore.edit { prefs ->
        val current = prefs[Keys.RECENT_IDS]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        prefs[Keys.RECENT_IDS] = (listOf(id) + current.filter { it != id }).take(5).joinToString("\n")
    }

    suspend fun setRole(role: Role) = context.settingsDataStore.edit { it[Keys.ROLE] = role.name }
    suspend fun setBackground(id: String) = context.settingsDataStore.edit { it[Keys.BACKGROUND] = id }
    suspend fun setProjectorFormat(format: ProjectorFormat) = context.settingsDataStore.edit { it[Keys.PROJECTOR_FORMAT] = format.name }
    suspend fun setTextSize(size: TextSize) = context.settingsDataStore.edit { it[Keys.TEXT_SIZE] = size.name }
    suspend fun setAutoReconnect(enabled: Boolean) =
        context.settingsDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled.toString() }
    suspend fun setVolumeKeysNavigate(enabled: Boolean) =
        context.settingsDataStore.edit { it[Keys.VOLUME_KEYS] = enabled.toString() }
    suspend fun setOnboarded(done: Boolean) =
        context.settingsDataStore.edit { it[Keys.ONBOARDED] = done.toString() }

    /** Qué se ve en el proyector cuando no hay nada proyectado. */
    suspend fun setIdleMode(mode: IdleMode) = context.settingsDataStore.edit { it[Keys.IDLE_MODE] = mode.name }

    /** Ruta de la imagen del logo en reposo (nula si se usa el rótulo de Adoro). */
    suspend fun setIdleLogo(path: String?) = context.settingsDataStore.edit {
        if (path == null) it.remove(Keys.IDLE_LOGO) else it[Keys.IDLE_LOGO] = path
    }
}
