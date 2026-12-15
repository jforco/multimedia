package com.frc.multimedia.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PptxPreviewModeTest {

    @Test
    fun `la vista previa empieza en el visor local`() = runTest {
        val mode = PptxPreviewMode(this)
        assertEquals(PptxPreviewState.VIEWER, mode.state.value)
    }

    @Test
    fun `con la ventana capturando entra en modo captura`() = runTest {
        val mode = PptxPreviewMode(this)
        mode.update(true, "deck#0")
        assertEquals(PptxPreviewState.CAPTURE, mode.state.value)
    }

    @Test
    fun `sin captura en 4 s vuelve al visor local`() = runTest {
        val mode = PptxPreviewMode(this)
        mode.update(true, "deck#0")

        advanceTimeBy(3_999)
        runCurrent()
        assertEquals(PptxPreviewState.CAPTURE, mode.state.value)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(PptxPreviewState.VIEWER, mode.state.value)
    }

    @Test
    fun `la captura confirmada cancela el temporizador`() = runTest {
        val mode = PptxPreviewMode(this)
        mode.update(true, "deck#0")
        mode.captureReady("deck#0")

        advanceUntilIdle()
        assertEquals(PptxPreviewState.CAPTURE, mode.state.value)
    }

    @Test
    fun `una captura de otra diapositiva no cancela el temporizador`() = runTest {
        val mode = PptxPreviewMode(this)
        mode.update(true, "deck#0")
        mode.captureReady("otro#7")

        advanceUntilIdle()
        assertEquals(PptxPreviewState.VIEWER, mode.state.value)
    }

    @Test
    fun `una captura tardia no revierte el visor local ya elegido`() = runTest {
        val mode = PptxPreviewMode(this)
        mode.update(true, "deck#0")
        advanceUntilIdle()
        assertEquals(PptxPreviewState.VIEWER, mode.state.value)

        mode.captureReady("deck#0")
        assertEquals(PptxPreviewState.VIEWER, mode.state.value)
    }

    @Test
    fun `al cambiar de diapositiva se reintenta la captura`() = runTest {
        val mode = PptxPreviewMode(this)
        mode.update(true, "deck#0")
        advanceUntilIdle()
        assertEquals(PptxPreviewState.VIEWER, mode.state.value)

        mode.update(true, "deck#1")
        assertEquals(PptxPreviewState.CAPTURE, mode.state.value)
        mode.captureReady("deck#1")
        advanceUntilIdle()
        assertEquals(PptxPreviewState.CAPTURE, mode.state.value)
    }

    @Test
    fun `sin ventana se vuelve al visor local y se cancela el temporizador`() = runTest {
        val mode = PptxPreviewMode(this)
        mode.update(true, "deck#0")
        mode.update(false, "deck#0")
        assertEquals(PptxPreviewState.VIEWER, mode.state.value)

        advanceUntilIdle()
        assertEquals(PptxPreviewState.VIEWER, mode.state.value)
    }

    @Test
    fun `sin contenido no se entra en captura`() = runTest {
        val mode = PptxPreviewMode(this)
        mode.update(true, null)
        assertEquals(PptxPreviewState.VIEWER, mode.state.value)
    }
}
