package com.frc.multimedia.core.model

import kotlinx.serialization.Serializable

/** Archivo importado por el usuario (PPTX, PDF o imagen). */
@Serializable
data class ImportedFile(
    val id: String,
    val name: String,
    val type: String, // PPTX | PDF | IMAGE
    val path: String,
    val addedAt: Long = 0L,
    val slideCount: Int = 0,
    val size: Long = 0L,
    /** SHA-256 del contenido: identifica el archivo aunque se renombre o se copie. */
    val hash: String = ""
) {
    /** Tipo deducido del valor guardado; null si el índice trae uno desconocido. */
    val contentType: ContentType?
        get() = ContentType.fromWire(type)
}
