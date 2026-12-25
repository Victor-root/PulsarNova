package com.supernova.launcher.tv

import org.junit.Assert.assertEquals
import org.junit.Test

class TvCommandTest {

    @Test
    fun aSingleCommandIsTypedAsIs() {
        assertEquals("adb shell pm enable a.b", TvCommand.typed(listOf(listOf("pm", "enable", "a.b"))))
    }

    @Test
    fun severalCommandsMakeOneLine() {
        assertEquals(
            "adb shell \"cmd one && pm two\"",
            TvCommand.typed(listOf(listOf("cmd", "one"), listOf("pm", "two")))
        )
    }
}
