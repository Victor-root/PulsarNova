package com.supernova.launcher.data.imports

import com.supernova.launcher.ui.SearchBarChip
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.SearchBarDate
import com.supernova.launcher.ui.SearchBarLogo
import com.supernova.launcher.ui.SearchBarPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The desktop search bar as a .novabackup states it.
class NovaSearchBarTest {

    private fun applied(vararg pairs: Pair<String, String>) =
        NovaSearchBar.applied(mapOf(*pairs), SearchBarConfig.DEFAULT).desktop

    @Test
    fun aPlainStyleCarriesItsFields() {
        val bar = applied(
            "desktop_searchbar_style" to "{false:true:#ff303030:1.0}:true:{GOOGLE_SEARCH}:{VOICE_SEARCH}",
            "searchbar_placement" to "DOCK_BELOW_ICONS"
        )
        assertEquals(SearchBarPlacement.DOCK_BELOW.name, bar.placement)
        assertEquals(false, bar.wireframe)
        assertEquals(true, bar.shadow)
        assertEquals(1f, bar.alpha, 0f)
        assertEquals(22, bar.radius)
        assertEquals(true, bar.logoMonochrome)
        assertEquals(SearchBarLogo.GOOGLE.name, bar.logo)
        assertTrue(bar.googleApp)
        assertEquals(listOf(SearchBarChip.VOICE.name), bar.chips)
    }

    @Test
    fun theColourAlphaIsTheOpacityAndTheRadiusAShareOf22() {
        val bar = applied("desktop_searchbar_style" to "{true:false:#26303030:0.27272728}:false:{APP_SEARCH}:{ASSIST}")
        assertEquals(0.15f, bar.alpha, 0f)
        assertEquals(6, bar.radius)
        assertEquals(true, bar.wireframe)
        assertEquals(false, bar.logoMonochrome)
        assertEquals(SearchBarLogo.APPS.name, bar.logo)
        assertEquals(false, bar.googleApp)
    }

    @Test
    fun theFramedAppSearchLogoIsKept() {
        val bar = applied(
            "desktop_searchbar_style" to "{false:true:#ff303030:1.0}:true:" +
                "{{APP_SEARCH:{android.resource://x/drawable/ic_pref_appsearch?_nova_tintToTextColor=true}}}:" +
                "{VOICE_SEARCH}"
        )
        assertEquals(SearchBarLogo.APPS_FRAMED.name, bar.logo)
    }

    @Test
    fun theButtonsComeLastFirstAndUnknownOnesDrop() {
        val bar = applied(
            "desktop_searchbar_style" to "{false:true:#ff303030:1.0}:false:" +
                "{{GOOGLE_SEARCH:{android.resource://x/drawable/ic_qsb_fatter_search?_nova_tintToTextColor=true}}}:" +
                "{{GOOGLE_LENS}:{DATE}:{APP_DRAWER}:{APP_SEARCH}:{PLAY_STORE}:{ASSIST}:{VOICE_SEARCH}:{WEATHER}}"
        )
        assertEquals(SearchBarLogo.SEARCH.name, bar.logo)
        assertEquals(
            listOf("VOICE", "ASSISTANT", "PLAY_STORE", "APP_SEARCH", "APP_DRAWER", "DATE", "LENS"),
            bar.chips
        )
    }

    @Test
    fun persistentIsTheBarPinnedAtTheTop() {
        assertEquals(SearchBarPlacement.TOP.name, applied("searchbar_placement" to "PERSISTENT").placement)
        assertEquals(SearchBarPlacement.DOCK_ABOVE.name, applied("searchbar_placement" to "DOCK_ABOVE_ICONS").placement)
        assertEquals(SearchBarPlacement.NONE.name, applied("searchbar_placement" to "NONE").placement)
    }

    @Test
    fun theDateFormatAndTheAssistantIcon() {
        assertEquals(SearchBarDate.ICON.name, applied("qsb_date_format" to ":ICON").dateStyle)
        assertEquals(SearchBarDate.MONTH_NAME_DAY.name, applied("qsb_date_format" to "MMMMd").dateStyle)
        assertEquals(SearchBarDate.NUMERIC.name, applied("qsb_date_format" to "Md").dateStyle)
        assertTrue(applied("searchbar_assist_icon" to "GOOGLE_GEMINI").assistantGemini)
    }

    @Test
    fun aStyleItCannotReadLeavesTheBarAsItWas() {
        val bar = applied("desktop_searchbar_style" to "something else")
        assertEquals(SearchBarConfig.DEFAULT.desktop, bar)
    }
}
