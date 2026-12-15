package com.frc.multimedia.core.model

import kotlinx.serialization.Serializable
import java.text.Normalizer

/**
 * Una canción del catálogo interno.
 * Las estrofas son una lista de estrofas, y cada estrofa es una lista de versos.
 */
@Serializable
data class Song(
    val id: String,
    val number: String = "",
    val title: String,
    val stanzas: List<List<String>> = emptyList(),
    val chorus: List<String>? = null,
    val isUserCreated: Boolean = false,
    val updatedAt: Long = 0L
) {
    val hasChorus: Boolean get() = !chorus.isNullOrEmpty()

    /** Texto completo para búsquedas. */
    val searchableText: String
        get() = buildString {
            append(number)
            append(' ')
            append(title)
            stanzas.forEach { stanza ->
                append(' ')
                stanza.forEach { append(it); append(' ') }
            }
            chorus?.forEach { append(it); append(' ') }
        }.forSongSearch()
}

private val searchAccents = Regex("\\p{M}+")

private fun String.forSongSearch(): String =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(searchAccents, "")

internal fun List<Song>.matchingSongs(query: String): List<Song> {
    val term = query.trim().forSongSearch()
    val matches = if (term.isEmpty()) this else filter { term in it.searchableText }
    return matches.sortedWith(compareBy({ it.number.toIntOrNull() ?: Int.MAX_VALUE }, { it.title.lowercase() }))
}
