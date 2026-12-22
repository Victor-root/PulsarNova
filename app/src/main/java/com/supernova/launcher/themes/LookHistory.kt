package com.supernova.launcher.themes

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.data.PrefWrite
import com.supernova.launcher.runLogged
import kotlinx.serialization.json.Json

// The look the launcher had before a theme, kept so that trying themes never
// costs a look built by hand. Going from one theme to another keeps it: it
// is the last look that wasn't a theme's.
internal object LookHistory {

    private val json = Json { ignoreUnknownKeys = true }

    // Puts `theme` on, with the look it takes the place of kept aside.
    fun applying(theme: LookTheme, prefs: LauncherPrefs): List<PrefWrite<*>> {
        val kept = LookTheme.of(prefs) != null && prefs.lookBeforeTheme.isNotEmpty()
        val before = if (kept) prefs.lookBeforeTheme else encode(prefs)
        return LookTheme.writes(theme.on(prefs)) + PrefWrite(Pref.lookBeforeTheme, before)
    }

    // The look kept aside, on the settings as they are now; null without one.
    fun before(prefs: LauncherPrefs): LauncherPrefs? = prefs.lookBeforeTheme.takeIf { it.isNotEmpty() }
        ?.let { raw -> runLogged("read the look before a theme") { decode(raw) }.getOrNull() }

    fun restoring(before: LauncherPrefs): List<PrefWrite<*>> =
        LookTheme.writes(before) + PrefWrite(Pref.lookBeforeTheme, "")

    private fun encode(prefs: LauncherPrefs): String =
        json.encodeToString(LauncherPrefs.serializer(), prefs.copy(lookBeforeTheme = ""))

    private fun decode(raw: String): LauncherPrefs = json.decodeFromString(LauncherPrefs.serializer(), raw)
}
