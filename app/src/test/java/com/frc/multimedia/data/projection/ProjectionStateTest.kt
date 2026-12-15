package com.frc.multimedia.data.projection

import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.IdleMode
import com.frc.multimedia.core.model.ProjectionContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectionStateTest {
    private val pdf = ProjectionContent.DeckContent(ImportedFile("pdf", "Prueba.pdf", "PDF", "", slideCount = 3))

    @Test
    fun `la navegacion conserva la pantalla negra`() {
        val state = ProjectionState()
        state.open(pdf)
        state.setBlack(true)
        state.next()
        assertEquals(1, state.slideIndex.value)
        assertTrue(state.black.value)
        state.previous()
        state.goto(2)
        assertEquals(2, state.slideIndex.value)
        assertTrue(state.black.value)
        state.open(pdf)
        assertTrue(state.black.value)
        state.setBlack(false)
        assertFalse(state.black.value)
    }

    @Test
    fun `solo permite indices que existen`() {
        val state = ProjectionState()
        state.open(pdf, 99)
        state.goto(-1)
        state.next()
        assertEquals(2, state.slideIndex.value)
        state.close()
        state.goto(1)
        assertEquals(0, state.slideIndex.value)
    }

    @Test
    fun `cerrar una proyeccion en negro restablece la sesion y conserva el reposo`() {
        val state = ProjectionState()
        state.setIdleMode(IdleMode.OFF)
        state.open(pdf, 2)
        state.setBlack(true)

        state.close()
        state.close()

        assertNull(state.content.value)
        assertEquals(0, state.slideIndex.value)
        assertFalse(state.black.value)
        assertEquals(IdleMode.OFF, state.idleMode.value)
    }
}
