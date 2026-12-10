package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovaSearchTest {

    private fun applied(vararg entries: Pair<String, String>) =
        NovaSearch.applied(LauncherPrefs(), mapOf(*entries))

    @Test
    fun providersKeepTheirOrderAndNames() {
        val prefs = applied(
            "drawer_search_providers" to
                """[["GOOGLE"],["GOOGLE_WEB"],["DDG"],["PLAY"],["MAPS"],["WIKI"],["YOUTUBE"],["GOOGLE_TRANSLATE"]]"""
        )
        assertEquals(
            "GOOGLE,GOOGLE_WEB,DUCKDUCKGO,PLAY_STORE,MAPS,WIKIPEDIA,YOUTUBE,TRANSLATE",
            prefs.searchChips
        )
    }

    @Test
    fun anAddedProviderIsTheCustomOneOrYouTubeMusic() {
        val prefs = applied(
            "drawer_search_providers" to
                """[["DDG"],["YouTube Music","android.resource://x/1","https://music.youtube.com/search?q=%s"],""" +
                """["Mine","","https://searx.example.org/?q=%s"],["Other","","https://other.example.org/?q=%s"]]"""
        )
        assertEquals("DUCKDUCKGO,YOUTUBE_MUSIC,CUSTOM", prefs.searchChips)
        assertEquals("https://searx.example.org/?q=%s", prefs.searchWebCustomUrl)
    }

    @Test
    fun noProvidersListedMeansNone() {
        assertEquals("NONE", applied("drawer_search_providers" to "[]").searchChips)
    }

    @Test
    fun theSourcesAreThoseTheBackupKeeps() {
        val prefs = applied(
            "nova_search_inline_providers" to "DUCKDUCKGO",
            "branch_search_contacts" to "true",
            "folder_search_enabled" to "true",
            "save_search_history" to "false",
            "search_limit_apps_to_one_row" to "false"
        )
        assertFalse(prefs.searchShortcuts)
        assertFalse(prefs.searchCalculator)
        assertTrue(prefs.searchContacts)
        assertTrue(prefs.searchFolders)
        assertFalse(prefs.searchHistory)
        assertFalse(prefs.searchAppsOneRow)
    }

    @Test
    fun whatTheBackupDoesNotStateStaysAsItWas() {
        val prefs = applied()
        assertEquals(LauncherPrefs().searchShortcuts, prefs.searchShortcuts)
        assertEquals(LauncherPrefs().searchChips, prefs.searchChips)
    }
}
