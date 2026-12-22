package com.supernova.launcher.data.imports

import com.supernova.launcher.data.CustomShapeSpec
import com.supernova.launcher.data.IconShape
import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The icon shape and the interaction switches a backup carries.
class NovaLookSwitchesTest {

    @Test
    fun aNamedShapeIsTakenAndNoneMeansRound() {
        val squircle = NovaIconShape.applied(LauncherPrefs(), mapOf("adaptive_icon_shape" to "SQUIRCLE"))
        assertEquals(IconShape.SQUIRCLE, squircle.iconShape)
        assertEquals(IconShape.CIRCLE, NovaIconShape.applied(LauncherPrefs(), emptyMap()).iconShape)
    }

    @Test
    fun aCustomShapeKeepsItsFourCorners() {
        val raw = "{SHAPE:{30:CROP}:{40:ROUND}:{25:SQUIRCLE}:{60:ROUND}:true:{0.0:0.0}}"
        val prefs = NovaIconShape.applied(LauncherPrefs(), mapOf("adaptive_icon_shape" to raw))
        val spec = CustomShapeSpec.decode(prefs.iconShapeCustom)
        assertEquals(IconShape.CUSTOM, prefs.iconShape)
        assertEquals(listOf(60, 80, 100, 50), spec.radii)
        assertEquals(listOf("CUT", "ROUND", "ROUND", "SQUIRCLE"), spec.cuts)
    }

    @Test
    fun smartFoldersStayOffBesideTheBackupsOwn() {
        val on = mapOf("drawer_smart_folders" to "true")
        assertFalse(NovaLook.applied(on, LauncherPrefs(smartFolders = false)).smartFolders)
        assertTrue(NovaLook.applied(on, LauncherPrefs()).smartFolders)
        assertFalse(NovaLook.applied(mapOf("drawer_smart_folders" to "false"), LauncherPrefs()).smartFolders)
    }

    @Test
    fun theIconPackComesOver() {
        fun applied(vararg pairs: Pair<String, String>) = NovaLook.applied(mapOf(*pairs), LauncherPrefs())
        val pack = applied("theme_icon_pack" to "Some Pack:NOVA:some.pack:false", "icon_theme_masking" to "false")
        assertEquals("some.pack", pack.iconPack)
        assertFalse(pack.iconPackAutogen)
        assertEquals("", applied("theme_icon_pack" to ":BUILTIN::false:null").iconPack)
        assertTrue(applied().iconPackAutogen)
    }

    @Test
    fun theSystemBarsAndSwitchesFollowTheBackup() {
        val prefs = NovaInteraction.applied(
            LauncherPrefs(),
            mapOf(
                "show_notification_bar" to "false",
                "notification_bar_transparency" to "false",
                "show_drop_targets" to "true"
            )
        )
        assertTrue(prefs.hideStatusBar)
        assertFalse(prefs.transparentStatus)
        assertTrue(prefs.dropTargets)
        assertTrue(prefs.undoRemove)
        assertTrue(prefs.transparentNav)
    }

    @Test
    fun overlapShadowsAndZoomFollowTheBackup() {
        val prefs = NovaInteraction.applied(
            LauncherPrefs(),
            mapOf(
                "widget_overlap" to "true", "widget_overlap_when_placing" to "true",
                "dock_show_shadow" to "true", "wallpaper_zoom_effects" to "false"
            )
        )
        assertTrue(prefs.widgetOverlap && prefs.overlapWhenPlacing && prefs.showScrims)
        assertFalse(prefs.wallpaperZoom)
    }
}
