package com.supernova.launcher.themes

import com.supernova.launcher.data.IconShape
import com.supernova.launcher.data.LauncherPreferences
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.LabelFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LookThemeTest {

    private val own = LauncherPrefs(gridCols = 6, iconShape = IconShape.PEBBLE, labelFont = LabelFont.SERIF)

    private fun put(theme: LookTheme, prefs: LauncherPrefs) =
        LauncherPreferences.applied(prefs, LookHistory.applying(theme, prefs))

    // A setting a theme sets but doesn't write would be lost on Apply.
    @Test
    fun everySettingAThemeSetsIsWritten() = LookTheme.entries.forEach { theme ->
        val worn = put(theme, own)
        assertEquals(theme.on(own), worn.copy(lookBeforeTheme = ""))
        assertEquals(theme, LookTheme.of(worn))
    }

    @Test
    fun theOwnLookComesBackAfterSeveralThemes() {
        assertNull(LookTheme.of(own))
        val worn = LookTheme.entries.fold(own) { prefs, theme -> put(theme, prefs) }
        val before = checkNotNull(LookHistory.before(worn))
        assertEquals(own, LauncherPreferences.applied(worn, LookHistory.restoring(before)))
    }

    // Restoring brings the look back, not the settings changed since.
    @Test
    fun whatAThemeLeavesAloneIsNotRestored() {
        val worn = put(LookTheme.ABYSS, own).copy(gridCols = 4)
        val before = checkNotNull(LookHistory.before(worn))
        assertEquals(own.copy(gridCols = 4), LauncherPreferences.applied(worn, LookHistory.restoring(before)))
    }

    @Test
    fun aThemeChangedByHandIsTheLookToComeBackTo() {
        val mine = put(LookTheme.ABYSS, own).copy(iconShape = IconShape.SQUIRCLE)
        val before = checkNotNull(LookHistory.before(put(LookTheme.DUNE, mine)))
        assertEquals(IconShape.SQUIRCLE, before.iconShape)
    }
}
