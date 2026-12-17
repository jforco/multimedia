package com.frc.multimedia.connection

import android.bluetooth.BluetoothSocket
import java.io.InputStream
import java.io.OutputStream

/**
 * Enlace de datos entre presentador y remoto.
 *
 * La implementación real usa RFCOMM por Bluetooth; la de bucle local (TCP en
 * localhost) permite verificar el protocolo completo en un solo teléfono.
 */
interface Link {
    val input: InputStream
    val output: OutputStream
    val peerName: String?

    /** Dirección Bluetooth del otro teléfono (nula en el bucle local). */
    val peerAddress: String? get() = null

    fun close()
}

class BluetoothLink(private val socket: BluetoothSocket) : Link {
    override val input: InputStream get() = socket.inputStream
    override val output: OutputStream get() = socket.outputStream
    override val peerName: String?
        get() = try { socket.remoteDevice?.name } catch (_: SecurityException) { null }
    override val peerAddress: String?
        get() = try { socket.remoteDevice?.address } catch (_: SecurityException) { null }
    override fun close() {
        runCatching { socket.close() }
    }
}
