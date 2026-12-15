package com.frc.multimedia.data.projection

import com.frc.multimedia.content.song.Slides
import com.frc.multimedia.core.model.Command
import com.frc.multimedia.core.model.CommandResult
import com.frc.multimedia.core.model.ContentType
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.core.model.Song

/**
 * Aplica un comando al estado de proyección.
 *
 * Es la única implementación: la usan el presentador local, la simulación del
 * remoto y el presentador que recibe el comando por Bluetooth. Antes había tres
 * copias (`applyLocal`, `applyCommandLocally` y `handleCommand`) y podían
 * divergir.
 *
 * @param songs catálogo disponible (para `SelectSong`).
 * @param files biblioteca de archivos (para `SelectFile`).
 */
fun Command.applyTo(
    state: ProjectionState,
    songs: List<Song>,
    files: List<ImportedFile>
): CommandResult {
    when (this) {
        Command.Next -> state.next()
        Command.Previous -> state.previous()
        is Command.Goto -> state.goto(index)
        is Command.SetBackground -> state.setBackground(backgroundId)
        Command.Black -> state.setBlack(true)
        Command.Unblack -> state.setBlack(false)
        Command.ShowCover -> state.goto(0)
        Command.Chorus -> {
            val song = (state.content.value as? ProjectionContent.SongContent)?.song
            if (song != null) state.goto(Slides.chorusIndex(song))
        }
        is Command.SelectSong -> {
            val song = songs.firstOrNull { it.id == songId }
                ?: return CommandResult.SongMissing
            state.open(ProjectionContent.SongContent(song))
        }
        is Command.SelectFile -> {
            val file = files.firstOrNull { it.id == fileId }
                ?: return CommandResult.FileMissing
            val content = if (file.contentType == ContentType.IMAGE) {
                ProjectionContent.ImageContent(file)
            } else {
                ProjectionContent.DeckContent(file)
            }
            state.open(content)
        }
        Command.BackToList -> state.close()
    }
    return CommandResult.Applied
}