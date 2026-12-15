package com.frc.multimedia.data.catalog

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import android.util.Log
import com.frc.multimedia.core.AdoroJson
import com.frc.multimedia.core.model.Song
import com.frc.multimedia.util.readTextOrNull
import com.frc.multimedia.util.writeText
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.IOException

@Serializable
data class CatalogFile(
    val version: Int = 1,
    /**
     * Revisión del catálogo de fábrica con el que se sembró o se fusionó este
     * archivo. Si el `default.json` de la app trae una revisión mayor, las
     * canciones de fábrica nuevas o corregidas se fusionan (ver [FactoryMerge]).
     */
    val factoryRevision: Int = 0,
    val songs: List<Song> = emptyList()
)

/**
 * Persistencia del catálogo de canciones en un archivo JSON interno.
 *
 * Este archivo vive en el almacenamiento interno del usuario, así que sus
 * ediciones y canciones propias no se pierden al actualizar la app. Solo las
 * canciones de fábrica que el usuario no ha tocado se renuevan cuando sube la
 * `factoryRevision` de `assets/songs/default.json`.
 */
class SongCatalog(private val context: Context) {

    private val catalogFile = AtomicFile(File(context.filesDir, "songs/catalog.json"))

    /** Catálogo de fábrica de los assets (se lee una vez por instancia). */
    private val factory: CatalogFile? by lazy { loadDefaultFromAssets() }

    /** Revisión de fábrica del archivo guardado (null si aún no se ha leído). */
    private var savedRevision: Int? = null

    @Synchronized
    fun load(): List<Song> {
        val stored = try {
            catalogFile.readTextOrNull()?.let { AdoroJson.storage.decodeFromString<CatalogFile>(it) }
        } catch (e: Exception) {
            throw IOException("No se pudo leer el catálogo guardado.", e)
        }
        if (stored != null) {
            savedRevision = stored.factoryRevision
            return mergeFactoryIfNewer(stored)
        }
        val seeded = factory?.songs.orEmpty()
        // Si el asset de fábrica no se pudo leer, no se guarda una lista vacía:
        // así el próximo arranque lo reintenta en vez de dejar el catálogo
        // vacío para siempre.
        if (seeded.isNotEmpty()) save(seeded)
        return seeded
    }

    /** Si los assets traen una revisión de fábrica mayor, fusiona y guarda. */
    private fun mergeFactoryIfNewer(stored: CatalogFile): List<Song> {
        val fresh = factory ?: return stored.songs
        if (stored.factoryRevision >= fresh.factoryRevision) return stored.songs
        val result = FactoryMerge.merge(stored.songs, fresh.songs)
        Log.i(TAG, "Catálogo de fábrica ${stored.factoryRevision} → ${fresh.factoryRevision}: " +
            "${result.added} nuevas, ${result.updated} actualizadas")
        try {
            write(result.songs, fresh.factoryRevision)
        } catch (e: Exception) {
            // No se pierde nada: se reintentará en el próximo arranque.
            Log.e(TAG, "No se pudo guardar el catálogo fusionado", e)
        }
        return result.songs
    }

    private fun loadDefaultFromAssets(): CatalogFile? {
        return try {
            context.assets.open("songs/default.json").bufferedReader().use { it.readText() }
                .let { AdoroJson.storage.decodeFromString<CatalogFile>(it) }
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo leer el catálogo de fábrica (assets/songs/default.json)", e)
            null
        }
    }

    private fun write(songs: List<Song>, revision: Int) {
        catalogFile.writeText(
            AdoroJson.storage.encodeToString(CatalogFile(factoryRevision = revision, songs = songs))
        )
        savedRevision = revision
    }

    /**
     * Guarda las canciones. Un catálogo que nunca se leyó se considera al día
     * con el de fábrica (así no se fusiona de nuevo lo que acaba de escribirse).
     */
    @Synchronized
    fun save(songs: List<Song>) = write(songs, savedRevision ?: factory?.factoryRevision ?: 0)

    @Synchronized
    fun addOrUpdate(song: Song) {
        val songs = load().toMutableList()
        val index = songs.indexOfFirst { it.id == song.id }
        if (index >= 0) songs[index] = song else songs.add(song)
        save(songs)
    }

    @Synchronized
    fun delete(id: String) {
        save(load().filterNot { it.id == id })
    }

    @Synchronized
    fun exportTo(uri: Uri): Boolean {
        return try {
            val songs = load()
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(AdoroJson.storage.encodeToString(CatalogFile(factoryRevision = savedRevision ?: 0, songs = songs)).toByteArray())
            } != null
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo exportar el catálogo", e)
            false
        }
    }

    @Synchronized
    fun importFrom(uri: Uri, overwrite: Boolean): ImportResult {
        return try {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                ?: return ImportResult(0, 0, "No se pudo leer el archivo")
            val imported = AdoroJson.storage.decodeFromString<CatalogFile>(text).songs
            val current = load().toMutableList()
            var added = 0
            var updated = 0
            imported.forEach { song ->
                val index = current.indexOfFirst { it.id == song.id }
                if (index >= 0) {
                    if (overwrite) {
                        current[index] = song
                        updated++
                    }
                } else {
                    current.add(song)
                    added++
                }
            }
            save(current)
            ImportResult(added, updated, null)
        } catch (e: Exception) {
            ImportResult(0, 0, e.message ?: "Error al importar")
        }
    }

    data class ImportResult(val added: Int, val updated: Int, val error: String?)

    private companion object {
        const val TAG = "SongCatalog"
    }
}
