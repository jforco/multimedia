package com.frc.multimedia.connection

/**
 * Protocolo de comunicación entre el presentador y el control remoto.
 * Trama: 4 bytes de longitud (big-endian) + 1 byte de tipo + payload.
 */
object Protocol {
    const val VERSION = 1
    const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"

    const val TYPE_HELLO = 1
    const val TYPE_STATE = 2
    const val TYPE_CMD = 3
    const val TYPE_FILE_OFFER = 4
    const val TYPE_FILE_CHUNK = 5
    const val TYPE_FILE_ACK = 6
    const val TYPE_FILE_END = 7
    const val TYPE_FILE_DONE = 8
    const val TYPE_THUMB = 9
    const val TYPE_PING = 10
    const val TYPE_PONG = 11
    const val TYPE_ERROR = 12
    const val TYPE_FILE_ABORT = 13
    const val TYPE_FILE_READY = 14

    const val HEADER = 5
    const val CHUNK_SIZE = 64 * 1024

    /**
     * Payload máximo de una trama. Lo más grande que se envía es un trozo de
     * archivo (64 KiB + cabecera) o una miniatura JPEG en Base64 (decenas de
     * KiB); 1 MiB deja mucho margen y evita reservar memoria por una cabecera
     * falsa o dañada.
     */
    const val MAX_FRAME = 1024 * 1024

    /** Datos en vuelo por transferencia (rendimiento sobre Bluetooth). */
    const val WINDOW_BYTES = 4 * CHUNK_SIZE
}
