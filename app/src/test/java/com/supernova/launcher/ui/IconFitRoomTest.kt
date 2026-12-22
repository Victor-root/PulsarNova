package com.supernova.launcher.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// When Settings' Icon size note says icons are held to their cells.
class IconFitRoomTest {

    @Test
    fun aDesktopCellTooSmallForIconAndLabelHoldsThemBack() {
        assertFalse(IconFitRoom.desktopFitted(216, 280, 135, 88))
        assertTrue(IconFitRoom.desktopFitted(180, 200, 135, 88))
        assertFalse(IconFitRoom.desktopFitted(180, 200, 135, 0))
        assertTrue(IconFitRoom.desktopFitted(120, 420, 135, 0))
    }

    @Test
    fun drawerRowsShorterThanTheIcon() {
        // 7 columns of 154px hold a 120px icon; a 100px row does not.
        assertTrue(IconFitRoom.drawerFitted(154, 11, 100, 120))
        assertFalse(IconFitRoom.drawerFitted(154, 11, 0, 120))
        assertFalse(IconFitRoom.drawerFitted(154, 11, 168, 120))
    }

    @Test
    fun drawerTileNarrowerThanTheIcon() {
        assertTrue(IconFitRoom.drawerFitted(154, 11, 0, 160))
        assertFalse(IconFitRoom.drawerFitted(0, 11, 0, 160))
    }
}
