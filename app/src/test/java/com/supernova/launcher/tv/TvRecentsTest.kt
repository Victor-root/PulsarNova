package com.supernova.launcher.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvRecentsTest {

    private fun used(vararg apps: Pair<String, Long>) = apps.map { TvRecents.Used(it.first, it.second) }

    private fun names(list: List<TvRecents.Used>) = list.map { it.packageName }

    @Test
    fun `only apps that can be opened are listed, in the order given`() {
        val used = used("video" to 900_000L, "system.dialog" to 800_000L, "files" to 700_000L)
        assertEquals(listOf("video", "files"), names(TvRecents.listed(used, setOf("files", "video"), emptyMap())))
    }

    @Test
    fun `a closed app stays away until it is used again`() {
        val apps = setOf("video")
        val closed = mapOf("video" to 500_000L)
        assertEquals(emptyList<String>(), names(TvRecents.listed(used("video" to 400_000L), apps, closed)))
        // Still seen leaving the screen as it is being stopped.
        assertEquals(emptyList<String>(), names(TvRecents.listed(used("video" to 501_000L), apps, closed)))
        assertEquals(listOf("video"), names(TvRecents.listed(used("video" to 600_000L), apps, closed)))
    }

    @Test
    fun `the list stops at ten apps`() {
        val used = (1..30).map { TvRecents.Used("app$it", 1_000_000L - it) }
        assertEquals(10, TvRecents.listed(used, used.map { it.packageName }.toSet(), emptyMap()).size)
    }

    @Test
    fun `cards sit side by side, never one over the other`() {
        for (step in 0 until 4) {
            val edge = TvRecentsLayout.offset(step.toFloat()) +
                TvRecentsLayout.scale(step.toFloat()) * TvRecentsLayout.CARD_W / 2
            val next = TvRecentsLayout.offset(step + 1f) -
                TvRecentsLayout.scale(step + 1f) * TvRecentsLayout.CARD_W / 2
            assertTrue("card ${step + 1} starts at $next, under $edge", next > edge)
        }
        assertEquals(-TvRecentsLayout.offset(2f), TvRecentsLayout.offset(-2f), 0f)
    }

    @Test
    fun `cards past the edge of the screen are not drawn`() {
        assertTrue(TvRecentsLayout.inSight(0f))
        assertTrue(TvRecentsLayout.inSight(1f))
        assertFalse(TvRecentsLayout.inSight(3f))
    }
}
