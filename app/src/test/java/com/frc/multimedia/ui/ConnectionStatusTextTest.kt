package com.frc.multimedia.ui

import com.frc.multimedia.core.model.ConnectionState
import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectionStatusTextTest {

    @Test
    fun `HOME conectado muestra remoto`() {
        val text = connectionStatusText(
            StatusSurface.HOME, false, false,
            ConnectionState.CONNECTED, "iPhone Juan", true
        )
        assertEquals("Remoto conectado: iPhone Juan", text)
    }

    @Test
    fun `HOME conectando`() {
        val text = connectionStatusText(
            StatusSurface.HOME, false, false,
            ConnectionState.CONNECTING, "iPhone", true
        )
        assertEquals("Sin remoto conectado", text)
    }

    @Test
    fun `HOME desconectado`() {
        val text = connectionStatusText(
            StatusSurface.HOME, false, false,
            ConnectionState.DISCONNECTED, null, true
        )
        assertEquals("Control local disponible", text)
    }

    @Test
    fun `HOME error`() {
        val text = connectionStatusText(
            StatusSurface.HOME, false, false,
            ConnectionState.ERROR, "X", true
        )
        assertEquals("Control local disponible", text)
    }

    @Test
    fun `CONTROL simulacion`() {
        val text = connectionStatusText(
            StatusSurface.CONTROL, false, true,
            ConnectionState.DISCONNECTED, null, true
        )
        assertEquals("Simulaci\u00f3n local", text)
    }

    @Test
    fun `CONTROL local sin proyector`() {
        val text = connectionStatusText(
            StatusSurface.CONTROL, false, false,
            ConnectionState.DISCONNECTED, null, false
        )
        assertEquals("Proyector desconectado", text)
    }

    @Test
    fun `CONTROL remoto conectado`() {
        val text = connectionStatusText(
            StatusSurface.CONTROL, true, false,
            ConnectionState.CONNECTED, "S20 FE", true
        )
        assertEquals("Conectado al presentador", text)
    }

    @Test
    fun `CONTROL remoto conectando`() {
        val text = connectionStatusText(
            StatusSurface.CONTROL, true, false,
            ConnectionState.CONNECTING, "S20 FE", true
        )
        assertEquals("Conectando\u2026", text)
    }

    @Test
    fun `CONTROL remoto sin conexion`() {
        val text = connectionStatusText(
            StatusSurface.CONTROL, true, false,
            ConnectionState.ERROR, "S20 FE", true
        )
        assertEquals("Sin conexi\u00f3n", text)
    }

    @Test
    fun `CONTROL presentador con remoto`() {
        val text = connectionStatusText(
            StatusSurface.CONTROL, false, false,
            ConnectionState.CONNECTED, "iPhone Ana", true
        )
        assertEquals("Remoto: iPhone Ana", text)
    }

    @Test
    fun `CONTROL presentador conectando`() {
        val text = connectionStatusText(
            StatusSurface.CONTROL, false, false,
            ConnectionState.CONNECTING, "iPhone Ana", true
        )
        assertEquals("Sin remoto conectado", text)
    }

    @Test
    fun `CONTROL presentador sin remoto`() {
        val text = connectionStatusText(
            StatusSurface.CONTROL, false, false,
            ConnectionState.DISCONNECTED, null, true
        )
        assertEquals("Control local disponible", text)
    }
}