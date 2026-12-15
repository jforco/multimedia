package com.frc.multimedia.data.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ContentLimitsTest {

    private val dir = File(requireNotNull(System.getProperty("java.io.tmpdir")))

    @Test
    fun admiteUnArchivoPequenoSiHaySitio() {
        assertNull(ContentLimits.rejectionFor(1024, dir))
    }

    @Test
    fun rechazaUnArchivoMayorQueElMaximo() {
        assertEquals(
            ContentLimits.tooLargeMessage,
            ContentLimits.rejectionFor(ContentLimits.MAX_FILE_BYTES + 1, dir)
        )
    }

    @Test
    fun admiteJustoElMaximoSiHaySitio() {
        val message = ContentLimits.rejectionFor(ContentLimits.MAX_FILE_BYTES, dir)
        // Depende del disco del equipo: solo puede ser «admitido» o «sin espacio».
        assertTrue(message == null || message == ContentLimits.noSpaceMessage)
    }

    @Test
    fun rechazaSiNoQuedaEspacioParaLasCopias() {
        // Un archivo que cabe en el máximo, pero con copias imposibles de alojar.
        assertEquals(
            ContentLimits.noSpaceMessage,
            ContentLimits.rejectionFor(ContentLimits.MAX_FILE_BYTES, dir, copies = 10_000_000)
        )
    }

    @Test
    fun hasRoomForTieneEnCuentaLaReserva() {
        assertTrue(ContentLimits.hasRoomFor(dir, 0) || dir.usableSpace < ContentLimits.FREE_SPACE_RESERVE)
        assertFalse(ContentLimits.hasRoomFor(dir, dir.usableSpace))
    }

    @Test
    fun elMensajeDeTamanoIndicaElMaximoEnMegabytes() {
        assertTrue(ContentLimits.tooLargeMessage.contains("150 MB"))
    }
}
