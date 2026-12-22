package com.supernova.launcher.ui

import com.supernova.launcher.ui.BottomChrome.BarSlot
import org.junit.Assert.assertEquals
import org.junit.Test

// At density 1, on a phone with a camera 50 deep at the far edge and a dock
// whose band is 100 in portrait.
class SideChromeTest {

    private fun layout(slot: BarSlot? = null, dockBand: Int? = 100, overlay: Boolean = false) =
        SideChrome.layout(SideChrome.Spec(1f, nearInset = 0, farInset = 50, dockBand, overlay, slot))

    @Test
    fun theGridEndsAtTheDocksColumn() {
        val chrome = layout()
        assertEquals(24 + 100 + 17, chrome.dockWidth)
        assertEquals(chrome.dockWidth, chrome.gridNear)
        assertEquals(50 + 24, chrome.gridFar)
    }

    @Test
    fun aBarOverTheDockStandsBetweenItAndTheGrid() {
        val chrome = layout(BarSlot.ABOVE_DOCK)
        assertEquals(0, chrome.dockNear)
        assertEquals(chrome.dockWidth + 23, chrome.barMargin)
        assertEquals(chrome.dockWidth + 90, chrome.gridNear)
    }

    @Test
    fun aBarUnderTheDockPushesItIn() {
        val chrome = layout(BarSlot.BELOW_DOCK)
        assertEquals(90, chrome.dockNear)
        assertEquals(39, chrome.barMargin)
        assertEquals(chrome.dockWidth + 90, chrome.plateWidth)
    }

    @Test
    fun aTopBarStandsAtTheFarEdge() {
        val chrome = layout(BarSlot.TOP)
        assertEquals(50 + 23, chrome.barMargin)
        assertEquals(50 + 24 + 56, chrome.gridFar)
        assertEquals(chrome.dockWidth, chrome.gridNear)
    }

    @Test
    fun noDockOrOneOverTheGridLeavesItTheRoom() {
        assertEquals(24, layout(dockBand = null).gridNear)
        assertEquals(24, layout(overlay = true).gridNear)
        assertEquals(50, layout(overlay = true).gridFar)
    }
}
