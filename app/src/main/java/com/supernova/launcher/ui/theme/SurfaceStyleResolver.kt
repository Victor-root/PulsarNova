package com.supernova.launcher.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import androidx.core.graphics.ColorUtils
import com.supernova.launcher.R
import com.supernova.launcher.data.IconGlass
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.LabelStyler
import com.supernova.launcher.ui.SearchBarConfig

// The dock plate's primary tone unless picked: lighter by day, deeper by night.
private const val DOCK_TONE_DAY = 60
private const val DOCK_TONE_NIGHT = 30

private fun TonalPalette.dockPlate(night: Boolean): Int =
    tone(PaletteRole.PRIMARY, if (night) DOCK_TONE_NIGHT else DOCK_TONE_DAY)

// What the drawer, the folders, the menus, the search window and the search
// bars wear unless picked: tones of the palette, by day and by night.
private class DefaultColors(private val palette: TonalPalette, private val night: Boolean) {
    val sheet = tone(PaletteRole.SECONDARY, day = 99, dark = 10)
    val drawerBar = tone(PaletteRole.PRIMARY, day = 90, dark = 20)
    val desktopBar = if (night) drawerBar else tone(PaletteRole.SECONDARY, day = 90, dark = 90)
    val popup = if (night) drawerBar else sheet

    // The drawer's and the folders', then the others'.
    val sheetAccent = tone(PaletteRole.PRIMARY, day = 40, dark = 60)
    val accent = tone(PaletteRole.PRIMARY, day = 40, dark = 70)

    private fun tone(role: PaletteRole, day: Int, dark: Int): Int = palette.tone(role, if (night) dark else day)
}

// Final ints for one surface; the surface color carries its effective alpha.
class ResolvedSurface(
    val surface: Int,
    val text: Int,
    val accent: Int,
    // [topLeft, topRight, bottomRight, bottomLeft] in dp, or null for the
    // surface's built-in shape.
    val cornerRadiiDp: FloatArray?,
    // Whether the style picks the text color, rather than leaving it default.
    val textPicked: Boolean = false
)

class ResolvedStyles(
    private val surfaces: Map<SurfaceId, ResolvedSurface>,
    // The plate of Numeric notification badges unless picked.
    val numericBadge: Int
) {
    fun of(id: SurfaceId): ResolvedSurface = surfaces.getValue(id)
}

// Memoized (config, palette, night) -> ints resolution. Everything renders
// from plain ints through the existing guarded chrome paths, so resolution
// cost is paid once per config/palette/theme change, never per frame.
object Styles {

    // Bumped by the wallpaper-colors listener; forces re-resolution.
    @Volatile
    private var wallpaperGeneration = 0

    fun onWallpaperChanged() {
        wallpaperGeneration++
    }

    private data class Key(
        val config: String,
        val source: String,
        val seed: String,
        val night: Boolean,
        val accent: String,
        val drawerBgColor: String,
        val folderBgColor: String,
        val drawerAlpha: Float,
        val dockAlpha: Float,
        val themedIcons: Boolean,
        // The search bars' settings: whether each is glass.
        val bars: String,
        val generation: Int,
        // Android's palette itself. The wallpaper's signal can come before
        // the new one is in place, and what was resolved then from the old
        // one outlived it.
        val systemColors: List<Int>
    )

    private var cachedKey: Key? = null
    private var cachedStyles: ResolvedStyles? = null
    private var cachedPaletteKey: Key? = null
    private var cachedPalette: TonalPalette? = null

    // The Home surface's accent unless picked: the primary palette's tone 40.
    private const val ACCENT_TONE = 40
    // The feed page's colours unless picked, as tones of the palette.
    private const val FEED_TONE = 10
    private const val FEED_PLATE_TONE = 20
    private const val FEED_ACCENT_TONE = 70
    private const val FEED_ALPHA = 0.5f
    // Below this opacity (above 70% transparency) the drawer's labels and
    // text default to the wallpaper's light ones.
    const val SEE_THROUGH_ALPHA = 0.3f
    // The light theme's textPrimary, the dark text a light drawer gets in
    // either theme.
    const val DARK_TEXT = 0xFF11161D.toInt()

