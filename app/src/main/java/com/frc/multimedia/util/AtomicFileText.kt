package com.frc.multimedia.util

import android.util.AtomicFile
import java.io.FileNotFoundException

internal fun AtomicFile.readTextOrNull(): String? = try {
    openRead().bufferedReader().use { it.readText() }
} catch (e: FileNotFoundException) {
    if (baseFile.exists()) throw e
    null
}

internal fun AtomicFile.writeText(text: String) {
    val stream = startWrite()
    try {
        stream.write(text.toByteArray(Charsets.UTF_8))
        finishWrite(stream)
    } catch (e: Exception) {
        failWrite(stream)
        throw e
    }
}
