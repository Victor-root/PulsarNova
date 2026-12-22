package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Zoom and Fade start and end clean, both ways, and match the pace measured
// on the way.
class DrawerInPlaceCurveTest {

    @Test
    fun restStatesAreClean() {
        for (leaving in listOf(false, true)) {
            for (zoom in listOf(false, true)) {
                assertEquals(0f, DrawerInPlaceCurve.contentAlpha(0f, leaving, zoom), 0f)
                assertEquals(1f, DrawerInPlaceCurve.contentAlpha(1f, leaving, zoom), 1e-6f)
            }
            assertEquals(0f, DrawerInPlaceCurve.backgroundAlpha(0f, leaving), 0f)
            assertEquals(1f, DrawerInPlaceCurve.backgroundAlpha(1f, leaving), 1e-6f)
            assertEquals(1f, DrawerInPlaceCurve.scale(1f, leaving), 0f)
        }
        assertEquals(1f, DrawerInPlaceCurve.homeAlpha(0f), 0f)
        assertEquals(0f, DrawerInPlaceCurve.homeAlpha(1f), 0f)
    }

    @Test
    fun halfWayTheDesktopIsGoneAndTheBackgroundDependsOnTheWay() {
        assertTrue(DrawerInPlaceCurve.homeAlpha(0.5f) < 0.05f)
        assertEquals(0.17f, DrawerInPlaceCurve.backgroundAlpha(0.5f, leaving = false), 0.02f)
        assertEquals(0.95f, DrawerInPlaceCurve.backgroundAlpha(0.5f, leaving = true), 0.02f)
        assertEquals(1.07f, DrawerInPlaceCurve.scale(0.5f, leaving = false), 0.02f)
        assertEquals(2.44f, DrawerInPlaceCurve.scale(0.5f, leaving = true), 0.03f)
    }
}