    fun isSeeThrough(alpha: Float): Boolean = alpha < SEE_THROUGH_ALPHA

    // The drawer's text with no text color set: read off the drawer's own
    // color, dark on a light one and light on a dark one whatever the
    // theme, or the wallpaper's (`onWallpaper`) when the drawer barely
    // covers it. Before, it followed the theme alone, so a dark drawer
    // color in light mode drew dark labels on it.
    fun drawerText(surfaceBase: Int, alpha: Float, onWallpaper: Int): Int =
        if (isSeeThrough(alpha)) onWallpaper else Contrast.readableOn(surfaceBase, DARK_TEXT, onWallpaper)

    private fun keyFor(context: Context, prefs: LauncherPrefs, night: Boolean) = Key(
        prefs.styleConfig, prefs.paletteSource.name, prefs.paletteSeed, night,
        prefs.accentColor.name, prefs.drawerBgColor, prefs.folderBgColor,
        prefs.drawerBgOpacity, prefs.dockBgOpacity, prefs.themedIcons, prefs.searchBarConfig,
        wallpaperGeneration, SystemColors.sample(context)
    )

    // One tone of the launcher's palette, for what is no surface's own.
    @Synchronized
    fun toned(asker: Context, prefs: LauncherPrefs, tone: PaletteTone): Int {
        val night = ThemeEngine.isNight(asker, prefs)
        val context = inMode(asker, night)
        return tone.of(paletteFor(context, prefs, keyFor(context, prefs, night)))
    }

    @Synchronized
    fun resolve(asker: Context, prefs: LauncherPrefs): ResolvedStyles {
        val night = ThemeEngine.isNight(asker, prefs)
        val context = inMode(asker, night)
        val key = keyFor(context, prefs, night)
        cachedStyles?.let { if (key == cachedKey) return it }

        val palette = paletteFor(context, prefs, key)
        val config = withThemedBars(StyleConfig.decode(prefs.styleConfig).forMode(night), prefs, night)
        val colors = DefaultColors(palette, night)
        val themeText = context.getColor(R.color.textPrimary)
        val onWallpaper = context.getColor(R.color.onWallpaper)

        fun resolved(
            id: SurfaceId,
            defaultSurface: Int,
            defaultText: Int,
            // null keeps defaultSurface's own alpha channel.
            defaultAlpha: Float?,
            defaultAccent: Int = colors.accent,
            // The default text for the surface's color and effective alpha,
            // in place of defaultText; null keeps defaultText.
            textFor: ((surfaceBase: Int, alpha: Float) -> Int)? = null
        ): ResolvedSurface {
            val style = config.styleFor(id)
            val surfaceBase = colorFor(style.surface, palette) ?: defaultSurface
            val alpha = style.alpha ?: defaultAlpha
            val surface = if (alpha != null) {
                ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24) or (surfaceBase and 0x00FFFFFF)
            } else {
                surfaceBase
            }
            val styledText = colorFor(style.text, palette)
            return ResolvedSurface(
                surface = surface,
                text = autoText(styledText, surfaceBase, alpha, textFor, style.minContrast)
                    ?: Contrast.ensure(styledText ?: defaultText, surfaceBase, style.minContrast),
                accent = colorFor(style.accent, palette) ?: defaultAccent,
                // Only the folder window has a radius, on the Folders page. One
                // an older Style tab stored for another surface goes unread.
                cornerRadiiDp = style.cornerRadii?.takeIf { id == SurfaceId.FOLDER }?.let { radii ->
                    FloatArray(4) { radii.getOrElse(it) { 0f } }
                },
                textPicked = styledText != null
            )
        }

        val drawerLegacy = LabelStyler.parseColor(prefs.drawerBgColor, colors.sheet)
        // The FOLDER surface colors the folder *window*, so its default is the
        // opaque sheet's; the translucent preview-plate default lives in
        // the plate drawable itself (folderMatchWindowColor pulls this color in
        // explicitly).
        val folderLegacy = LabelStyler.parseColor(prefs.folderBgColor, colors.sheet)
        val folderText = folderText(config.styleFor(SurfaceId.FOLDER), palette, folderLegacy, themeText, onWallpaper)

