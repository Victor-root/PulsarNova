package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.theme.ColorSpec
import com.supernova.launcher.ui.theme.PaletteRole
import com.supernova.launcher.ui.theme.PaletteSourceMode
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import com.supernova.launcher.ui.theme.SurfaceStyle
import com.supernova.launcher.ui.theme.ToneRamp
import com.supernova.launcher.ui.theme.ThemeMode

// A .novabackup's colours as Supernova's: the day/night mode, the palette they
// are drawn from, and each surface's colours by day and by night.
internal object NovaColors {

    fun applied(nova: Map<String, String>, prefs: LauncherPrefs): LauncherPrefs {
        val mode = mode(nova, prefs)
        val day = surfaces(nova["color_scheme_day"])
        val night = surfaces(nova["color_scheme_night"])
        val styles = StyleConfig.decode(prefs.styleConfig).let { config ->
            // A folder's corners are the window's own setting, not a colour's.
            val withDay = day.entries.fold(config) { out, (id, style) ->
                out.with(id, style.copy(cornerRadii = out.styleFor(id).cornerRadii))
            }
            night.entries.fold(withDay) { out, (id, style) -> out.with(id, style, night = true) }
        }
        return mode.copy(styleConfig = styles.encode())
    }

    // Follow system, Light, Dark, Auto, or a Schedule of sunset and sunrise
    // that stays at their defaults, 22:00 and 6:00, while the backup is silent.
    private fun mode(nova: Map<String, String>, prefs: LauncherPrefs): LauncherPrefs {
        val themeMode = MODES[nova["night_mode"]] ?: prefs.themeMode
        val sunrise = nova["night_mode_custom_sunrise"]?.toIntOrNull() ?: DEFAULT_SUNRISE
        val sunset = nova["night_mode_custom_sunset"]?.toIntOrNull() ?: DEFAULT_SUNSET
        val palette = nova["color_palette_mode"]?.toIntOrNull()
        return prefs.copy(
            themeMode = themeMode,
            themeScheduleStart = if (themeMode == ThemeMode.SCHEDULE) sunset else prefs.themeScheduleStart,
            themeScheduleEnd = if (themeMode == ThemeMode.SCHEDULE) sunrise else prefs.themeScheduleEnd,
            paletteSource = when (palette) {
                null -> PaletteSourceMode.SYSTEM
                WALLPAPER_PALETTE -> PaletteSourceMode.WALLPAPER
                else -> PaletteSourceMode.CUSTOM
            },
            paletteSeed = palette?.takeIf { it != WALLPAPER_PALETTE }?.let { "#%06X".format(it and RGB_MASK) } ?: ""
        )
    }

    // The styles of the surfaces a block list names, by their slot in it.
    private fun surfaces(raw: String?): Map<SurfaceId, SurfaceStyle> {
        val blocks = blocks(raw)
        val styled = SLOTS.mapNotNull { (slot, id) -> blocks.getOrNull(slot)?.let { style(it) }?.let { id to it } }
        val home = blocks.getOrNull(SLOT_HOME)?.let { SurfaceId.HOME to SurfaceStyle(accent = spec(it[ACCENT])) }
        return (styled + listOfNotNull(home)).toMap()
    }

    // "{a:surface:text:accent:e:contrast:accentContrast}" per slot, the
    // unused ones empty, joined by colons: the numbers of the block, or null.
    internal fun blocks(raw: String?): List<List<Long>?> {
        val out = mutableListOf<List<Long>?>()
        var depth = 0
        val current = StringBuilder()
        fun close() {
            out += current.toString().trim('{', '}').split(':').mapNotNull { it.toLongOrNull() }
                .takeIf { current.isNotEmpty() && it.size == BLOCK_FIELDS }
            current.clear()
        }
        raw?.forEach { char ->
            when {
                char == ':' && depth == 0 -> close()
                else -> {
                    if (char == '{') depth++
                    if (char == '}') depth--
                    current.append(char)
                }
            }
        }
        if (raw != null) close()
        return out
    }

    private fun style(block: List<Long>): SurfaceStyle {
        val surface = block[SURFACE]
        val text = spec(block[TEXT])
        return SurfaceStyle(
            surface = spec(surface),
            text = text,
            accent = if (block[ACCENT] == AUTO) text else spec(block[ACCENT]),
            alpha = alpha(surface),
            minContrast = block[TEXT_CONTRAST].toInt().takeIf { it > 0 }
        )
    }

