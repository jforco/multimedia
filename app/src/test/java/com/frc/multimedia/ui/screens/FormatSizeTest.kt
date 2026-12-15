package com.frc.multimedia.ui.screens

import com.frc.multimedia.util.formatSize
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatSizeTest {

    @Test
    fun `los bytes se muestran en bytes`() {
        assertEquals("512 B", formatSize(512))
    }

    @Test
    fun `los kilobytes se muestran en kilobytes`() {
        assertEquals("44 KB", formatSize(45_056))
    }

    @Test
    fun `los megabytes se muestran con un decimal`() {
        assertEquals("1.5 MB", formatSize(1_572_864))
    }
}
