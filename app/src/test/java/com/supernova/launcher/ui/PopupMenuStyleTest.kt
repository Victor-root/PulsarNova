package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupMenuStyleTest {

    @Test
    fun theSheetIsReadBackFromItsName() {
        assertEquals(PopupMenuStyle.SHEET, PopupMenuStyle.fromName("sheet"))
        assertEquals(PopupMenuStyle.SHEET, PopupMenuStyle.fromName("SHEET"))
    }

    @Test
    fun theSheetKeepsItsOwnCornersAndShortcutCard() {
        assertTrue(PopupMenuStyle.SHEET.fixedCorners)
        assertFalse(PopupMenuStyle.SHEET.canGroup)
    }

    @Test
    fun otherStylesKeepTheirBehaviour() {
        assertTrue(PopupMenuStyle.ANDROID12.fixedCorners)
        assertFalse(PopupMenuStyle.BLOCK.fixedCorners)
        assertTrue(PopupMenuStyle.BLOCK.canGroup)
        assertFalse(PopupMenuStyle.PILLS.canGroup)
    }
}
