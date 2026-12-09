package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.SearchWindowMode
import com.supernova.launcher.data.SearchWindowTab
import com.supernova.launcher.ui.DrawerBarPlacement
import com.supernova.launcher.ui.DrawerStyle
import com.supernova.launcher.ui.DrawerTabBar
import com.supernova.launcher.ui.DrawerTransition
import com.supernova.launcher.ui.ScrollEffect
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId

// A .novabackup's app drawer settings as Supernova's: its style, grid
// behaviour, search field and the search window it opens. A setting the backup
// does not state stays as it was.
internal object NovaDrawerLook {

    fun applied(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val style = DRAWER_STYLES[nova["drawer_style"]] ?: prefs.drawerStyle
        return lists(prefs, nova, style).let { search(it, nova) }.let { searchWindowCorners(it, nova) }
    }

    private fun lists(prefs: LauncherPrefs, nova: Map<String, String>, style: DrawerStyle) = prefs.copy(
        drawerStyle = style,
        drawerTransition = DRAWER_TRANSITIONS[nova["drawer_animation"]] ?: prefs.drawerTransition,
        drawerTabBar = DrawerTabBar.entries.firstOrNull { it.name == nova["drawer_tabbar_position"] }
            ?: prefs.drawerTabBar,
        drawerPageEffect = ScrollEffect.entries.firstOrNull { it.name == nova["drawer_scroll_effect"] }
            ?: prefs.drawerPageEffect,
        drawerPaddingH = if (style == DrawerStyle.PAGED_GRID) PAGES_SIDE_MARGIN_DP else DRAWER_SIDE_MARGIN_DP,
        drawerEvenRows = true,
        // Off as in the reference, whose backup has no entry for it.
        drawerAutoKeyboard = false,
        drawerFastScroller = nova["drawer_fastscroll"]?.toBooleanStrictOrNull() ?: prefs.drawerFastScroller,
        drawerFoldersFirst = nova["drawer_folders_before_apps"]?.toBooleanStrictOrNull() ?: prefs.drawerFoldersFirst,
        drawerAutoClose = nova["drawer_autoclose"]?.toBooleanStrictOrNull() ?: prefs.drawerAutoClose,
        drawerFrequentRow = nova["drawer_predictive_apps"]?.toBooleanStrictOrNull() ?: prefs.drawerFrequentRow,
        drawerWorkTab = nova["drawer_work_tab"]?.toBooleanStrictOrNull() ?: prefs.drawerWorkTab,
        smartFolders = nova["drawer_smart_folders"]?.toBooleanStrictOrNull() ?: prefs.smartFolders
    )

    private fun search(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs = prefs.copy(
        searchWindowMode = SearchWindowMode.WINDOW.takeIf { nova["immersive_drawer_search"] == "false" }
            ?: prefs.searchWindowMode,
        searchBarConfig = searchBar(prefs, nova),
        searchWindowTab = SearchWindowTab.entries.firstOrNull { it.name == nova["appsearch_default_tab"] }
            ?: prefs.searchWindowTab,
        searchPrivateKeyboard = nova["drawer_search_keyboard_incognito"]?.toBooleanStrictOrNull()
            ?: prefs.searchPrivateKeyboard
    )

    // The search window's corners, in the style of its surface.
    private fun searchWindowCorners(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val radius = nova["drawer_search_window_radius"]?.toFloatOrNull() ?: return prefs
        val styles = StyleConfig.decode(prefs.styleConfig)
        val style = styles.styleFor(SurfaceId.SEARCH_WINDOW).copy(cornerRadii = List(CORNERS) { radius })
        return prefs.copy(styleConfig = styles.with(SurfaceId.SEARCH_WINDOW, style).encode())
    }

    // The drawer's own search field: at the top, at the bottom, or nowhere.
    private fun searchBar(prefs: LauncherPrefs, nova: Map<String, String>): String {
        val placement = DRAWER_BARS[nova["drawer_searchbar_position"]] ?: return prefs.searchBarConfig
        val bars = SearchBarConfig.decode(prefs.searchBarConfig)
        return bars.copy(drawer = bars.drawer.copy(placement = placement.name)).encode()
    }

    // The drawer's own margin at each side, which the backup has no setting for.
    private const val DRAWER_SIDE_MARGIN_DP = 8
    private const val PAGES_SIDE_MARGIN_DP = 16
    private val DRAWER_STYLES = mapOf(
        "VERTICAL" to DrawerStyle.VERTICAL_GRID,
        "HORIZONTAL" to DrawerStyle.PAGED_GRID,
        "LIST" to DrawerStyle.VERTICAL_LIST
    )
    private val DRAWER_TRANSITIONS = mapOf(
        "SLIDE" to DrawerTransition.SLIDE_UP,
        "ZOOM" to DrawerTransition.ZOOM,
        "FADE" to DrawerTransition.FADE
    )
    private val DRAWER_BARS = mapOf(
        "TOP" to DrawerBarPlacement.TOP,
        "BOTTOM" to DrawerBarPlacement.BOTTOM,
        NONE to DrawerBarPlacement.HIDDEN
    )
    private const val NONE = "NONE"
    private const val CORNERS = 4
}
