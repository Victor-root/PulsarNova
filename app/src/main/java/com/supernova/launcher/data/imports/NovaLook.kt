package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.data.SearchWindowMode
import com.supernova.launcher.data.SearchWindowTab
import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.GestureBinding
import com.supernova.launcher.gesture.GestureDefaults
import com.supernova.launcher.gesture.HomeButtonAction
import com.supernova.launcher.ui.DrawerBarPlacement
import com.supernova.launcher.ui.DrawerStyle
import com.supernova.launcher.ui.DrawerTabBar
import com.supernova.launcher.ui.DrawerTransition
import com.supernova.launcher.ui.FolderMode
import com.supernova.launcher.ui.FolderPreviewStyle
import com.supernova.launcher.ui.FolderScroll
import com.supernova.launcher.ui.IndicatorStyle
import com.supernova.launcher.ui.LabelConfig
import com.supernova.launcher.ui.LabelContext
import com.supernova.launcher.ui.LabelFont
import com.supernova.launcher.ui.LabelOverride
import com.supernova.launcher.ui.ScrollEffect
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import kotlin.math.roundToInt

// A .novabackup's look settings as Supernova's: icon sizes and labels of each surface,
// margins, folder windows, page scrolling. A setting the backup does not state, or
// states in a way not known here, stays as it was.
internal object NovaLook {

    fun applied(nova: Map<String, String>, prefs: LauncherPrefs): LauncherPrefs {
        val desktop = Cells.parse(nova["desktop_cellspecs"])
        val dock = Cells.parse(nova["dock_cellspecs"])
        val drawer = Cells.parse(nova["drawer_cellspecs"])
        val folder = Cells.parse(nova["folder_cellspecs"])
        var out = prefs
        if (desktop != null) out = desktop(out, desktop)
        if (dock != null) {
            out = out.copy(
                dockLabels = dock.labels, dockMatchDesktop = dock.matchDesktop,
                dockIconScale = Pref.dockIconScale.clamped(dock.scale)
            )
        }
        if (drawer != null) {
            out = out.copy(
                drawerLabels = drawer.labels, drawerMatchDesktop = drawer.matchDesktop,
                drawerIconScale = Pref.drawerIconScale.clamped(drawer.scale)
            )
        }
        if (folder != null) {
            out = out.copy(
                folderLabels = folder.labels, folderMatchDesktop = folder.matchDesktop,
                folderIconScale = Pref.folderIconScale.clamped(folder.scale)
            )
        }
        val surfaces = listOf(LabelContext.DOCK to dock, LabelContext.DRAWER to drawer, LabelContext.FOLDER to folder)
        out = out.copy(labelConfig = labels(out, desktop, surfaces))
        return NovaColors.applied(nova, homeButton(home(folders(drawer(out, nova), nova), nova), nova))
    }

    private fun desktop(prefs: LauncherPrefs, cells: Cells): LauncherPrefs = prefs.copy(
        iconScale = Pref.iconScale.clamped(cells.scale),
        showLabels = cells.labels,
        labelSize = Pref.labelSize.clamped(cells.size),
        labelShadow = cells.shadow,
        labelSingleLine = cells.singleLine,
        labelFont = cells.font ?: prefs.labelFont,
        labelColor = cells.color ?: prefs.labelColor
    )

    // Each surface's labels where they differ from the home screen's; the
    // dock always says its lines, as it has its own default.
    private fun labels(prefs: LauncherPrefs, desktop: Cells?, surfaces: List<Pair<LabelContext, Cells?>>): String {
        var config = LabelConfig.decode(prefs.labelConfig)
        surfaces.forEach { (context, cells) ->
            if (cells == null) return@forEach
            val override = LabelOverride(
                size = cells.size.takeIf { it != desktop?.size },
                font = cells.font?.takeIf { it != desktop?.font }?.name,
                shadow = cells.shadow.takeIf { it != desktop?.shadow },
                singleLine = cells.singleLine.takeIf { context == LabelContext.DOCK || it != desktop?.singleLine }
            )
            config = config.with(context, override)
        }
        return config.encode()
    }

