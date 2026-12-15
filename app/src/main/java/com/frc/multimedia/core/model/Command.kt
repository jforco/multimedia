package com.frc.multimedia.core.model

/** Comandos que el control remoto envía al presentador. */
sealed class Command {
    data object Next : Command()
    data object Previous : Command()
    data class Goto(val index: Int) : Command()
    data class SelectSong(val songId: String) : Command()
    data class SelectFile(val fileId: String) : Command()
    data class SetBackground(val backgroundId: String) : Command()
    data object Black : Command()
    data object Unblack : Command()
    data object ShowCover : Command()
    data object Chorus : Command()
    data object BackToList : Command()

    /** Nombre del comando tal y como viaja por el protocolo. */
    val wireName: String
        get() = when (this) {
            Next -> "NEXT"
            Previous -> "PREVIOUS"
            is Goto -> "GOTO"
            is SelectSong -> "SELECT_SONG"
            is SelectFile -> "SELECT_FILE"
            is SetBackground -> "BACKGROUND"
            Black -> "BLACK"
            Unblack -> "UNBLACK"
            ShowCover -> "COVER"
            Chorus -> "CHORUS"
            BackToList -> "BACK_TO_LIST"
        }

    /** Argumento del comando; solo cuatro de los once lo usan. */
    val wireArg: String?
        get() = when (this) {
            is Goto -> index.toString()
            is SelectSong -> songId
            is SelectFile -> fileId
            is SetBackground -> backgroundId
            else -> null
        }

    companion object {
        /**
         * Reconstruye el comando desde el cable. Devuelve null si el mensaje no
         * es válido (nombre desconocido o argumento que no se puede interpretar),
         * que es exactamente lo que antes se ignoraba en silencio.
         */
        fun fromWire(name: String, arg: String?): Command? = when (name) {
            "NEXT" -> Next
            "PREVIOUS" -> Previous
            "GOTO" -> arg?.toIntOrNull()?.let { Goto(it) }
            "SELECT_SONG" -> arg?.let { SelectSong(it) }
            "SELECT_FILE" -> arg?.let { SelectFile(it) }
            "BACKGROUND" -> arg?.let { SetBackground(it) }
            "BLACK" -> Black
            "UNBLACK" -> Unblack
            "COVER" -> ShowCover
            "CHORUS" -> Chorus
            "BACK_TO_LIST" -> BackToList
            else -> null
        }
    }
}

/** Qué pasó al aplicar un comando al estado de proyección. */
sealed interface CommandResult {
    /** El comando se aplicó (o no tenía efecto, como «siguiente» al final). */
    data object Applied : CommandResult

    /** La canción indicada no está en el catálogo del presentador. */
    data object SongMissing : CommandResult

    /** El archivo indicado no está en la biblioteca del presentador. */
    data object FileMissing : CommandResult
}