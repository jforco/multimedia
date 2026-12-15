package com.frc.multimedia.util

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** SHA-256 en minúsculas, como lo espera el protocolo y el índice. */
fun sha256(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val read = input.read(buffer)
        if (read <= 0) break
        digest.update(buffer, 0, read)
    }
    return digest.digest().toHex()
}

/** SHA-256 de un archivo; null si no se puede leer. */
fun sha256(file: File): String? = try {
    file.inputStream().use { sha256(it) }
} catch (e: Exception) {
    null
}

/** Convierte bytes a hexadecimal en minúsculas. */
fun ByteArray.toHex(): String {
    val hex = StringBuilder(size * 2)
    for (byte in this) {
        val value = byte.toInt() and 0xFF
        hex.append(HEX[value ushr 4])
        hex.append(HEX[value and 0x0F])
    }
    return hex.toString()
}

private const val HEX = "0123456789abcdef"