    // A colour as a style slot: a plain ARGB, a fixed one, or a tile of the
    // system palette. Automatic and the other text swatches are the default.
    internal fun spec(value: Long): ColorSpec = when {
        value < TOKEN -> ColorSpec(fixed = argb(value))
        value ushr TYPE_SHIFT == FIXED -> ColorSpec(fixed = argb(value))
        value ushr TYPE_SHIFT == TILE -> tile((value and TILE_MASK).toInt()) ?: ColorSpec()
        else -> ColorSpec()
    }

    // Opacity rides on the surface: the alpha of an ARGB, or of a palette tile.
    private fun alpha(value: Long): Float? =
        if (value < TOKEN || value ushr TYPE_SHIFT == TILE || value ushr TYPE_SHIFT == FIXED) {
            (value ushr ALPHA_SHIFT and ALPHA_MASK) / ALPHA_MAX
        } else {
            null
        }

    private fun argb(value: Long) = "#%08X".format(value and ARGB_MASK)

    // Tiles 0 to 35: three palettes of twelve tones, the primary, secondary
    // and tertiary. Android has no tone 5, so the tone 10 stands in for it.
    private fun tile(index: Int): ColorSpec? {
        val role = ROLES.getOrNull(index / TILES_PER_PALETTE) ?: return null
        return ColorSpec(role = role, tone = TONES[index % TILES_PER_PALETTE])
    }

    internal const val SURFACE = 1
    internal const val TEXT = 2
    private const val ACCENT = 3
    private const val TEXT_CONTRAST = 5
    private const val BLOCK_FIELDS = 7
    private const val TOKEN = 1L shl 32
    private const val TYPE_SHIFT = 56
    private const val TILE = 1L
    private const val AUTO = 4L shl TYPE_SHIFT
    private const val FIXED = 5L
    private const val TILE_MASK = 0xFFL
    private const val ALPHA_SHIFT = 24
    private const val ALPHA_MASK = 0xFFL
    private const val ALPHA_MAX = 255f
    private const val ARGB_MASK = 0xFFFFFFFFL
    private const val RGB_MASK = 0xFFFFFF
    private const val WALLPAPER_PALETTE = 1
    private const val DEFAULT_SUNRISE = 360
    private const val DEFAULT_SUNSET = 1320
    private const val TILES_PER_PALETTE = 12
    private const val SLOT_HOME = 1
    private const val SLOT_DRAWER = 2
    private const val SLOT_DOCK = 3
    private const val SLOT_FOLDERS = 4
    private const val SLOT_SEARCH_BAR = 5
    private const val SLOT_DRAWER_SEARCH_BAR = 6
    private const val SLOT_SEARCH_WINDOW = 7
    private const val SLOT_POPUP = 8
    private const val SLOT_FEED = 13
    private const val SLOT_FEED_SEARCH_BAR = 14

    private val MODES = mapOf(
        "DEFAULT" to ThemeMode.SYSTEM, "NEVER" to ThemeMode.LIGHT, "ALWAYS" to ThemeMode.DARK,
        "AUTO" to ThemeMode.AUTO, "CUSTOM" to ThemeMode.SCHEDULE
    )
    private val ROLES = listOf(PaletteRole.PRIMARY, PaletteRole.SECONDARY, PaletteRole.TERTIARY)
    private val TONES = ToneRamp.TONES.reversed().drop(1).take(TILES_PER_PALETTE - 1) + ToneRamp.TONES[1]

    // Slots of a block list, besides the Home screen's (its accent only): drawer, dock, folders, desktop
    // search bar, drawer search bar, search window, popup menu,
    // feed page, its search bar.
    private val SLOTS = mapOf(
        SLOT_DRAWER to SurfaceId.DRAWER, SLOT_DOCK to SurfaceId.DOCK, SLOT_FOLDERS to SurfaceId.FOLDER,
        SLOT_SEARCH_BAR to SurfaceId.SEARCH_BAR, SLOT_DRAWER_SEARCH_BAR to SurfaceId.DRAWER_SEARCH_BAR,
        SLOT_SEARCH_WINDOW to SurfaceId.SEARCH_WINDOW, SLOT_POPUP to SurfaceId.POPUP,
        SLOT_FEED to SurfaceId.FEED, SLOT_FEED_SEARCH_BAR to SurfaceId.FEED_SEARCH_BAR
    )
}
