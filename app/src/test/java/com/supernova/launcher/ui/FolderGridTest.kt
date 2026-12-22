package com.supernova.launcher.ui

import com.supernova.launcher.ui.FolderGrid.Limits
import org.junit.Assert.assertEquals
import org.junit.Test

// The grids measured beside the launcher this one copies, on a 1080 x 2374
// screen: 960 px for the columns, 1843 for the rows.
class FolderGridTest {

    private fun limits(cellWidth: Int, cellHeight: Int) = Limits.within(960, 1843, cellWidth, cellHeight)

    @Test
    fun aPageIsNeverMuchLongerThanWide() {
        assertEquals(Limits(4, 5), limits(240, 354))
        assertEquals(Limits(4, 6), limits(240, 300))
        assertEquals(Limits(6, 7), limits(160, 238))
        assertEquals(Limits(3, 4), limits(318, 396))
        assertEquals(Limits(8, 12), limits(120, 120))
    }

    @Test
    fun norMuchWiderThanLong() {
        assertEquals(Limits(3, 2), Limits.within(1900, 829, 270, 354))
    }

    @Test
    fun aFolderGrowsAsSquareAsItCan() {
        val limits = limits(240, 354)
        val grids = listOf(2, 3, 5, 7, 10, 13, 17).map { FolderGrid.fitting(it, limits) }
        assertEquals(
            listOf(2 to 1, 2 to 2, 3 to 2, 3 to 3, 4 to 3, 4 to 4, 4 to 5),
            grids.map { it.columns to it.rows }
        )
        assertEquals(listOf(1), grids.map { it.pages }.distinct())
    }

    @Test
    fun moreThanAPageGoesOnAnother() {
        assertEquals(FolderGrid(4, 5, 1), FolderGrid.fitting(20, limits(240, 354)))
        assertEquals(FolderGrid(4, 5, 2), FolderGrid.fitting(21, limits(240, 354)))
        assertEquals(FolderGrid(4, 5, 3), FolderGrid.fitting(60, limits(240, 354)))
    }

    @Test
    fun columnsPickedByHandAreKept() {
        assertEquals(FolderGrid(5, 2, 1), FolderGrid.withColumns(9, 5, maxRows = 6))
        assertEquals(FolderGrid(2, 6, 2), FolderGrid.withColumns(13, 2, maxRows = 6))
    }
}
