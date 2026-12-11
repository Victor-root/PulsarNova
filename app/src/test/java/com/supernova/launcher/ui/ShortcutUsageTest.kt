package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

// The shortcuts counted beside the apps' launches, and the row of the most opened.
class ShortcutUsageTest {

    private val work = ShortcutRef("maps", "work", 0L)
    private val tab = ShortcutRef("browser", "new/tab", 10L)
    private val chat = ShortcutRef("chat", "start", 0L)

    @Test
    fun aKeyReadsBackIntoItsShortcut() {
        assertEquals(listOf(tab), ShortcutUsage.mostUsed(mapOf(ShortcutUsage.key(tab) to 1), emptyList()))
    }

    @Test
    fun theMostOpenedComeFirstThenTheMostRecent() {
        val counts = mapOf(ShortcutUsage.key(tab) to 1, ShortcutUsage.key(work) to 3, ShortcutUsage.key(chat) to 1)
        val recent = listOf(ShortcutUsage.key(chat), ShortcutUsage.key(tab))
        assertEquals(listOf(work, chat, tab), ShortcutUsage.mostUsed(counts, recent))
    }

    @Test
    fun anAppsLaunchIsNotAShortcut() {
        assertEquals(emptyList<ShortcutRef>(), ShortcutUsage.mostUsed(mapOf("0/pkg/Main" to 5), emptyList()))
    }
}
