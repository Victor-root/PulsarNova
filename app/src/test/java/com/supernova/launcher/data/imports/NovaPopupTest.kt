package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Test

// The long-press menu's optional rows a backup carries.
class NovaPopupTest {

    private fun rows(raw: String): Pair<String, String> {
        val prefs = NovaPopup.applied(mapOf("popup_menu_item_visibility" to raw), LauncherPrefs())
        return prefs.popupItemsHome to prefs.popupItemsDrawer
    }

    @Test
    fun eachPairIsARowAtHomeAndInTheDrawer() {
        val raw = "{true:false}:{true:false}:{false:true}:{true:true}:{false:false}:{false:false}:{false:false}"
        assertEquals("UNINSTALL,PLAY_STORE,RELAUNCH" to "CLOSE_APP,RELAUNCH", rows(raw))
    }

    @Test
    fun aShorterListLeavesTheRestAtTheirDefaults() {
        assertEquals("CLOSE_APP" to "HIDE,UNINSTALL", rows("{false:true}:{false:false}:{true:false}"))
    }
}
