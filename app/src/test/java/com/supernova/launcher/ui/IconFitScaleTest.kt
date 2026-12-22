package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

// A home screen icon and its label shrink together into a cell too small for
// them, as measured on the reference: a 187px box over two 13sp lines (87px),
// on grids of 6 to 12 rows and 5 to 10 columns.
class IconFitScaleTest {

    private val box = 187
    private val label = 87

    // What the reference draws, as a share of the full size.
    private fun assertShare(share: Float, cellW: Int, cellH: Int) =
        assertEquals(share, fittedIconPx(cellW, cellH, box, label) / box.toFloat(), 0.015f)

    @Test
    fun aRoomyCellKeepsTheIconsOwnSize() {
        assertEquals(box, fittedIconPx(216, 307, box, label))
        // Wide page margins: the icon still keeps its size.
        assertEquals(box, fittedIconPx(196, 299, box, label))
    }

    @Test
    fun shortRowsShrinkIconAndLabel() {
        assertShare(0.965f, 216, 263)
        assertShare(0.841f, 216, 230)
        assertShare(0.747f, 216, 205)
        assertShare(0.676f, 216, 184)
        assertShare(0.559f, 216, 153)
    }

    @Test
    fun narrowColumnsShrinkIconAndLabel() {
        assertShare(0.953f, 180, 307)
        assertShare(0.812f, 154, 307)
        assertShare(0.712f, 135, 307)
        assertShare(0.571f, 108, 307)
    }

    @Test
    fun withoutLabelsAShortRowHoldsTheIcon() = assertEquals(box, fittedIconPx(216, 205, box, 0))

    @Test
    fun noSizeYetLeavesTheIconAlone() {
        assertEquals(box, fittedIconPx(0, 0, box, label))
        assertEquals(0, fittedIconPx(90, 120, 0, label))
    }
}
