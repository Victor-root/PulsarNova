package com.supernova.launcher.themes

import androidx.annotation.StringRes
import com.supernova.launcher.R
import com.supernova.launcher.data.IconGlass
import com.supernova.launcher.data.IconShape
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.data.PrefWrite
import com.supernova.launcher.ui.FolderPreviewStyle
import com.supernova.launcher.ui.LabelFont
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.theme.AccentColor
import com.supernova.launcher.ui.theme.ColorSpec
import com.supernova.launcher.ui.theme.PaletteSourceMode
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import com.supernova.launcher.ui.theme.SurfaceStyle
import com.supernova.launcher.ui.theme.ThemeMode

// The colours a theme gives the launcher's surfaces, as #RRGGBB.
internal class ThemeColors(
    // The drawer and the folders.
    val surface: String,
    // The search fields and the long-press menu, a step off the surface.
    val raised: String,
    val accent: String,
    // How much of the wallpaper the drawer hides.
    val drawerAlpha: Float = 1f
)

// What a theme makes of the icons and the folders.
internal class ThemeIconLook(
    val shape: IconShape,
    val folders: FolderPreviewStyle,
    // Null leaves the font: a wider one can break the labels of a tight grid.
    val font: LabelFont? = null,
    val glass: IconGlass = IconGlass.OFF,
    val themed: Boolean = false
)

