package com.supernova.launcher.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvNoticeRulesTest {

    private fun facts(
        key: String,
        group: String = key,
        summary: Boolean = false,
        hasContent: Boolean = true,
        recommendation: Boolean = false
    ) = TvNoticeRules.Facts(key, group, summary, hasContent, recommendation)

    private val post = TvNoticeRules.Post(
        clearable = true, summary = false, important = true, onlyAlertOnce = false, words = "Storm", wordsBefore = null
    )

    @Test
    fun `a summary is listed only without its children`() {
        val summary = facts("sum", "chat", summary = true)
        assertEquals(setOf("a"), TvNoticeRules.listed(listOf(summary, facts("a", "chat"))))
        assertEquals(setOf("sum", "b"), TvNoticeRules.listed(listOf(summary, facts("b"))))
    }

    @Test
    fun `empty notifications and content suggestions are left out`() {
        val all = listOf(facts("a"), facts("empty", hasContent = false), facts("film", recommendation = true))
        assertEquals(setOf("a"), TvNoticeRules.listed(all))
    }

    @Test
    fun `a new notification pops up, a quiet or lasting one does not`() {
        assertTrue(TvNoticeRules.popsUp(post))
        assertFalse(TvNoticeRules.popsUp(post.copy(important = false)))
        assertFalse(TvNoticeRules.popsUp(post.copy(clearable = false)))
        assertFalse(TvNoticeRules.popsUp(post.copy(summary = true)))
    }

    @Test
    fun `an update pops up only with new words, and if its app allows it`() {
        assertFalse(TvNoticeRules.popsUp(post.copy(wordsBefore = "Storm")))
        assertTrue(TvNoticeRules.popsUp(post.copy(wordsBefore = "Rain")))
        assertFalse(TvNoticeRules.popsUp(post.copy(wordsBefore = "Rain", onlyAlertOnce = true)))
    }

    @Test
    fun `only the longest buttons are cut`() {
        assertEquals(200, widest(listOf(80, 200, 60), 400))
        assertEquals(160, widest(listOf(80, 200, 60), 300))
        assertEquals(100, widest(listOf(300, 300, 300), 300))
    }
}
