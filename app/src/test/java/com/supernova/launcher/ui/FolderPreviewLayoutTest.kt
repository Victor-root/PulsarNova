package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderPreviewLayoutTest {

    private fun apps(style: FolderPreviewStyle, members: Int) =
        FolderPreviewLayout.slots(style, members).map { it.app }

    @Test
    fun everyStyleShowsWhatItHoldsAndNoMore() {
        FolderPreviewStyle.entries.forEach { style ->
            (0..12).forEach { members ->
                val shown = apps(style, members)
                assertEquals("$style $members", minOf(members, FolderPreviewLayout.capacity(style)), shown.size)
                assertEquals("$style $members", shown.size, shown.toSet().size)
                assertTrue("$style $members", shown.all { it < members })
            }
        }
    }

    @Test
    fun aSmallFoldersFirstAppIsInTheMiddle() {
        // Drawn back to front: the last one is on top.
        assertEquals(listOf(1, 0, 2), apps(FolderPreviewStyle.STACK, 3))
        assertEquals(listOf(2, 1, 0), apps(FolderPreviewStyle.STACK, 5))
        assertEquals(listOf(2, 1, 0), apps(FolderPreviewStyle.FAN, 3))
        assertEquals(1, apps(FolderPreviewStyle.FAN, 5).last())
    }

    @Test
    fun sevenAppsPutOneInTheCentre() {
        val centre = FolderPreviewLayout.slots(FolderPreviewStyle.RADIAL_DENSE, 9)[4]
        assertEquals(0f, centre.x, 0f)
        assertEquals(0f, centre.y, 0f)
    }

    @Test
    fun gridsAreCentred() {
        val tiles = FolderPreviewLayout.slots(FolderPreviewStyle.GRID_3X3, 9)
        assertEquals(0f, tiles.map { it.x }.sum(), 0.001f)
        assertEquals(0f, tiles.map { it.y }.sum(), 0.001f)
    }
}
