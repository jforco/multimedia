package com.frc.multimedia.core.model

/** Contenido que se está proyectando. */
sealed class ProjectionContent {
    data class SongContent(val song: Song) : ProjectionContent()
    data class DeckContent(val file: ImportedFile) : ProjectionContent()
    data class ImageContent(val file: ImportedFile) : ProjectionContent()

    /** Identificador estable para las miniaturas compartidas con el remoto. */
    fun contentId(): String = when (this) {
        is SongContent -> song.id
        is DeckContent -> file.id
        is ImageContent -> file.id
    }
}
