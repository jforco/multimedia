package com.frc.multimedia.data.catalog

import com.frc.multimedia.core.model.Song

/**
 * Fusiona el catálogo de fábrica nuevo con el catálogo guardado del usuario.
 *
 * Reglas:
 * - Una canción de fábrica que falta se añade.
 * - Una canción de fábrica que el usuario **no ha tocado** (no es suya y
 *   `updatedAt == 0`, porque el editor siempre fija la fecha) se sustituye por
 *   la versión nueva.
 * - Una canción editada por el usuario y las que él creó no se tocan.
 *
 * Limitación conocida: una canción de fábrica que el usuario borró vuelve a
 * aparecer cuando sube la revisión del catálogo de fábrica.
 */
internal object FactoryMerge {

    data class Result(val songs: List<Song>, val added: Int, val updated: Int)

    fun merge(saved: List<Song>, factory: List<Song>): Result {
        val merged = saved.toMutableList()
        val indexById = HashMap<String, Int>(merged.size * 2)
        merged.forEachIndexed { index, song -> indexById.putIfAbsent(song.id, index) }
        var added = 0
        var updated = 0
        for (fresh in factory) {
            if (fresh.isUserCreated) continue
            val index = indexById[fresh.id]
            if (index == null) {
                indexById[fresh.id] = merged.size
                merged.add(fresh)
                added++
            } else {
                val current = merged[index]
                if (!current.isUserCreated && current.updatedAt == 0L && current != fresh) {
                    merged[index] = fresh
                    updated++
                }
            }
        }
        return Result(merged, added, updated)
    }
}
