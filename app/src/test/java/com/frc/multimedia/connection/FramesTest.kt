package com.frc.multimedia.connection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FramesTest {

    @Test
    fun `la cabecera lleva la longitud y el tipo`() {
        val header = Frames.header(300, Protocol.TYPE_STATE)
        assertEquals(5, header.size)
        assertEquals(300, Frames.readInt(header, 0))
        assertEquals(Protocol.TYPE_STATE, header[4].toInt())
    }

    @Test
    fun `solo se aceptan longitudes entre cero y el maximo de trama`() {
        assertTrue(Frames.isValidLength(0))
        assertTrue(Frames.isValidLength(Protocol.CHUNK_SIZE + 1024))
        assertTrue(Frames.isValidLength(Protocol.MAX_FRAME))
        assertTrue(!Frames.isValidLength(Protocol.MAX_FRAME + 1))
        assertTrue(!Frames.isValidLength(-1))
        assertTrue(!Frames.isValidLength(Int.MAX_VALUE))
    }

    @Test
    fun `un trozo de archivo cabe en una trama con holgura`() {
        val data = ByteArray(Protocol.CHUNK_SIZE)
        val encoded = Frames.encodeChunk("x".repeat(128), 0L, data, data.size)
        assertTrue(encoded.size < Protocol.MAX_FRAME / 8)
    }

    @Test
    fun `los enteros y largos se escriben y se leen igual`() {
        val bytes = ByteArray(16)
        Frames.writeInt(bytes, 0, 123456)
        Frames.writeLong(bytes, 4, 9876543210L)
        assertEquals(123456, Frames.readInt(bytes, 0))
        assertEquals(9876543210L, Frames.readLong(bytes, 4))
    }

    @Test
    fun `un trozo conserva identificador offset y datos`() {
        val data = ByteArray(1000) { (it % 251).toByte() }
        val encoded = Frames.encodeChunk("transfer-1", 4096L, data, data.size)
        val decoded = Frames.decodeChunk(encoded)
        assertEquals("transfer-1", decoded?.transferId)
        assertEquals(4096L, decoded?.offset)
        assertTrue(decoded?.data?.contentEquals(data) == true)
    }

    @Test
    fun `un trozo mal formado se descarta`() {
        assertNull(Frames.decodeChunk(ByteArray(4)))
        assertNull(Frames.decodeChunk(ByteArray(20)))
        val overflow = ByteArray(12)
        Frames.writeInt(overflow, 0, Int.MAX_VALUE)
        assertNull(Frames.decodeChunk(overflow))
        assertNull(Frames.decodeChunk(Frames.encodeChunk("transfer-1", -1, byteArrayOf(1), 1)))
    }
}
