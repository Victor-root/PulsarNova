package com.supernova.launcher.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SearchTextTest {

    @Test
    fun accentsAndCaseAreLeftOff() {
        assertEquals("telephone", "Téléphone".forSearch())
        assertEquals("ecran d'accueil", "Écran d’accueil".forSearch())
        assertEquals("lodz", "Łódź".forSearch().replace('ł', 'l'))
    }

    @Test
    fun aNoBreakSpaceIsASpace() {
        assertEquals("play store", "Play\u00A0Store".forSearch())
    }

    @Test
    fun everyLetterKeepsItsPlace() {
        for (text in listOf("İstanbul", "Straße", "한국어 앱", "ガイド", "Œuvre", "Tiếng Việt", "👍 Été")) {
            assertEquals(text.length, text.forSearch().length, text)
        }
    }

    @Test
    fun scriptsWithoutAccentsAreUntouched() {
        assertEquals("한국어", "한국어".forSearch())
        assertEquals("ガイド", "ガイド".forSearch())
    }

    @Test
    fun anAppIsFoundWithoutItsAccents() {
        val match = assertNotNull(AppMatcher.match("Téléphone", "tele"))
        assertEquals(AppMatcher.TIER_PREFIX, match.tier)
        assertEquals(listOf(0 until 4), match.ranges)
        assertNotNull(AppMatcher.match("Telephone", "télé"))
        assertNull(AppMatcher.match("Téléphone", "xyz"))
    }

    @Test
    fun anAppNamedWithANoBreakSpaceIsFoundByBothItsWords() {
        assertEquals(AppMatcher.TIER_PREFIX, AppMatcher.match("Play\u00A0Store", "play store")?.tier)
        assertEquals(AppMatcher.TIER_WORD_PREFIX, AppMatcher.match("Play\u00A0Store", "sto")?.tier)
    }
}
