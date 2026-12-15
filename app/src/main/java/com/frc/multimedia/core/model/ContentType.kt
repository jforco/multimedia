package com.frc.multimedia.core.model

/**
 * Tipos de contenido que la app puede proyectar.
 *
 * [wire] es el valor que viaja por el protocolo y se guarda en el índice. Se
 * mantiene como texto para no romper los archivos ya guardados ni la
 * compatibilidad con versiones anteriores.
 */
enum class ContentType(val wire: String, val mime: String) {
    PDF("PDF", "application/pdf"),
    PPTX("PPTX", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
    IMAGE("IMAGE", "image/*");

    companion object {
        fun fromWire(value: String?): ContentType? =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) }

        /**
         * Deduce el tipo por MIME y, si el proveedor no lo informa, por la
         * extensión del nombre. Devuelve null si no es un formato soportado.
         */
        fun fromMime(mime: String?, fileName: String? = null): ContentType? {
            val normalized = mime?.lowercase()
            return when {
                normalized == PDF.mime -> PDF
                normalized == PPTX.mime -> PPTX
                normalized?.startsWith("image/") == true -> IMAGE
                fileName?.endsWith(".pdf", ignoreCase = true) == true -> PDF
                fileName?.endsWith(".pptx", ignoreCase = true) == true -> PPTX
                else -> null
            }
        }
    }
}
