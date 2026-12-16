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

    private val catalogPath = File(context.filesDir, "songs/catalog.json")
    private val catalogFile = AtomicFile(catalogPath)

    /**
     * Copia del último catálogo que se pudo leer, anterior al último guardado.
     * Ojo: no puede llamarse `catalog.json.bak`, porque `AtomicFile` usa ese
     * nombre para su propia recuperación y lo renombraría sobre el catálogo.
     */
    private val backupPath = File(catalogPath.parentFile, "catalog.backup.json")

    /** El archivo dañado se aparta aquí antes de restaurar o empezar de cero. */
    private val corruptPath = File(catalogPath.parentFile, "catalog.corrupt.json")

    /**
     * Si el archivo en disco se leyó bien o lo escribimos nosotros. Solo
     * entonces se copia a la copia antes de sobrescribirlo: nunca se guarda
     * como copia un archivo ilegible.
     */
    private var knownGood = false

    /** Catálogo de fábrica de los assets (se lee una vez por instancia). */
    private val factory: CatalogFile? by lazy { loadDefaultFromAssets() }

    /** Revisión de fábrica del archivo guardado (null si aún no se ha leído). */
    private var savedRevision: Int? = null

    @Synchronized
    fun load(): List<Song> {
        val stored = try {
            catalogFile.readTextOrNull()?.let { AdoroJson.storage.decodeFromString<CatalogFile>(it) }
        } catch (e: Exception) {
            knownGood = false
            throw IOException("No se pudo leer el catálogo guardado.", e)
        }
        if (stored != null) {
            knownGood = true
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
        if (knownGood && catalogPath.exists()) backUpCurrent()
        catalogFile.writeText(
            AdoroJson.storage.encodeToString(CatalogFile(factoryRevision = revision, songs = songs))
        )
        savedRevision = revision
        knownGood = true
    }

    /** Copia el catálogo actual a `catalog.backup.json`; un fallo aquí no impide guardar. */
    private fun backUpCurrent() {
        try {
            catalogPath.copyTo(backupPath, overwrite = true)
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo copiar el catálogo a catalog.backup.json", e)
        }
    }

    /** Si hay una copia anterior que se pueda leer y pasa la validación. */
    @Synchronized
    fun hasBackup(): Boolean = readBackup() != null

    private fun readBackup(): CatalogFile? = try {
        if (!backupPath.exists()) null
        else AdoroJson.storage.decodeFromString<CatalogFile>(backupPath.readText())
            .takeIf { CatalogValidator.validate(it) == null }
    } catch (e: Exception) {
        null
    }

    /**
     * Recupera la copia anterior. El archivo dañado no se borra: queda como
     * `catalog.corrupt.json` por si hay que rescatar algo a mano.
     */
    @Synchronized
    fun restoreBackup(): Boolean {
        val backup = readBackup() ?: return false
        return try {
            setCorruptAside()
            // No hay un catálogo legible en disco: no se copia nada a la copia.
            knownGood = false
            write(backup.songs, backup.factoryRevision)
            true
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo restaurar la copia del catálogo", e)
            false
        }
    }

    /**
     * Empieza de cero con el catálogo de fábrica. Se pierden las canciones
     * propias del archivo dañado, que se conserva como `catalog.corrupt.json`.
     */
    @Synchronized
    fun resetToFactory(): Boolean {
        val seeded = factory?.songs.orEmpty()
        if (seeded.isEmpty()) return false
        return try {
            setCorruptAside()
            catalogFile.delete()
            knownGood = false
            savedRevision = null
            load()
            true
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo reiniciar el catálogo", e)
            false
        }
    }

    private fun setCorruptAside() {
        if (catalogPath.exists()) catalogPath.copyTo(corruptPath, overwrite = true)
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
            val bytes = context.contentResolver.openInputStream(uri)?.use { readBounded(it) }
                ?: return ImportResult(0, 0, "No se pudo leer el archivo")
            if (bytes.size > CatalogValidator.MAX_FILE_BYTES) {
                return ImportResult(0, 0, "El archivo es demasiado grande (máximo ${CatalogValidator.MAX_FILE_BYTES / (1024 * 1024)} MB).")
            }
            val file = try {
                AdoroJson.storage.decodeFromString<CatalogFile>(bytes.decodeToString())
            } catch (e: Exception) {
                return ImportResult(0, 0, "El archivo no es un catálogo de Adoro válido.")
            }
            CatalogValidator.validate(file)?.let { return ImportResult(0, 0, it) }
            val imported = file.songs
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

    /** Lee como mucho un byte más que el máximo, para detectar el exceso sin cargarlo entero. */
    private fun readBounded(input: java.io.InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (out.size() <= CatalogValidator.MAX_FILE_BYTES) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    data class ImportResult(val added: Int, val updated: Int, val error: String?)

    private companion object {
        const val TAG = "SongCatalog"
    }
}
