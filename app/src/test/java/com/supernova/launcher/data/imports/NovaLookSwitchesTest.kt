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
        val raw = "{SHAPE:{30:CROP}:{40:ROUND}:{50:SQUIRCLE}:{60:ROUND}:true:{0.0:0.0}}"
        val prefs = NovaIconShape.applied(LauncherPrefs(), mapOf("adaptive_icon_shape" to raw))
        val spec = CustomShapeSpec.decode(prefs.iconShapeCustom)
        assertEquals(IconShape.CUSTOM, prefs.iconShape)
        assertEquals(listOf(30, 40, 50, 60), spec.radii)
        assertEquals(listOf("CUT", "ROUND", "SQUIRCLE", "ROUND"), spec.cuts)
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
}
