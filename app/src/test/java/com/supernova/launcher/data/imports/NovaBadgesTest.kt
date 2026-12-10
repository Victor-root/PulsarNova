package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.BadgePosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The notification badges of a .novabackup, as that launcher wrote them.
class NovaBadgesTest {

    private fun applied(vararg pairs: Pair<String, String>) = NovaBadges.applied(mapOf(*pairs), LauncherPrefs())

    @Test
    fun aBackupThatSaysNothingChangesNothing() {
        assertEquals(LauncherPrefs(), applied())
    }

    @Test
    fun theKeysAreRead() {
        val prefs = applied(
            "unread_count" to "true",
            "unread_count_provider" to "NUMERIC",
            "unread_count_position" to "BOTTOM_LEFT",
            "unread_count_badge_style" to "#ffffffff:#dcffffff:#ff535353:16:8",
            "popup_menu_include_notifications" to "false"
        )
        assertTrue(prefs.badges)
        assertEquals("NUMERIC", prefs.badgeStyle)
        assertEquals(BadgePosition.BOTTOM_LEFT, prefs.badgePosition)
        assertEquals(16f / 12f, prefs.badgeScale, 0.001f)
        assertEquals(100, prefs.badgeCornerRadius)
        assertTrue(prefs.badgeOutline)
        assertFalse(prefs.popupNotifications)
    }

    @Test
    fun dynamicBadgesAreCountless() {
        assertEquals("DYNAMIC", applied("unread_count_provider" to "COUNTLESS").badgeStyle)
        assertEquals("DOTS", applied("unread_count_provider" to "DOTS").badgeStyle)
    }

    @Test
    fun noOutlineIsHashZero() {
        assertFalse(applied("unread_count_badge_style" to "#0:#dcffffff:#ff535353:12:4").badgeOutline)
        assertEquals(50, applied("unread_count_badge_style" to "#0:#dcffffff:#ff535353:12:4").badgeCornerRadius)
    }

    @Test
    fun plainColoursOfTheNightSlotCarryOver() {
        val slots = ":".repeat(12) + "{0:4294967295:4278190080:0:0:40:20}"
        val prefs = applied("color_scheme_night" to slots)
        assertEquals("#FFFFFFFF", prefs.badgeColor)
        assertEquals("#FF000000", prefs.badgeTextColor)
    }

    @Test
    fun theDefaultColoursStayUnset() {
        val slots = ":".repeat(12) + "{0:3707764735:4283650899:0:0:40:20}"
        val prefs = applied("color_scheme_night" to slots)
        assertEquals("", prefs.badgeColor)
        assertEquals("", prefs.badgeTextColor)
    }
}
