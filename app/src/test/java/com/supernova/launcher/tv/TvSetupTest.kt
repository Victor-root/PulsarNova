package com.supernova.launcher.tv

import com.supernova.launcher.tv.TvSetup.Method
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvSetupTest {

    private val all = Method.entries
    private val noWindow = all - Method.SYSTEM

    private fun noted(held: Boolean, note: String?, tried: Method? = null, methods: List<Method> = all) =
        TvSetup.noted(held, note, tried, methods)

    @Test
    fun `the way tried is the one noted once the home is ours`() {
        val before = noted(held = false, note = null)
        assertEquals("SHIZUKU", noted(held = true, note = before, tried = Method.SHIZUKU))
    }

    @Test
    fun `the note stays as long as the home is ours`() {
        assertEquals("ROOT", noted(held = true, note = "ROOT", tried = Method.COMPUTER))
    }

    @Test
    fun `made the home from outside, it was the TV's window or a computer`() {
        val before = noted(held = false, note = "SHIZUKU")
        assertEquals("SYSTEM", noted(held = true, note = before))
        assertEquals("COMPUTER", noted(held = true, note = before, methods = noWindow))
    }

    @Test
    fun `already the home before any note was kept, nothing is claimed`() {
        assertNull(noted(held = true, note = null))
    }
}
