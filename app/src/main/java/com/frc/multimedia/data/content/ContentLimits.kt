package com.frc.multimedia.data.content

import java.io.File
import java.io.IOException

/**
 * Límites de los archivos importados (PPTX, PDF e imágenes).
 *
 * Valen tanto para importar desde el teléfono como para recibir un archivo del
 * remoto por Bluetooth: sin ellos, un archivo enorme (o un remoto defectuoso)
 * podría llenar el almacenamiento del presentador.
 */
object ContentLimits {
    /** Tamaño máximo de un archivo. Una presentación normal pesa bastante menos. */
    const val MAX_FILE_BYTES = 150L * 1024 * 1024

    /** Espacio libre que siempre se deja al sistema. */
    const val FREE_SPACE_RESERVE = 100L * 1024 * 1024

    private const val MB = 1024L * 1024

    val tooLargeMessage: String
        get() = "El archivo es demasiado grande (máximo ${MAX_FILE_BYTES / MB} MB)."

    const val noSpaceMessage = "No hay espacio suficiente en el teléfono."

    /** Si [dir] tiene sitio para [bytes] más la reserva. */
    fun hasRoomFor(dir: File, bytes: Long): Boolean = dir.usableSpace - bytes >= FREE_SPACE_RESERVE

    /** Mensaje de rechazo para un archivo de [size] bytes, o null si se admite. */
    fun rejectionFor(size: Long, storageDir: File, copies: Int = 1): String? = when {
        size > MAX_FILE_BYTES -> tooLargeMessage
        !hasRoomFor(storageDir, size * copies) -> noSpaceMessage
        else -> null
    }
}

/** Un archivo se rechaza por tamaño o por falta de espacio (el mensaje es para el usuario). */
class ContentRejectedException(message: String) : IOException(message)
