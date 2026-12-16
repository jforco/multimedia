package com.frc.multimedia.data.catalog

import android.content.Context
import android.net.Uri
import android.util.Log
import com.frc.multimedia.core.model.Song
import com.frc.multimedia.core.model.matchingSongs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Repositorio del catálogo de canciones. Mantiene el estado en memoria y
 * persiste los cambios en el archivo interno del usuario.
 */
class SongRepository(context: Context) {

    private val catalog = SongCatalog(context)
    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    /** Si el catálogo se pudo leer; lo observa la interfaz para avisar. */
    private val _catalogReadable = MutableStateFlow(true)
    val catalogReadable: StateFlow<Boolean> = _catalogReadable.asStateFlow()

    init {
        refresh()
    }

    private fun refresh() {
        _catalogReadable.value = try {
            _songs.value = catalog.load()
            true
        } catch (e: Exception) {
            Log.e("SongRepository", "No se pudo leer el catálogo guardado", e)
            false
        }
    }

    fun all(): List<Song> = _songs.value

    fun byId(id: String): Song? = _songs.value.firstOrNull { it.id == id }

    fun search(query: String): List<Song> = _songs.value.matchingSongs(query)

    @Synchronized
    fun addOrUpdate(song: Song): Boolean = try {
        catalog.addOrUpdate(song)
        refresh()
        _catalogReadable.value
    } catch (e: Exception) {
        Log.e("SongRepository", "No se pudo guardar «${song.title}»", e)
        false
    }

    @Synchronized
    fun delete(id: String): Boolean = try {
        catalog.delete(id)
        refresh()
        _catalogReadable.value
    } catch (e: Exception) {
        Log.e("SongRepository", "No se pudo eliminar la canción $id", e)
        false
    }

    fun exportTo(uri: Uri): Boolean = catalog.exportTo(uri)

    /** Si hay una copia anterior del catálogo para restaurar. */
    fun hasBackup(): Boolean = catalog.hasBackup()

    @Synchronized
    fun restoreBackup(): Boolean = catalog.restoreBackup().also { if (it) refresh() }

    @Synchronized
    fun resetToFactory(): Boolean = catalog.resetToFactory().also { if (it) refresh() }

    @Synchronized
    fun importFrom(uri: Uri, overwrite: Boolean): SongCatalog.ImportResult {
        val result = catalog.importFrom(uri, overwrite)
        if (result.error == null) refresh()
        return result
    }
}