        val drawer = resolved(
            SurfaceId.DRAWER, drawerLegacy, themeText, prefs.drawerBgOpacity, colors.sheetAccent,
            textFor = readOff(onWallpaper)
        )

        val popup = resolved(SurfaceId.POPUP, colors.popup, themeText, null, textFor = readable(themeText))
        // The feed page and its cards are dark whatever the theme.
        fun onFeed(id: SurfaceId, role: PaletteRole, tone: Int, alpha: Float? = null) = resolved(
            id, palette.tone(role, tone), onWallpaper, alpha, palette.tone(PaletteRole.PRIMARY, FEED_ACCENT_TONE),
            textFor = readOff(onWallpaper)
        )

        val styles = ResolvedStyles(
            mapOf(
                SurfaceId.DRAWER to drawer,
                SurfaceId.DRAWER_SEARCH_BAR to resolved(
                    SurfaceId.DRAWER_SEARCH_BAR, colors.drawerBar, themeText, null, textFor = readOff(onWallpaper)
                ),
                SurfaceId.DOCK to resolved(SurfaceId.DOCK, palette.dockPlate(night), onWallpaper, prefs.dockBgOpacity),
                SurfaceId.FOLDER to resolved(SurfaceId.FOLDER, folderLegacy, folderText, null, colors.sheetAccent),
                SurfaceId.POPUP to popup,
                SurfaceId.CARDS to onFeed(SurfaceId.CARDS, PaletteRole.NEUTRAL, FEED_PLATE_TONE),
                SurfaceId.FEED to onFeed(SurfaceId.FEED, PaletteRole.SECONDARY, FEED_TONE, FEED_ALPHA),
                SurfaceId.FEED_SEARCH_BAR to
                    onFeed(SurfaceId.FEED_SEARCH_BAR, PaletteRole.SECONDARY, FEED_PLATE_TONE),
                SurfaceId.SEARCH_WINDOW to resolved(
                    SurfaceId.SEARCH_WINDOW, drawer.surface, drawer.text, null,
                    // On a colour of its own, the drawer's text may not suit.
                    textFor = readOff(onWallpaper)
                        .takeUnless { config.styleFor(SurfaceId.SEARCH_WINDOW).surface.isDefault }
                ),
                SurfaceId.SEARCH_BAR to resolved(
                    SurfaceId.SEARCH_BAR, colors.desktopBar, themeText, null, textFor = readOff(onWallpaper)
                ),
                SurfaceId.SETTINGS to resolved(
                    SurfaceId.SETTINGS, context.getColor(R.color.background), themeText, null,
                    ThemeEngine.accentColor(context, prefs.accentColor)
                ),
                SurfaceId.HOME to resolved(
                    SurfaceId.HOME, Color.TRANSPARENT, onWallpaper, null, palette.tone(PaletteRole.PRIMARY, ACCENT_TONE)
                )
            ),
            numericPlate(palette, night)
        )
        cachedKey = key
        cachedStyles = styles
        return styles
    }

    // The search bars match the themed icons until coloured themselves. Not
    // a glass one: it has no plate for the glyph's colour to be read on. As
    // the icons, Android 13 and up.
    private fun withThemedBars(config: StyleConfig, prefs: LauncherPrefs, night: Boolean): StyleConfig {
        if (!prefs.themedIcons || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return config
        val bars = SearchBarConfig.decode(prefs.searchBarConfig)
        return listOf(
            SurfaceId.SEARCH_BAR to bars.desktop.glass,
            SurfaceId.DRAWER_SEARCH_BAR to bars.drawer.glass
        ).filter { (_, glass) -> IconGlass.fromName(glass) == IconGlass.OFF }
            .fold(config) { styles, (bar, _) ->
                styles.with(bar, ThemedColors.barStyle(styles.styleFor(bar), themedIcons = true, night))
            }
    }

    // With no text color picked, the folder's text is read off its own
    // color, as the drawer's is: the theme's alone left a dark folder in
    // light mode with a dark title. A see-through folder keeps the theme's:
    // its color says little about what the text is read on.
    private fun folderText(
        style: SurfaceStyle,
        palette: TonalPalette,
        defaultSurface: Int,
        themeText: Int,
        onWallpaper: Int
    ): Int {
        val base = colorFor(style.surface, palette) ?: defaultSurface
        val alpha = style.alpha ?: (android.graphics.Color.alpha(base) / MAX_ALPHA)
        return if (isSeeThrough(alpha)) themeText else Contrast.readableOn(base, DARK_TEXT, onWallpaper)
    }

    private fun colorFor(spec: ColorSpec, palette: TonalPalette): Int? = when {
        spec.fixed != null -> runCatching { android.graphics.Color.parseColor(spec.fixed) }.getOrNull()
        spec.role != null && spec.tone != null -> palette.tone(spec.role, spec.tone)
        else -> null
    }

    private fun paletteFor(context: Context, prefs: LauncherPrefs, key: Key): TonalPalette {
        val paletteKey = key.copy(
            config = "", drawerBgColor = "", folderBgColor = "", drawerAlpha = 0f, dockAlpha = 0f,
            themedIcons = false, bars = ""
        )
        cachedPalette?.let { if (paletteKey == cachedPaletteKey) return it }
        val fallback = ThemeEngine.accentColor(context, prefs.accentColor)
        val palette = PaletteFactory.resolve(
            context, prefs.paletteSource, prefs.paletteSeed, fallback
        )
        cachedPaletteKey = paletteKey
        cachedPalette = palette
        return palette
    }
}