// The gallery's themes, in its order. Each is a bundle of settings the
// launcher already has, so Settings shows and changes all of it afterwards;
// the grid, the sizes, the gestures and what is on the pages stay as they
// are.
internal enum class LookTheme(
    @param:StringRes val labelRes: Int,
    val colors: ThemeColors,
    val mode: ThemeMode,
    private val accent: AccentColor,
    private val icons: ThemeIconLook,
    val wallpaper: ThemeWallpaper
) {
    PULSAR(
        R.string.theme_pulsar, ThemeColors("#303030", "#3C3C3C", "#E53935"), ThemeMode.AUTO,
        AccentColor.RED, ThemeIconLook(IconShape.SYSTEM, FolderPreviewStyle.RADIAL, LabelFont.CONDENSED),
        wallpaper = ThemeWallpaper(
            listOf(0xFF1A0B10.toInt(), 0xFF2B0D14.toInt(), 0xFF0B0709.toInt()),
            listOf(
                ThemeWallpaper.Light(0.78f, 0.3f, 1.05f, 0xE6B3131F.toInt()),
                ThemeWallpaper.Light(0.78f, 0.3f, 0.42f, 0xD9FF6A3D.toInt()),
                ThemeWallpaper.Light(0.05f, 0.95f, 0.9f, 0x66601018)
            ),
            ThemeWallpaper.Motif.Rings(0.78f, 0.3f, count = 13, color = 0x8CFFD9C7.toInt())
        )
    ),
    ABYSS(
        R.string.theme_abyss, ThemeColors("#0C1B33", "#16294A", "#4FB8F0"), ThemeMode.DARK,
        AccentColor.CYAN, ThemeIconLook(IconShape.CIRCLE, FolderPreviewStyle.GRID),
        wallpaper = ThemeWallpaper(
            listOf(0xFF0A1C3D.toInt(), 0xFF0E3A66.toInt(), 0xFF06101F.toInt()),
            listOf(
                ThemeWallpaper.Light(0.3f, 0.12f, 0.9f, 0x804FB8F0.toInt()),
                ThemeWallpaper.Light(0.95f, 0.45f, 0.7f, 0x5920C5C0)
            ),
            ThemeWallpaper.Motif.Ridges(
                listOf(0xFF14467A.toInt(), 0xFF0F3563.toInt(), 0xFF0A2447.toInt(), 0xFF06152C.toInt()), 0.46f, seed = 4
            )
        )
    ),
    DUNE(
        R.string.theme_dune, ThemeColors("#F5EADB", "#EAD9C2", "#B9561F"), ThemeMode.LIGHT,
        AccentColor.ORANGE, ThemeIconLook(IconShape.SQUIRCLE, FolderPreviewStyle.GRID),
        wallpaper = ThemeWallpaper(
            listOf(0xFFCF9C74.toInt(), 0xFFD98E5F.toInt(), 0xFF9C5532.toInt()),
            listOf(ThemeWallpaper.Light(0.7f, 0.22f, 0.75f, 0xB3FFE3B8.toInt())),
            ThemeWallpaper.Motif.Ridges(
                listOf(0xFFC27848.toInt(), 0xFFA95F36.toInt(), 0xFF8A4727.toInt(), 0xFF66311B.toInt()), 0.42f, seed = 11
            )
        )
    ),
    AURORA(
        R.string.theme_aurora, ThemeColors("#0E1A26", "#1C2E3E", "#5FE3B0", drawerAlpha = 0.8f), ThemeMode.DARK,
        AccentColor.TEAL, ThemeIconLook(IconShape.ROUNDED_SQUARE, FolderPreviewStyle.GRID, glass = IconGlass.FROSTED),
        wallpaper = ThemeWallpaper(
            listOf(0xFF081420.toInt(), 0xFF0F2434.toInt(), 0xFF0A1119.toInt()),
            listOf(ThemeWallpaper.Light(0.5f, 1.02f, 0.9f, 0x4D2A6E8C)),
            ThemeWallpaper.Motif.Curtains(
                listOf(0x997B5BE0.toInt(), 0x9946C7E0.toInt(), 0xB35FE3B0.toInt())
            )
        )
    ),
    INK(
        R.string.theme_ink, ThemeColors("#101010", "#222222", "#D6D6D6"), ThemeMode.DARK,
        AccentColor.BLUE, ThemeIconLook(IconShape.CIRCLE, FolderPreviewStyle.LINE, themed = true),
        wallpaper = ThemeWallpaper(
            listOf(0xFF2A2A2A.toInt(), 0xFF161616.toInt(), 0xFF050505.toInt()),
            listOf(ThemeWallpaper.Light(0.2f, 0.08f, 0.9f, 0x59FFFFFF)),
            ThemeWallpaper.Motif.Ridges(
                listOf(0xFF2C2C2C.toInt(), 0xFF202020.toInt(), 0xFF151515.toInt(), 0xFF0B0B0B.toInt()), 0.5f, seed = 23
            )
        )
    ),
    PETAL(
        R.string.theme_petal, ThemeColors("#FFF0F3", "#FADDE4", "#C93A66"), ThemeMode.LIGHT,
        AccentColor.PINK, ThemeIconLook(IconShape.PEBBLE, FolderPreviewStyle.STACK),
        wallpaper = ThemeWallpaper(
            listOf(0xFFE79AB0.toInt(), 0xFFC9728F.toInt(), 0xFF7E3B5E.toInt()),
            listOf(
                ThemeWallpaper.Light(0.2f, 0.2f, 0.8f, 0xA6FFD6C9.toInt()),
                ThemeWallpaper.Light(0.95f, 0.7f, 0.8f, 0x66A05BD0)
            ),
            ThemeWallpaper.Motif.Rings(0.2f, 0.2f, count = 9, color = 0x73FFFFFF)
        )
    ),
    CANOPY(
        R.string.theme_canopy, ThemeColors("#14261C", "#20382A", "#86C98C"), ThemeMode.DARK,
        AccentColor.GREEN, ThemeIconLook(IconShape.TEARDROP, FolderPreviewStyle.FAN),
        wallpaper = ThemeWallpaper(
            listOf(0xFF6E9C7E.toInt(), 0xFF3F7058.toInt(), 0xFF0D1F17.toInt()),
            listOf(ThemeWallpaper.Light(0.75f, 0.1f, 0.85f, 0x99E9F2B8.toInt())),
            ThemeWallpaper.Motif.Ridges(
                listOf(0xFF41735A.toInt(), 0xFF2C5A45.toInt(), 0xFF1C4233.toInt(), 0xFF0F2A20.toInt()), 0.34f, seed = 31
            )
        )
    ),
    MIST(
        R.string.theme_mist, ThemeColors("#EEF2F8", "#DCE4F0", "#2F62C4"), ThemeMode.LIGHT,
        AccentColor.BLUE, ThemeIconLook(IconShape.CIRCLE, FolderPreviewStyle.RADIAL),
        wallpaper = ThemeWallpaper(
            listOf(0xFF9DB4D3.toInt(), 0xFF7F9BC2.toInt(), 0xFF3E587F.toInt()),
            listOf(ThemeWallpaper.Light(0.25f, 0.15f, 0.8f, 0x99FFFFFF.toInt())),
            ThemeWallpaper.Motif.Ridges(
                listOf(0xFF7D99C0.toInt(), 0xFF6480AB.toInt(), 0xFF4B6793.toInt(), 0xFF344E78.toInt()), 0.44f, seed = 8
            )
        )
    );

    // `prefs` wearing this theme.
    fun on(prefs: LauncherPrefs): LauncherPrefs {
        val bars = SearchBarConfig.decode(prefs.searchBarConfig)
        return prefs.copy(
            iconShape = icons.shape,
            iconGlass = icons.glass,
            themedIcons = icons.themed,
            labelFont = icons.font ?: prefs.labelFont,
            folderPreviewStyle = icons.folders,
            folderIconShape = "",
            folderMatchWindowColor = true,
            themeMode = mode,
            accentColor = accent,
            paletteSource = PaletteSourceMode.CUSTOM,
            paletteSeed = colors.accent,
            styleConfig = styles(StyleConfig.decode(prefs.styleConfig)).encode(),
            searchBarConfig = bars.copy(
                desktop = bars.desktop.copy(glass = icons.glass.name),
                drawer = bars.drawer.copy(glass = icons.glass.name)
            ).encode()
        )
    }

    // The folder window keeps its own corners.
    private fun styles(current: StyleConfig): StyleConfig {
        val accent = ColorSpec(fixed = colors.accent)
        fun plate(color: String, alpha: Float = 1f) =
            SurfaceStyle(surface = ColorSpec(fixed = color), accent = accent, alpha = alpha, minContrast = MIN_CONTRAST)
        return StyleConfig(
            mapOf(
                SurfaceId.DRAWER to plate(colors.surface, colors.drawerAlpha),
                SurfaceId.DOCK to plate(colors.surface),
                SurfaceId.FOLDER to plate(colors.surface)
                    .copy(cornerRadii = current.styleFor(SurfaceId.FOLDER).cornerRadii),
                SurfaceId.SEARCH_WINDOW to plate(colors.surface),
                SurfaceId.SEARCH_BAR to plate(colors.raised),
                SurfaceId.DRAWER_SEARCH_BAR to plate(colors.raised),
                SurfaceId.POPUP to plate(colors.raised),
                SurfaceId.HOME to SurfaceStyle(accent = accent),
                SurfaceId.SETTINGS to SurfaceStyle(accent = accent)
            )
        )
    }

    companion object {
        private const val MIN_CONTRAST = 40

        // The theme `prefs` wear untouched, if any.
        fun of(prefs: LauncherPrefs): LookTheme? = entries.firstOrNull { it.on(prefs) == prefs }

        // Every setting a theme sets, as `prefs` have it.
        fun writes(prefs: LauncherPrefs): List<PrefWrite<*>> = listOf(
            PrefWrite(Pref.iconShape, prefs.iconShape),
            PrefWrite(Pref.iconGlass, prefs.iconGlass),
            PrefWrite(Pref.themedIcons, prefs.themedIcons),
            PrefWrite(Pref.labelFont, prefs.labelFont),
            PrefWrite(Pref.folderPreviewStyle, prefs.folderPreviewStyle),
            PrefWrite(Pref.folderIconShape, prefs.folderIconShape),
            PrefWrite(Pref.folderMatchWindowColor, prefs.folderMatchWindowColor),
            PrefWrite(Pref.themeMode, prefs.themeMode),
            PrefWrite(Pref.accentColor, prefs.accentColor),
            PrefWrite(Pref.paletteSource, prefs.paletteSource),
            PrefWrite(Pref.paletteSeed, prefs.paletteSeed),
            PrefWrite(Pref.styleConfig, prefs.styleConfig),
            PrefWrite(Pref.searchBarConfig, prefs.searchBarConfig)
        )
    }
}
