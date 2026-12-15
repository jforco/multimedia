package com.frc.multimedia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets

class HashingTest {

    @Test
    fun `sha256 de string conocido`() {
        val input = "abc".toByteArray(StandardCharsets.UTF_8)
        val hash = sha256(ByteArrayInputStream(input))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hash)
    }

    @Test
    fun `sha256 de archivo coincide con stream`() {
        val temp = File.createTempFile("test", ".txt")
        temp.writeText("abc")
        try {
            val fileHash = sha256(temp)
            val streamHash = sha256(ByteArrayInputStream("abc".toByteArray(StandardCharsets.UTF_8)))
            assertEquals(fileHash, streamHash)
            assertNotNull(fileHash)
        } finally {
            temp.delete()
        }
    }

    @Test
    fun `toHex funciona`() {
        val bytes = byteArrayOf(0xde.toByte(), 0xad.toByte(), 0xbe.toByte(), 0xef.toByte())
        assertEquals("deadbeef", bytes.toHex())
    }

    @Test
    fun `sha256 archivo inexistente devuelve null`() {
        val file = File("/no/existe/archivo.txt")
        assertEquals(null, sha256(file))
    }
}