// `context` in the day or the night the styles are resolved for: a screen
// left in the background keeps the old one until it is made again, and
// what it resolved meanwhile was cached for every other.
private fun inMode(context: Context, night: Boolean): Context {
    val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    val now = context.resources.configuration.uiMode
    if (now and Configuration.UI_MODE_NIGHT_MASK == mode) return context
    return context.createConfigurationContext(
        Configuration(context.resources.configuration).apply {
            uiMode = (now and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
        }
    )
}

// A surface's text read off its own colour: the theme's text where that
// stands out from it, else the opposite shade, so a dark popup in the light
// theme gets light text and not the dark text lifted to a bluish grey.
private fun readable(themeText: Int): (Int, Float) -> Int = { base, _ ->
    if (Contrast.tone(themeText) < LIGHT_TONE) Contrast.readableOn(base, themeText, Color.WHITE)
    else Contrast.readableOn(base, Styles.DARK_TEXT, themeText)
}

private const val LIGHT_TONE = 50.0
private const val MAX_ALPHA = 255f

// A surface's default text from its color and effective alpha (`auto`),
// when it has one and the style sets no text color; null otherwise. It
// keeps the style's minimum contrast from the surface, except when it is
// read on the wallpaper the surface barely covers.
private fun autoText(
    styled: Int?,
    surfaceBase: Int,
    alpha: Float?,
    auto: ((surfaceBase: Int, alpha: Float) -> Int)?,
    minContrast: Int?
): Int? {
    if (styled != null || auto == null) return null
    val effective = alpha ?: (android.graphics.Color.alpha(surfaceBase) / MAX_ALPHA)
    val text = auto(surfaceBase, effective)
    return if (Styles.isSeeThrough(effective)) text else Contrast.ensure(text, surfaceBase, minContrast)
}

// Numeric notification badges' plate: white by night, by day the primary
// palette's tone 60, both a little see-through.
private const val NUMERIC_BADGE_TONE = 60
private const val NUMERIC_BADGE_ALPHA = 0xDC

private fun numericPlate(palette: TonalPalette, night: Boolean): Int = ColorUtils.setAlphaComponent(
    if (night) Color.WHITE else palette.tone(PaletteRole.PRIMARY, NUMERIC_BADGE_TONE), NUMERIC_BADGE_ALPHA
)

// The drawer's and the home bar's text, read off their own colour.
private fun readOff(onWallpaper: Int): (Int, Float) -> Int =
    { base, alpha -> Styles.drawerText(base, alpha, onWallpaper) }
