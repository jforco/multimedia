package com.frc.multimedia.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContentTypeTest {

    @Test
    fun `fromWire por nombre exacto`() {
        assertEquals(ContentType.PDF, ContentType.fromWire("PDF")!!)
        assertEquals(ContentType.PPTX, ContentType.fromWire("PPTX")!!)
        assertEquals(ContentType.IMAGE, ContentType.fromWire("IMAGE")!!)
    }

    @Test
    fun `fromWire ignora mayusculas`() {
        assertEquals(ContentType.PDF, ContentType.fromWire("pdf")!!)
        assertEquals(ContentType.PPTX, ContentType.fromWire("pptx")!!)
        assertEquals(ContentType.IMAGE, ContentType.fromWire("image")!!)
    }

    @Test
    fun `fromWire desconocido devuelve null`() {
        assertNull(ContentType.fromWire("TXT"))
        assertNull(ContentType.fromWire(""))
        assertNull(ContentType.fromWire(null))
    }

    @Test
    fun `fromMime por MIME`() {
        assertEquals(ContentType.PDF, ContentType.fromMime("application/pdf")!!)
        assertEquals(ContentType.PPTX, ContentType.fromMime("application/vnd.openxmlformats-officedocument.presentationml.presentation")!!)
        assertEquals(ContentType.IMAGE, ContentType.fromMime("image/jpeg")!!)
        assertEquals(ContentType.IMAGE, ContentType.fromMime("image/png")!!)
        assertEquals(ContentType.IMAGE, ContentType.fromMime("image/*")!!)
    }

    @Test
    fun `fromMime por extension`() {
        assertEquals(ContentType.PDF, ContentType.fromMime(null, "cancion.PDF")!!)
        assertEquals(ContentType.PPTX, ContentType.fromMime(null, "diapositivas.pptx")!!)
        assertNull(ContentType.fromMime(null, "texto.txt"))
    }

    @Test
    fun `wire y mime son los esperados`() {
        assertEquals("PDF", ContentType.PDF.wire)
        assertEquals("application/pdf", ContentType.PDF.mime)
        assertEquals("PPTX", ContentType.PPTX.wire)
        assertEquals("application/vnd.openxmlformats-officedocument.presentationml.presentation", ContentType.PPTX.mime)
        assertEquals("IMAGE", ContentType.IMAGE.wire)
        assertEquals("image/*", ContentType.IMAGE.mime)
    }
}