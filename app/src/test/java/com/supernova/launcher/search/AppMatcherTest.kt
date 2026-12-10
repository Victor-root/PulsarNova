package com.supernova.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The forgiving matcher behind the search window, checked against "pla":
// Play Store, Play Console, Olauncher and Pro Launcher all match, each for
// a different reason.
class AppMatcherTest {

    private fun ranges(label: String, query: String): List<IntRange>? =
        AppMatcher.match(label, query)?.ranges

    private fun tier(label: String, query: String): Int? = AppMatcher.match(label, query)?.tier

    @Test
    fun prefixOfTheLabelIsTheBestTier() {
        assertEquals(AppMatcher.TIER_PREFIX, tier("Play Store", "pla"))
        assertEquals(listOf(0 until 3), ranges("Play Store", "pla"))
    }

    @Test
    fun prefixOfALaterWord() {
        assertEquals(AppMatcher.TIER_WORD_PREFIX, tier("Google Calendar", "cal"))
        assertEquals(listOf(7 until 10), ranges("Google Calendar", "cal"))
    }

    @Test
    fun aCapitalInsideANameStartsAWord() {
        assertEquals(AppMatcher.TIER_WORD_PREFIX, tier("FadCam", "cam"))
        assertEquals(listOf(3 until 6), ranges("FadCam", "cam"))
        assertEquals(listOf(5 until 9), ranges("LocalSend", "send"))
        assertEquals(listOf(0 until 1, 5 until 7), ranges("LocalSend", "lse"))
    }

    @Test
    fun theMiddleOfAWordIsNotAStart() {
        assertNull(AppMatcher.match("LocalSend", "ocal"))
        assertNull(AppMatcher.match("Locale", "cal"))
    }

    @Test
    fun runsAcrossWordStarts() {
        assertEquals(AppMatcher.TIER_LOOSE, tier("Pro Launcher", "pla"))
        assertEquals(listOf(0 until 1, 4 until 6), ranges("Pro Launcher", "pla"))
        // Initials, the old rule, are the one-letter case of this.
        assertEquals(listOf(0 until 1, 8 until 9), ranges("YouTube Music", "ym"))
        // A greedy first run would eat "pl" and strand the "a"; it backtracks.
        assertEquals(listOf(0 until 1, 4 until 6), ranges("Plx Launcher", "pla"))
    }

    @Test
    fun oneNeighbouringKeyOffIsForgiven() {
        assertEquals(AppMatcher.TIER_TYPO, tier("Olauncher", "pla"))
        assertEquals(listOf(0 until 3), ranges("Olauncher", "pla"))
        assertEquals(listOf(0 until 3), ranges("Calendar", "cak"))
        assertEquals(listOf(10 until 13), ranges("CoinMarketCap", "cal"))
        assertEquals(listOf(0 until 8), ranges("Calendar", "xalendar"))
    }

    @Test
    fun otherSlipsAreNotForgiven() {
        // Not beside each other on the keyboard.
        assertNull(AppMatcher.match("Calendar", "cax"))
        assertNull(AppMatcher.match("Camera", "cal"))
        // Swapped, missing or extra letters.
        assertNull(AppMatcher.match("Calendar", "cla"))
        assertNull(AppMatcher.match("Calendar", "clendar"))
        assertNull(AppMatcher.match("Calendar", "calendarr"))
        assertNull(AppMatcher.match("Gmail", "gmial"))
    }

    @Test
    fun typosNeedThreeLettersAndTwoAreTooMany() {
        assertNull(AppMatcher.match("Olauncher", "pl"))
        assertNull(AppMatcher.match("Zeta Launcher", "pla"))
        assertNull(AppMatcher.match("Olauncher", "xya"))
        assertNull(AppMatcher.match("Chrome", "xyz"))
    }

    @Test
    fun filterKeepsTyposOnlyWhenNothingMatchesBetter() {
        val labels = listOf("Calculator", "Calendar", "Olauncher")
        assertEquals(listOf("Calculator"), AppMatcher.filter(labels, "calc") { it })
        assertEquals(listOf("Olauncher"), AppMatcher.filter(listOf("Olauncher", "Chrome"), "pla") { it })
    }

    @Test
    fun caseAndWhitespaceDoNotMatter() {
        assertTrue(AppMatcher.matches("Play Store", "  PLA "))
        assertNull(AppMatcher.match("Play Store", "   "))
    }

    @Test
    fun providerRanksByTierThenLaunchesThenPositionThenName() {
        val apps = listOf("Olauncher", "Play Console", "Play Store", "Pro Launcher").map {
            com.supernova.launcher.data.LaunchableApp("com.$it", "com.$it.Main", it)
        }
        val store = apps[2]
        val provider = AppSearchProvider(
            apps = { apps },
            launchCounts = { mapOf(AppSearchProvider.countKey(store) to 5) }
        )
        val results = provider.search("pla").map { it as SearchResult.App }
        assertEquals(
            listOf("Play Store", "Play Console", "Pro Launcher", "Olauncher"),
            results.map { it.app.label }
        )
        assertEquals(listOf(0 until 3), results.last().highlight)
    }
}
