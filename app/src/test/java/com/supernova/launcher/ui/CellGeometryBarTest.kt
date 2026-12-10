package com.supernova.launcher.ui

import com.supernova.launcher.ui.BottomChrome.BarSlot
import org.junit.Assert.assertEquals
import org.junit.Test

// A bare dock keeps its band under a search bar; the bar takes a band of its
// own. At density 1 a dp is a pixel.
class CellGeometryBarTest {

    private fun layout(slot: BarSlot?) = CellGeometry.layout(
        dockBoxPx = BOX,
        dockLabels = false,
        s = BottomChrome.Spec(
            density = 1f, landscape = false, navInset = NAV, dockEnabled = true, dockOverlay = false,
            dockBehindNav = false, dockFullBleed = false, dockHeight = 80, dockIconInset = 6, dockBare = true,
            slot = slot, arrowWanted = false, arrowHeight = 0, indicatorOn = false, pagePadding = 12
        )
    )

    private val bandTop = NAV + BOX + 16

    @Test
    fun aBarOverTheDockLeavesItsBandAndTheGridEnds83OverTheDocksBand() {
        val none = layout(null)
        val above = layout(BarSlot.ABOVE_DOCK)
        assertEquals(none.dockBottom, above.dockBottom)
        assertEquals(bandTop + 83, above.pagerBottom)
        assertEquals(bandTop + 23, above.barBottom)
    }

    @Test
    fun aDockUnderItsBarRisesByTheBand() {
        val none = layout(null)
        val below = layout(BarSlot.BELOW_DOCK)
        assertEquals(none.dockBottom + BottomChrome.BAR_BAND_DP, below.dockBottom)
        assertEquals(layout(BarSlot.ABOVE_DOCK).pagerBottom, below.pagerBottom)
    }

    @Test
    fun aBarOnTopLetsTheGridRun5LowerThanTheBandStarts() {
        assertEquals(bandTop - 5, layout(BarSlot.TOP).pagerBottom)
    }

    @Test
    fun theGridStarts7LowerWithABarAtTheBottomOnly() {
        assertEquals(7, BottomChrome.gridTopOffset(BarSlot.ABOVE_DOCK, landscape = false, density = 1f))
        assertEquals(7, BottomChrome.gridTopOffset(BarSlot.BELOW_DOCK, landscape = false, density = 1f))
        assertEquals(0, BottomChrome.gridTopOffset(BarSlot.TOP, landscape = false, density = 1f))
        assertEquals(0, BottomChrome.gridTopOffset(null, landscape = false, density = 1f))
        assertEquals(0, BottomChrome.gridTopOffset(BarSlot.BELOW_DOCK, landscape = true, density = 1f))
    }

    private companion object {
        const val NAV = 48
        const val BOX = 100
    }
}
