package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DockBgStyleTest {

    // A dock saved with a removed or radius-told style keeps a background.
    @Test
    fun removedStylesReadAsOn() {
        listOf("PILL", "pill", "ROUNDED", "SQUARE").forEach { assertEquals(DockBgStyle.ON, DockBgStyle.fromName(it)) }
    }

    @Test
    fun unknownStillFallsBackToNone() {
        assertEquals(DockBgStyle.NONE, DockBgStyle.fromName("SPARKLY"))
    }
}
