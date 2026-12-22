package com.supernova.launcher.data.imports

import com.supernova.launcher.data.CornerCut
import com.supernova.launcher.data.CustomShapeSpec
import com.supernova.launcher.data.DOCK_MARGIN_DEFAULT_DP
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.data.ReshapeLegacy
import com.supernova.launcher.ui.DockBgStyle
import com.supernova.launcher.ui.FolderMode
import com.supernova.launcher.ui.FolderPreviewStyle
import com.supernova.launcher.ui.FolderScroll
import com.supernova.launcher.ui.HomeOrientation
import com.supernova.launcher.ui.IndicatorStyle
import com.supernova.launcher.ui.LabelConfig
import com.supernova.launcher.ui.LabelContext
import com.supernova.launcher.ui.LabelFont
import com.supernova.launcher.ui.LabelOverride
import com.supernova.launcher.ui.LaunchAnimation
import com.supernova.launcher.ui.ScrollEffect
import com.supernova.launcher.ui.StatusBarIcons
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.WallpaperScrollMode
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
        out = NovaInteraction.applied(dock(NovaIconShape.applied(icons(out, nova), nova), nova), nova)
        out = NovaPopup.applied(nova, out)
        out = NovaSearch.applied(NovaDrawerLook.applied(out, nova), nova)
        out = NovaBadges.applied(nova, home(folders(folderIcon(out, nova), nova), nova))
        return NovaColors.applied(nova, NovaFeed.applied(nova, out))
    }

    // Legacy icons stay as they are or are reshaped, and sized to the others.
    private fun icons(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs = prefs.copy(
        reshapeLegacy = ReshapeLegacy.entries.firstOrNull { it.name == nova["adaptive_icon_reshape"] }?.name
            ?: prefs.reshapeLegacy,
        iconNormalization = nova["icon_normalization"]?.toBooleanStrictOrNull() ?: prefs.iconNormalization,
        adaptiveIconAnimations = nova["adaptive_icon_anim"]?.toBooleanStrictOrNull() ?: true,
        iconShadow = nova["icon_normalization_shadows"]?.toBooleanStrictOrNull() ?: true,
        iconPack = nova["theme_icon_pack"]?.let(ICON_PACK::find)?.groupValues?.get(1).orEmpty(),
        iconPackAutogen = nova["icon_theme_masking"]?.toBooleanStrictOrNull() ?: true
    )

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
            val shadowed = context.onWallpaper && desktop?.shadow == true
            val override = LabelOverride(
                size = cells.size.takeIf { it != desktop?.size },
                font = cells.font?.takeIf { it != desktop?.font }?.name,
                shadow = cells.shadow.takeIf { it != shadowed },
                singleLine = cells.singleLine.takeIf { context == LabelContext.DOCK || it != desktop?.singleLine }
            )
            config = config.with(context, override)
        }
        return config.encode()
    }

    // "shape:style:..."
    private fun folderIcon(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val icon = nova["folder_icon_config"]?.split(':') ?: return prefs
        return prefs.copy(
            folderPreviewStyle = FOLDER_STYLES[icon.getOrNull(1)] ?: prefs.folderPreviewStyle,
            folderIconShape = NovaIconShape.folderPlate(icon.first()) ?: prefs.folderIconShape
        )
    }

    // "mode:alpha:color:radius:shadow:name:rows:columns:scroll:...". The
    // icon's plate takes the window's colour.
    // Its grid and bottom alignment are only the full-screen mode's: a window sizes itself.
    private fun folders(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val window = nova["folder_window_config"]?.split(':') ?: return prefs
        val radius = window.getOrNull(WINDOW_RADIUS)?.toFloatOrNull()
        val styles = StyleConfig.decode(prefs.styleConfig)
        val mode = FolderMode.entries.firstOrNull { it.name == window.firstOrNull() } ?: prefs.folderMode
        val immersive = mode == FolderMode.IMMERSIVE
        // One stored flag is the window's shadow, or the full-screen card's background.
        val shadowOrCard = window.getOrNull(WINDOW_SHADOW)?.toBooleanStrictOrNull()
        val rows = window.getOrNull(WINDOW_ROWS)?.toIntOrNull()?.let(Pref.folderRows::clamped)
        val alignBottom = window.getOrNull(WINDOW_ALIGN_BOTTOM)?.toBooleanStrictOrNull()
        return prefs.copy(
            folderMatchWindowColor = true,
            folderMode = mode,
            folderColumns = if (immersive) {
                window.getOrNull(WINDOW_COLUMNS)?.toIntOrNull()?.let(Pref.folderColumns::clamped) ?: prefs.folderColumns
            } else {
                0
            },
            folderRows = rows?.takeIf { immersive } ?: prefs.folderRows,
            folderShadow = shadowOrCard?.takeUnless { immersive } ?: prefs.folderShadow,
            folderCardBackground = shadowOrCard?.takeIf { immersive } ?: prefs.folderCardBackground,
            folderAlignBottom = alignBottom?.takeIf { immersive } ?: prefs.folderAlignBottom,
            folderShowName = window.getOrNull(WINDOW_NAME)?.toBooleanStrictOrNull() ?: prefs.folderShowName,
            folderScroll = FolderScroll.entries.firstOrNull { it.name == window.getOrNull(WINDOW_SCROLL) }
                ?: prefs.folderScroll,
            styleConfig = radius?.let {
                val style = styles.styleFor(SurfaceId.FOLDER).copy(cornerRadii = List(CORNERS) { radius })
                styles.with(SurfaceId.FOLDER, style).encode()
            } ?: prefs.styleConfig
        )
    }

    // Nova has no swipe marks on icons. Its margins are named steps, each the
    // same in width and height; a backup that names none has the default, None.
    private fun home(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val bars = SearchBarConfig.decode(prefs.searchBarConfig)
        return prefs.copy(
            desktopPaddingH = margin(nova["desktop_width_margin"]) ?: 0,
            desktopPaddingV = margin(nova["desktop_height_margin"]) ?: 0,
            iconSwipeIndicator = false,
            darkStatusIcons = STATUS_ICONS[nova["notification_bar_dark_icons"]] ?: StatusBarIcons.WALLPAPER,
            desktopLocked = nova["desktop_lock"]?.toBooleanStrictOrNull() ?: false,
            autoAddApps = nova["auto_add_shortcuts"]?.toBooleanStrictOrNull() ?: false,
            scrollEffect = ScrollEffect.fromImport(nova["scroll_effect"]) ?: prefs.scrollEffect,
            wallpaperScrollMode = WALLPAPER_SCROLLING[nova["wallpaper_scrolling"]]?.name ?: prefs.wallpaperScrollMode,
            launchAnimation = LAUNCH_ANIMATIONS[nova["activity_animation"]] ?: prefs.launchAnimation,
            homeOrientation = ORIENTATIONS[nova["screen_orientation"]] ?: prefs.homeOrientation,
            pageIndicatorStyle = INDICATORS[nova["desktop_scroll_indicator"]] ?: prefs.pageIndicatorStyle,
            infiniteScroll = nova["desktop_infinite_scroll"]?.toBooleanStrictOrNull() ?: prefs.infiniteScroll,
            widgetCornerRadius = nova["widget_corner_radius"]?.toIntOrNull()?.let(Pref.widgetCornerRadius::clamped)
                ?: prefs.widgetCornerRadius,
            searchBarConfig = NovaSearchBar.applied(nova, bars).encode()
        )
    }

    // "on:{{percent:shape}x4:...}:padding:draw behind the navigation bar", the
    // corners being top left, top right, bottom right, bottom left.
    private class DockBackground(raw: String) {
        private val fields = checkNotNull(DOCK_BACKGROUND.matchEntire(raw)).groupValues
        val style = if (fields[ON_FIELD] == "true") DockBgStyle.ON else DockBgStyle.NONE
        private val found = CORNER.findAll(fields[CORNERS_FIELD]).take(CORNERS).map { it.groupValues }.toList()
        val corners = CustomShapeSpec(
            radii = found.map { it[1].toInt() },
            cuts = found.map { (CORNER_CUTS[it[2]] ?: CornerCut.ROUND).name }
        ).sanitized()
        val padded = fields[PADDING_FIELD] != "0"
        val behindNav = fields[BEHIND_NAV_FIELD] == "true"

        companion object {
            fun parse(raw: String?): DockBackground? =
                raw?.takeIf { DOCK_BACKGROUND.matches(it) }?.let(::DockBackground)
        }
    }

    private fun dock(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val background = DockBackground.parse(nova["dock_background"])
        val pages = nova["dock_pages_count"]?.toIntOrNull()?.let(Pref.dockPages::clamped) ?: 0
        return prefs.copy(
            dockEnabled = nova["dock_enable"]?.toBooleanStrictOrNull() ?: prefs.dockEnabled,
            dockPages = maxOf(prefs.dockPages, pages),
            dockInfiniteScroll = nova["dock_infinite_scroll"]?.toBooleanStrictOrNull() ?: prefs.dockInfiniteScroll,
            dockClosed = false,
            dockOverlay = nova["dock_overlay"]?.toBooleanStrictOrNull() ?: prefs.dockOverlay,
            dockAutoClose = nova["dock_autoclose"]?.toBooleanStrictOrNull() ?: prefs.dockAutoClose,
            dockRememberPosition = nova["dock_remember_position"]?.toBooleanStrictOrNull()
                ?: prefs.dockRememberPosition,
            dockPaddingH = dockWidthMargin(nova["dock_width_margin"]),
            dockPaddingV = margin(nova["dock_height_margin"]) ?: DOCK_MARGIN_DEFAULT_DP,
            dockBgStyle = background?.style ?: prefs.dockBgStyle,
            dockBgCorners = background?.corners?.encode() ?: prefs.dockBgCorners,
            dockBgPadding = background?.padded ?: prefs.dockBgPadding,
            dockBgBehindNav = background?.behindNav ?: prefs.dockBgBehindNav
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
            // White is the default, left automatic so labels on the wallpaper
            // can turn dark and those on a panel follow it; a number with no alpha
            // names one of Nova's theme colors, not a color.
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
                "sans-serif-medium" to LabelFont.MEDIUM,
                "sans-serif-condensed" to LabelFont.CONDENSED,
                "sans-serif-light" to LabelFont.LIGHT,
                "serif" to LabelFont.SERIF,
                "monospace" to LabelFont.MONOSPACE
            )
        }
    }

    private const val NONE = "NONE"
    // A margin's name in dp: None, then steps of 4dp up to Large, Extra large
    // at 6 steps. The dock's width margin is the same step and a half over
    // (Auto is None on a phone).
    private val MARGIN_STEPS = listOf("NONE", "SMALL", "MEDIUM", "XMEDIUM", "LARGE")

    private fun margin(name: String?): Int? =
        when (name) {
            "XLARGE" -> XLARGE_STEPS * MARGIN_STEP_DP
            else -> MARGIN_STEPS.indexOf(name).takeIf { it >= 0 }?.times(MARGIN_STEP_DP)
        }

    private fun dockWidthMargin(name: String?): Int = margin(name.takeUnless { it == "AUTO" }) ?: 0

    private const val MARGIN_STEP_DP = 4
    private const val XLARGE_STEPS = 6
    private const val WINDOW_RADIUS = 3
    private const val WINDOW_SHADOW = 4
    private const val WINDOW_NAME = 5
    private const val WINDOW_ROWS = 6
    private const val WINDOW_COLUMNS = 7
    private const val WINDOW_SCROLL = 8
    private const val WINDOW_ALIGN_BOTTOM = 10
    private const val CORNERS = 4
    private val FOLDER_STYLES = mapOf(
        "GRID" to FolderPreviewStyle.GRID,
        "GRID_9" to FolderPreviewStyle.GRID_3X3,
        "RADIAL_5" to FolderPreviewStyle.RADIAL,
        "RADIAL_9" to FolderPreviewStyle.RADIAL_DENSE,
        "STACK" to FolderPreviewStyle.STACK,
        "FAN" to FolderPreviewStyle.FAN,
        "LINE" to FolderPreviewStyle.LINE
    )
    private const val ON_FIELD = 1
    private const val CORNERS_FIELD = 2
    private const val PADDING_FIELD = 3
    private const val BEHIND_NAV_FIELD = 4
    private val DOCK_BACKGROUND = Regex("""(true|false):\{(.*)\}:(\d+):(true|false)""")
    // "label:kind:package:...", with no package for the system's icons.
    private val ICON_PACK = Regex(""":[A-Z]+:([\w.]+):""")
    internal val CORNER = Regex("""\{(\d+):([A-Z]+)\}""")
    internal val CORNER_CUTS = mapOf(
        "ROUND" to CornerCut.ROUND, "SQUIRCLE" to CornerCut.SQUIRCLE, "CROP" to CornerCut.CUT
    )
    private val LAUNCH_ANIMATIONS = mapOf(
        "SYSTEM" to LaunchAnimation.SYSTEM,
        "PSEUDO_PIE" to LaunchAnimation.ADAPTIVE_ICON,
        "CIRCLE" to LaunchAnimation.CIRCLE,
        "MARSHMALLOW" to LaunchAnimation.REVEAL,
        "SLIDE_UP" to LaunchAnimation.SLIDE_UP,
        "JELLYBEAN" to LaunchAnimation.ZOOM,
        "ICS" to LaunchAnimation.BLINK,
        "SLIDE" to LaunchAnimation.SLIDE_LEFT
    )
    private val WALLPAPER_SCROLLING = mapOf(
        "ON" to WallpaperScrollMode.ON, "DISABLED" to WallpaperScrollMode.OFF, "REVERSE" to WallpaperScrollMode.REVERSE
    )
    private val ORIENTATIONS = mapOf(
        "NOSENSOR" to HomeOrientation.DEFAULT.name,
        "UNSPECIFIED" to HomeOrientation.AUTO_ROTATE.name,
        "PORTRAIT" to HomeOrientation.PORTRAIT.name,
        "LANDSCAPE" to HomeOrientation.LANDSCAPE.name
    )
    // Auto reads the wallpaper; On is dark icons (the light-bar look), Off light ones.
    private val STATUS_ICONS = mapOf(
        "AUTO" to StatusBarIcons.WALLPAPER,
        "ON" to StatusBarIcons.LIGHT,
        "OFF" to StatusBarIcons.DARK
    )
    private val INDICATORS = mapOf(
        NONE to IndicatorStyle.NONE,
        "DOT" to IndicatorStyle.DOTS,
        "CIRCLE" to IndicatorStyle.CIRCLE,
        "LINE" to IndicatorStyle.LINE
    )
}
