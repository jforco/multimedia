package com.frc.multimedia.connection

import com.frc.multimedia.core.model.Command
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.Song
import kotlinx.serialization.Serializable

@Serializable
data class HelloMessage(
    val appVersion: Int = Protocol.VERSION,
    val deviceName: String = ""
)

/** Estado de proyección que el presentador envía al remoto. */
@Serializable
data class StateMessage(
    val contentType: String, // SONG | PPTX | PDF | IMAGE
    val contentId: String,
    val title: String,
    val slideIndex: Int,
    val slideCount: Int,
    val backgroundId: String,
    val black: Boolean,
    val song: Song? = null,
    val file: ImportedFile? = null,
    val textScale: Float = 1f
)

@Serializable
data class CommandMessage(
    val command: String,
    val arg: String? = null
)

/** Convierte el mensaje del cable en el comando tipado (null si no es válido). */
fun CommandMessage.toCommand(): Command? = Command.fromWire(command, arg)

@Serializable
data class FileOfferMessage(
    val transferId: String,
    val name: String,
    val type: String,
    val size: Long,
    val slideCount: Int,
    /** SHA-256 del contenido: permite al presentador detectar que ya lo tiene. */
    val hash: String = ""
)

/** Respuesta del presentador a la oferta de archivo. */
@Serializable
data class FileReadyMessage(
    val transferId: String,
    /** false = el presentador ya tenía ese archivo y no hay que enviarlo. */
    val ready: Boolean,
    val fileId: String? = null
)

@Serializable
data class FileAckMessage(
    val transferId: String,
    val offset: Long
)

@Serializable
data class FileEndMessage(val transferId: String)

@Serializable
data class FileDoneMessage(
    val transferId: String,
    val success: Boolean,
    val fileId: String? = null,
    val error: String? = null
)

/** Miniatura JPEG (base64) de una diapositiva; solo se envía del presentador al remoto. */
@Serializable
data class ThumbMessage(
    val contentId: String,
    val slideIndex: Int,
    val data: String
)
