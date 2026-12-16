package com.frc.multimedia.connection

/**
 * Empaquetado de las tramas del protocolo.
 *
 * Trama: 4 bytes de longitud (big-endian) + 1 byte de tipo + payload.
 */
object Frames {

    /** Cabecera de una trama con el tamaño del payload y el tipo. */
    fun header(payloadSize: Int, type: Int): ByteArray = byteArrayOf(
        (payloadSize ushr 24 and 0xFF).toByte(),
        (payloadSize ushr 16 and 0xFF).toByte(),
        (payloadSize ushr 8 and 0xFF).toByte(),
        (payloadSize and 0xFF).toByte(),
        (type and 0xFF).toByte()
    )

    /** Si la longitud anunciada en una cabecera es aceptable (0..[Protocol.MAX_FRAME]). */
    fun isValidLength(length: Int): Boolean = length in 0..Protocol.MAX_FRAME

    fun readInt(bytes: ByteArray, start: Int): Int {
        return ((bytes[start].toInt() and 0xFF) shl 24) or
            ((bytes[start + 1].toInt() and 0xFF) shl 16) or
            ((bytes[start + 2].toInt() and 0xFF) shl 8) or
            (bytes[start + 3].toInt() and 0xFF)
    }

    fun readLong(bytes: ByteArray, start: Int): Long {
        var value = 0L
        for (i in 0 until 8) {
            value = (value shl 8) or (bytes[start + i].toLong() and 0xFF)
        }
        return value
    }

    fun writeInt(bytes: ByteArray, start: Int, value: Int) {
        bytes[start] = (value ushr 24 and 0xFF).toByte()
        bytes[start + 1] = (value ushr 16 and 0xFF).toByte()
        bytes[start + 2] = (value ushr 8 and 0xFF).toByte()
        bytes[start + 3] = (value and 0xFF).toByte()
    }

    fun writeLong(bytes: ByteArray, start: Int, value: Long) {
        for (i in 0 until 8) {
            bytes[start + i] = (value ushr (56 - 8 * i) and 0xFF).toByte()
        }
    }

    /**
     * Trozo de archivo: longitud del identificador + identificador + offset
     * (8 bytes) + datos.
     */
    fun encodeChunk(transferId: String, offset: Long, data: ByteArray, length: Int): ByteArray {
        val idBytes = transferId.toByteArray()
        val out = ByteArray(4 + idBytes.size + 8 + length)
        writeInt(out, 0, idBytes.size)
        idBytes.copyInto(out, 4)
        writeLong(out, 4 + idBytes.size, offset)
        data.copyInto(out, 4 + idBytes.size + 8, 0, length)
        return out
    }

    /** Lee un trozo de archivo; devuelve null si el formato no es válido. */
    fun decodeChunk(payload: ByteArray): DecodedChunk? {
        if (payload.size < 12) return null
        val idLength = readInt(payload, 0)
        if (idLength !in 1..128 || idLength > payload.size - 12) return null
        val dataOffset = 12 + idLength
        if (payload.size - dataOffset !in 1..Protocol.CHUNK_SIZE) return null
        val offset = readLong(payload, 4 + idLength)
        if (offset < 0) return null
        val transferId = payload.copyOfRange(4, 4 + idLength).decodeToString()
        val data = payload.copyOfRange(dataOffset, payload.size)
        return DecodedChunk(transferId, offset, data)
    }

    data class DecodedChunk(
        val transferId: String,
        val offset: Long,
        val data: ByteArray
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is DecodedChunk) return false
            return transferId == other.transferId && offset == other.offset &&
                data.contentEquals(other.data)
        }

        override fun hashCode(): Int {
            var result = transferId.hashCode()
            result = 31 * result + offset.hashCode()
            result = 31 * result + data.contentHashCode()
            return result
        }
    }
}
