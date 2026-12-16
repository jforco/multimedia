package com.frc.multimedia.data.catalog

import com.frc.multimedia.core.model.Song

/**
 * Validación de un catálogo que viene de fuera (archivo importado).
 *
 * Un catálogo se acepta entero o no se acepta: así un archivo dañado o
 * malicioso no puede dejar el catálogo a medias ni llenar la memoria. Los
 * límites son holgados respecto al catálogo de fábrica (160 canciones, ids de
 * 11 caracteres, estrofas de hasta 8 líneas de 75 caracteres).
 */
internal object CatalogValidator {
    /** Última versión del formato de archivo que esta app sabe leer. */
    const val SUPPORTED_VERSION = 1

    const val MAX_FILE_BYTES = 5 * 1024 * 1024
    const val MAX_SONGS = 5_000
    const val MAX_ID = 128
    const val MAX_TITLE = 200
    const val MAX_NUMBER = 16
    const val MAX_STANZAS = 100
    const val MAX_LINES = 200
    const val MAX_LINE_LENGTH = 1_000

    /** Primer problema encontrado, o null si el catálogo es válido. */
    fun validate(file: CatalogFile): String? {
        if (file.version > SUPPORTED_VERSION) {
            return "El archivo es de una versión más nueva de la aplicación (${file.version})."
        }
        if (file.songs.size > MAX_SONGS) return "Demasiadas canciones (máximo $MAX_SONGS)."
        val seen = HashSet<String>(file.songs.size)
        file.songs.forEachIndexed { index, song ->
            val name = "Canción ${index + 1}"
            validateSong(song, name)?.let { return it }
            if (!seen.add(song.id)) return "$name: el identificador «${song.id}» está repetido."
        }
        return null
    }

    private fun validateSong(song: Song, name: String): String? {
        if (song.id.isBlank() || song.id.length > MAX_ID) return "$name: identificador no válido."
        if (song.title.isBlank()) return "$name: no tiene título."
        if (song.title.length > MAX_TITLE) return "$name: el título es demasiado largo."
        if (song.number.length > MAX_NUMBER) return "$name: el número es demasiado largo."
        if (song.stanzas.size > MAX_STANZAS) return "$name: demasiadas estrofas (máximo $MAX_STANZAS)."
        song.stanzas.forEach { lines -> linesProblem(lines, name)?.let { return it } }
        song.chorus?.let { linesProblem(it, name)?.let { problem -> return problem } }
        return null
    }

    private fun linesProblem(lines: List<String>, name: String): String? {
        if (lines.size > MAX_LINES) return "$name: demasiadas líneas en una estrofa (máximo $MAX_LINES)."
        if (lines.any { it.length > MAX_LINE_LENGTH }) return "$name: una línea es demasiado larga."
        return null
    }
}
