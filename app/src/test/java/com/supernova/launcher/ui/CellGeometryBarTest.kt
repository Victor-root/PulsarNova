package com.supernova.launcher.ui

import com.supernova.launcher.ui.BottomChrome.BarSlot
import org.junit.Assert.assertEquals
import org.junit.Test

// A dock keeps its band under a search bar; the bar takes a band of its
// own. At density 1 a dp is a pixel.
class CellGeometryBarTest {

    private fun layout(slot: BarSlot?) = CellGeometry.layout(
        dockBoxPx = BOX,
        dockLabelsDp = 0f,
        s = BottomChrome.Spec(
            density = 1f, landscape = false, navInset = NAV, dockEnabled = true, dockOverlay = false,
            dockHeight = 80, dockIconInset = 6, slot = slot,
            arrowWanted = false, arrowHeight = 0, indicatorOn = false, pagePadding = 12
        )
    )

    private val bandTop = NAV + BOX + 16

    @Test
    fun aBarOverTheDockLeavesItsBandAndTheGridEndsABandOverTheDocks() {
        val none = layout(null)
        val above = layout(BarSlot.ABOVE_DOCK)
        assertEquals(none.dockBottom, above.dockBottom)
        assertEquals(bandTop + BottomChrome.BAR_BAND_DP, above.pagerBottom)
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

    private companion object {
        const val NAV = 48
        const val BOX = 100
    }
}
