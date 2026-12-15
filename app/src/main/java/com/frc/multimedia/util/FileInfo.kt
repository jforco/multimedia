package com.frc.multimedia.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.frc.multimedia.core.model.ContentType

/** Nombre y tipo deducidos de un URI del selector de archivos. */
data class ResolvedFile(val name: String, val type: ContentType)

object FileInfo {
    /** Tipos que se pueden elegir al importar (el orden lo decide el selector). */
    val pickerMimes: Array<String> = arrayOf(
        ContentType.IMAGE.mime,
        ContentType.PDF.mime,
        ContentType.PPTX.mime
    )

    /** Devuelve el nombre de archivo y el tipo (PPTX, PDF o imagen). */
    fun resolve(context: Context, uri: Uri): ResolvedFile {
        var name = "archivo"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0) name = cursor.getString(nameIndex) ?: name
            }
        }
        val mimeType = context.contentResolver.getType(uri)
        // Igual que antes: si el proveedor no informa nada útil, se intenta
        // como imagen y la validación de importación decide si sirve.
        val type = ContentType.fromMime(mimeType, name) ?: ContentType.IMAGE
        return ResolvedFile(name, type)
    }
}
