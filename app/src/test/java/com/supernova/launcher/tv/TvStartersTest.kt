package com.supernova.launcher.tv

import com.supernova.launcher.tv.TvStarters.App
import org.junit.Assert.assertEquals
import org.junit.Test

class TvStartersTest {

    @Test
    fun `installed apps come first, and video ones first among them`() {
        val apps = listOf(
            App("built.in.shop", system = true, video = false),
            App("built.in.video", system = true, video = true),
            App("files", system = false, video = false),
            App("films", system = false, video = true),
            App("series", system = false, video = true)
        )
        assertEquals(
            listOf("films", "series", "files", "built.in.video", "built.in.shop"),
            TvStarters.choose(apps)
        )
    }

    @Test
    fun `eight apps at most`() {
        val apps = (1..20).map { App("app$it", system = false, video = false) }
        assertEquals((1..8).map { "app$it" }, TvStarters.choose(apps))
    }
}
