package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.SearchWindowMode
import com.supernova.launcher.data.SearchWindowTab
import com.supernova.launcher.ui.DrawerBarPlacement
import com.supernova.launcher.ui.DrawerSearchBarConfig
import com.supernova.launcher.ui.DrawerStyle
import com.supernova.launcher.ui.DrawerTabBar
import com.supernova.launcher.ui.DrawerTransition
import com.supernova.launcher.ui.ScrollEffect
import com.supernova.launcher.ui.SearchBarButtons
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import kotlin.math.roundToInt

// A .novabackup's app drawer settings as Supernova's: its style, grid
// behaviour, search field and the search window it opens. A setting the backup
// does not state stays as it was.
internal object NovaDrawerLook {

    fun applied(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val style = DRAWER_STYLES[nova["drawer_style"]] ?: prefs.drawerStyle
        return lists(prefs, nova, style).let { behaviour(it, nova) }.let { search(it, nova) }
            .let { searchWindowCorners(it, nova) }
    }

    // How the drawer opens, scrolls and is left.
    private fun behaviour(prefs: LauncherPrefs, nova: Map<String, String>) = prefs.copy(
        drawerAutoKeyboard = nova["drawer_show_keyboard_by_default"]?.toBooleanStrictOrNull() ?: false,
        drawerPullToSearch = nova["drawer_pull_to_search"]?.toBooleanStrictOrNull() ?: prefs.drawerPullToSearch,
        // The reference stores the opposite: whether the drawer goes back to its start.
        drawerRememberPosition = nova["drawer_user_reset"]?.toBooleanStrictOrNull()?.not()
            ?: prefs.drawerRememberPosition,
        drawerInfiniteScroll = nova["drawer_infinite_scroll"]?.toBooleanStrictOrNull()
            ?: prefs.drawerInfiniteScroll,
        drawerSwipeIndicator = nova["desktop_indicator_drawerdock_swipe"]?.toBooleanStrictOrNull()
            ?: prefs.drawerSwipeIndicator,
        drawerSwipeHaptic = nova["drawer_swipe_haptic"]?.toBooleanStrictOrNull() ?: prefs.drawerSwipeHaptic
    )

    private fun lists(prefs: LauncherPrefs, nova: Map<String, String>, style: DrawerStyle) = prefs.copy(
        drawerStyle = style,
        drawerTransition = DRAWER_TRANSITIONS[nova["drawer_animation"]] ?: prefs.drawerTransition,
        drawerTabBar = DrawerTabBar.entries.firstOrNull { it.name == nova["drawer_tabbar_position"] }
            ?: prefs.drawerTabBar,
        drawerTabBarSeen = nova["drawer_tabbar_has_been_seen"]?.toBooleanStrictOrNull() ?: prefs.drawerTabBarSeen,
        drawerPageEffect = ScrollEffect.fromImport(nova["drawer_scroll_effect"])
            ?: prefs.drawerPageEffect,
        drawerEvenRows = true,
        drawerFastScroller = nova["drawer_fastscroll"]?.toBooleanStrictOrNull() ?: prefs.drawerFastScroller,
        drawerFoldersFirst = nova["drawer_folders_before_apps"]?.toBooleanStrictOrNull() ?: prefs.drawerFoldersFirst,
        drawerAutoClose = nova["drawer_autoclose"]?.toBooleanStrictOrNull() ?: prefs.drawerAutoClose,
        drawerFrequentRow = nova["drawer_predictive_apps"]?.toBooleanStrictOrNull() ?: prefs.drawerFrequentRow,
        drawerFrequentShortcuts = nova["drawer_predictive_shortcuts"]?.toBooleanStrictOrNull()
            ?: prefs.drawerFrequentShortcuts,
        drawerWorkTab = nova["drawer_work_tab"]?.toBooleanStrictOrNull() ?: prefs.drawerWorkTab,
        // Off already where the backup's own folders came over (LayoutConverter).
        smartFolders = prefs.smartFolders && nova["drawer_smart_folders"] != "false"
    )

    private fun search(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs = prefs.copy(
        searchWindowMode = SearchWindowMode.WINDOW.takeIf { nova["immersive_drawer_search"] == "false" }
            ?: prefs.searchWindowMode,
        searchBarConfig = searchBar(prefs, nova),
        drawerActionButtons = actionButtons(prefs, nova),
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
        val bars = SearchBarConfig.decode(prefs.searchBarConfig)
        val placed = DRAWER_BARS[nova["drawer_searchbar_position"]]?.let { bars.drawer.copy(placement = it.name) }
        val style = NovaSearchBar.parse(nova["drawer_searchbar_style"])
        val drawer = (placed ?: bars.drawer).let { bar ->
            if (style == null) {
                val fresh = DrawerSearchBarConfig.FRESH
                bar.copy(logo = fresh.logo, logoMonochrome = fresh.logoMonochrome)
            } else {
                bar.copy(
                    filled = !style.wireframe,
                    shadow = style.shadow,
                    radius = (style.radiusShare * DrawerSearchBarConfig.MAX_RADIUS).roundToInt(),
                    logo = style.logo.name,
                    logoMonochrome = style.monochrome,
                    hint = false
                )
            }
        }
        return bars.copy(drawer = drawer).encode()
    }

    // The buttons the field has among those the drawer offers.
    private fun actionButtons(prefs: LauncherPrefs, nova: Map<String, String>): String =
        NovaSearchBar.parse(nova["drawer_searchbar_style"])
            ?.let { style -> SearchBarButtons.encode(style.chips.filter { it in SearchBarButtons.ROWS }) }
            ?: prefs.drawerActionButtons

    private val DRAWER_STYLES = mapOf(
        "VERTICAL" to DrawerStyle.VERTICAL_GRID,
        "HORIZONTAL_PAGINATED" to DrawerStyle.PAGED_GRID,
        "VERTICAL_LIST" to DrawerStyle.VERTICAL_LIST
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
