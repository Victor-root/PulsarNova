package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.feed.CardAction
import com.supernova.launcher.feed.FeedCard
import com.supernova.launcher.ui.FeedSearchBarConfig
import com.supernova.launcher.ui.SearchBarConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The feed page of a .novabackup: its settings and its cards.
class NovaFeedTest {

    private fun applied(vararg more: Pair<String, String>) = NovaFeed.applied(mapOf(*more), LauncherPrefs())

    @Test
    fun settingsComeOver() {
        val prefs = applied(
            "nova_now" to "false", "nova_now_predictive_apps" to "false", "nova_now_predictive_apps_rows" to "2",
            "nova_now_predictive_shortcuts_rows" to "9", "nova_now_show_keyboard" to "true",
            "google_now_bezel_swipe" to "true", "feed_page_searchbar_config" to "false:0.26999998:true"
        )
        assertFalse(prefs.feedEnabled)
        assertFalse(prefs.feedShowFrequent)
        assertEquals(2, prefs.feedFrequentRows)
        assertEquals(3, prefs.feedShortcutRows)
        assertTrue(prefs.feedShowKeyboard)
        assertTrue(prefs.feedEdgeSwipe)
        assertFalse(prefs.feedShowSearch)
        assertEquals(
            FeedSearchBarConfig(shadow = true, radiusPercent = 27), SearchBarConfig.decode(prefs.searchBarConfig).feed
        )
    }

    @Test
    fun silentBackupChangesNothing() = assertEquals(LauncherPrefs(), applied())

    // A protocol buffer field of bytes.
    private fun field(number: Int, bytes: ByteArray) =
        byteArrayOf((number shl 3 or 2).toByte()) + length(bytes) + bytes

    private fun field(number: Int, text: String) = field(number, text.encodeToByteArray())

    private fun length(bytes: ByteArray): ByteArray =
        if (bytes.size < 128) byteArrayOf(bytes.size.toByte())
        else byteArrayOf((bytes.size and 127 or 128).toByte(), (bytes.size shr 7).toByte())

    private fun value(kind: String, body: ByteArray) = field(1, "some.launcher.$kind") + field(2, body)

    private fun entry(id: String, kind: String, body: ByteArray): ByteArray =
        (field(2, id) + field(3, value(kind, body))).let { length(it) + it }

    private fun target(kind: String, pkg: String, name: String) =
        value(kind, field(1, pkg) + field(2, name) + byteArrayOf((3 shl 3).toByte(), 0))

    private val games = entry("Games", "GamesHeroCard", field(1, "Games"))
    private val sound = entry(
        "Card:Sound", "CompositeCard",
        field(1, "Card:Sound") + field(2, "Sound") + field(5, target("AppCardContent", "a.meter", "a.meter.Main"))
    )
    private val tools = entry(
        "Card:Tools", "CompositeCard",
        field(1, "Card:Tools") + field(2, "Tools") + field(4, target("ShortcutContent", "a.tool", "prefs")) +
            field(5, target("ShortcutContent", "a.tool", "lists")) + field(5, target("ContactContent", "x", "y"))
    )

    @Test
    fun cardsOfTheUserComeOverNewestFirst() {
        val cards = NovaCards.read(byteArrayOf(3) + sound + games + tools)
        assertEquals(
            listOf(
                FeedCard(
                    "Card:Tools", "Tools", featuredType = "SHORTCUT", featuredTarget = "a.tool|prefs@0",
                    actions = listOf(CardAction("SHORTCUT", "a.tool|lists@0"))
                ),
                FeedCard("Card:Sound", "Sound", actions = listOf(CardAction("APP", "a.meter/a.meter.Main@0")))
            ),
            cards
        )
    }

    @Test
    fun brokenCardsFileIsNoCards() {
        assertEquals(emptyList<FeedCard>(), NovaCards.read(null))
        assertEquals(emptyList<FeedCard>(), NovaCards.read(byteArrayOf(2, 90, 1, 2)))
    }

    @Test
    fun importedCardsReplaceTheirOwnOnly() {
        val mine = FeedCard("mine")
        val old = FeedCard("Card:Sound", "Old")
        val new = FeedCard("Card:Sound", "New")
        assertEquals(listOf(new, mine), NovaCards.merged(listOf(old, mine), listOf(new)))
    }
}