    private fun drawer(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs = prefs.copy(
        drawerStyle = DRAWER_STYLES[nova["drawer_style"]] ?: prefs.drawerStyle,
        drawerTransition = DRAWER_TRANSITIONS[nova["drawer_animation"]] ?: prefs.drawerTransition,
        drawerTabBar = DrawerTabBar.entries.firstOrNull { it.name == nova["drawer_tabbar_position"] }
            ?: prefs.drawerTabBar,
        drawerPageEffect = ScrollEffect.entries.firstOrNull { it.name == nova["drawer_scroll_effect"] }
            ?: prefs.drawerPageEffect,
        drawerPaddingH = DRAWER_SIDE_MARGIN_DP,
        drawerEvenRows = true,
        // Off as in the reference, whose backup has no entry for it.
        drawerAutoKeyboard = false,
        drawerFastScroller = nova["drawer_fastscroll"]?.toBooleanStrictOrNull() ?: prefs.drawerFastScroller,
        drawerFoldersFirst = nova["drawer_folders_before_apps"]?.toBooleanStrictOrNull() ?: prefs.drawerFoldersFirst,
        drawerAutoClose = nova["drawer_autoclose"]?.toBooleanStrictOrNull() ?: prefs.drawerAutoClose,
        drawerFrequentRow = nova["drawer_predictive_apps"]?.toBooleanStrictOrNull() ?: prefs.drawerFrequentRow,
        drawerWorkTab = nova["drawer_work_tab"]?.toBooleanStrictOrNull() ?: prefs.drawerWorkTab,
        smartFolders = nova["drawer_smart_folders"]?.toBooleanStrictOrNull() ?: prefs.smartFolders
    ).let { drawerSearch(it, nova) }.let { searchWindowCorners(it, nova) }

    private fun drawerSearch(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs = prefs.copy(
        searchWindowMode = SearchWindowMode.WINDOW.takeIf { nova["immersive_drawer_search"] == "false" }
            ?: prefs.searchWindowMode,
        searchBarConfig = drawerSearchBar(prefs, nova),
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
    private fun drawerSearchBar(prefs: LauncherPrefs, nova: Map<String, String>): String {
        val placement = DRAWER_BARS[nova["drawer_searchbar_position"]] ?: return prefs.searchBarConfig
        val bars = SearchBarConfig.decode(prefs.searchBarConfig)
        return bars.copy(drawer = bars.drawer.copy(placement = placement.name)).encode()
    }

    // The home button's second press, when the backup names one of the launcher's
    // own actions the button offers, and whether it needs the default page.
    private fun homeButton(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val extras = IntentText.parse(nova["home_button_intent"])?.extras.orEmpty()
        val action = extras[LayoutConverter.OWN_ACTION]
            ?.let { LayoutConverter.ownAction(it, extras[LayoutConverter.PAGE_NUMBER]) }
            ?.let(ActionShortcut::decode)?.action
            ?.takeIf { it in HomeButtonAction.choices }
        val stored = action?.let { GestureDefaults.encodeBinding(GestureBinding(it)) }
        return prefs.copy(
            homeButtonAction = stored ?: prefs.homeButtonAction,
            homeButtonOnMainPage = nova["home_button_action_default_page_only"]?.toBooleanStrictOrNull()
                ?: prefs.homeButtonOnMainPage
        )
    }

    // The window: "mode:alpha:color:radius:shadow:name:columns:rows:scroll:...";
    // the icon: "shape:style:...". The icon's plate takes the window's colour.
    private fun folders(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val window = nova["folder_window_config"]?.split(':') ?: return prefs
        val radius = window.getOrNull(WINDOW_RADIUS)?.toFloatOrNull()
        val styles = StyleConfig.decode(prefs.styleConfig)
        val style = FOLDER_STYLES[nova["folder_icon_config"]?.split(':')?.getOrNull(1)]
        return prefs.copy(
            folderPreviewStyle = style ?: prefs.folderPreviewStyle,
            folderMatchWindowColor = true,
            folderMode = FolderMode.WINDOW.takeIf { window.firstOrNull() == "WINDOW" } ?: prefs.folderMode,
            folderShadow = window.getOrNull(WINDOW_SHADOW)?.toBooleanStrictOrNull() ?: prefs.folderShadow,
            folderShowName = window.getOrNull(WINDOW_NAME)?.toBooleanStrictOrNull() ?: prefs.folderShowName,
            folderScroll = FolderScroll.entries.firstOrNull { it.name == window.getOrNull(WINDOW_SCROLL) }
                ?: prefs.folderScroll,
            styleConfig = radius?.let {
                val style = styles.styleFor(SurfaceId.FOLDER).copy(cornerRadii = List(CORNERS) { radius })
                styles.with(SurfaceId.FOLDER, style).encode()
            } ?: prefs.styleConfig
        )
    }

    // Nova has no swipe marks on icons. Its backup keeps the width margin
    // alone; the height margin it shows beside it is off by default.
    private fun home(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val bars = SearchBarConfig.decode(prefs.searchBarConfig)
        return prefs.copy(
            desktopPaddingH = 0.takeIf { nova["desktop_width_margin"] == NONE } ?: prefs.desktopPaddingH,
            desktopPaddingV = 0,
            iconSwipeIndicator = false,
            scrollEffect = ScrollEffect.entries.firstOrNull { it.name == nova["scroll_effect"] } ?: prefs.scrollEffect,
            wallpaperScroll = nova["wallpaper_scrolling"]?.let { it == "ON" } ?: prefs.wallpaperScroll,
            pageIndicatorStyle = IndicatorStyle.entries.firstOrNull { it.name == nova["desktop_scroll_indicator"] }
                ?: prefs.pageIndicatorStyle,
            infiniteScroll = nova["desktop_infinite_scroll"]?.toBooleanStrictOrNull() ?: prefs.infiniteScroll,
            dockEnabled = nova["dock_enable"]?.toBooleanStrictOrNull() ?: prefs.dockEnabled,
            widgetCornerRadius = nova["widget_corner_radius"]?.toIntOrNull()?.let(Pref.widgetCornerRadius::clamped)
                ?: prefs.widgetCornerRadius,
            searchBarConfig = if (nova["searchbar_placement"] == NONE) {
                bars.copy(desktop = bars.desktop.copy(placement = NONE)).encode()
            } else {
                prefs.searchBarConfig
            }
        )
    }

    // One surface's "scale:labels:size:color:shadow:font:single line:match home".
    private class Cells private constructor(parts: List<String>, val scale: Float, val size: Int) {
        val labels = parts[1].toBoolean()
        val color = color(parts[COLOR])
        val shadow = parts[SHADOW].toBoolean()
        val font = FONTS[parts[FONT]]
        val singleLine = parts[SINGLE_LINE].toBoolean()
        val matchDesktop = parts[MATCH].toBoolean()

        companion object {
            fun parse(raw: String?): Cells? {
                val parts = raw?.split(':') ?: return null
                val scale = parts.getOrNull(0)?.toFloatOrNull()
                val size = parts.getOrNull(2)?.toFloatOrNull()
                return if (parts.size < FIELDS || scale == null || size == null) {
                    null
                } else {
                    Cells(parts, scale, size.roundToInt())
                }
            }

            // A color as "#rrggbb", "#aarrggbb" or a signed whole number.
            // White is what labels on the wallpaper have anyway; a number
            // with no alpha names one of Nova's theme colors, not a color.
            private fun color(raw: String): String? {
                val hex = raw.takeIf { it.startsWith("#") }?.drop(1)?.takeIf { it.length == RGB || it.length == ARGB }
                val argb = if (hex != null) {
                    hex.toLongOrNull(HEX)?.let { if (hex.length == RGB) it or OPAQUE else it }?.toInt()
                } else {
                    raw.toIntOrNull()?.takeIf { it ushr ALPHA_SHIFT != 0 }
                }
                return argb?.takeIf { it != WHITE }?.let { "#%08X".format(it) }
            }

            private const val FIELDS = 8
            private const val COLOR = 3
            private const val SHADOW = 4
            private const val FONT = 5
            private const val SINGLE_LINE = 6
            private const val MATCH = 7
            private const val RGB = 6
            private const val ARGB = 8
            private const val HEX = 16
            private const val OPAQUE = 0xFF000000L
            private const val ALPHA_SHIFT = 24
            private const val WHITE = -1
            private val FONTS = mapOf(
                "sans-serif" to LabelFont.DEFAULT,
                "sans-serif-condensed" to LabelFont.CONDENSED,
                "serif" to LabelFont.SERIF,
                "monospace" to LabelFont.MONOSPACE
            )
        }
    }

    private const val NONE = "NONE"
    private const val WINDOW_RADIUS = 3
    private const val WINDOW_SHADOW = 4
    private const val WINDOW_NAME = 5
    private const val WINDOW_SCROLL = 8
    private const val CORNERS = 4
    // The drawer's own margin at each side, which the backup has no setting for.
    private const val DRAWER_SIDE_MARGIN_DP = 8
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
    private val FOLDER_STYLES = mapOf("RADIAL_5" to FolderPreviewStyle.RADIAL)
}
