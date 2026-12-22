package com.supernova.launcher.data.imports

import com.supernova.launcher.ui.DesktopSearchBarConfig
import com.supernova.launcher.ui.SearchBarChip
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.SearchBarDate
import com.supernova.launcher.ui.SearchBarLogo
import com.supernova.launcher.ui.SearchBarPlacement
import kotlin.math.roundToInt

// The desktop search bar of a .novabackup: its placement, the style
// "{wireframe:shadow:#aarrggbb:radius}:monochrome:{logo}:{buttons}" (a Google
// search logo is the bar opening the Google app), the date
// format and the Assistant icon. The colour's alpha is the bar's opacity, and
// the radius a share of the 22dp a full pill takes. The buttons come last
// first, as the bar draws them from the right.
internal object NovaSearchBar {

    fun applied(nova: Map<String, String>, bars: SearchBarConfig): SearchBarConfig {
        var bar = bars.desktop
        PLACEMENTS[nova["searchbar_placement"]]?.let { bar = bar.copy(placement = it.name) }
        nova["desktop_searchbar_style"]?.let { bar = style(it, bar) }
        nova["qsb_date_format"]?.let { bar = bar.copy(dateStyle = DATES[it]?.name ?: SearchBarDate.MONTH_DAY.name) }
        nova["searchbar_assist_icon"]?.let { bar = bar.copy(assistantGemini = it == GEMINI) }
        return bars.copy(desktop = bar)
    }

    // A search bar's style as a bar draws it: the outline, the shadow, the
    // opacity, the radius as a share of the bar's, the logo, its colours and
    // the buttons, first to last as they sit from the left.
    internal class BarStyle(private val fields: List<String>) {
        val wireframe: Boolean get() = fields[WIREFRAME].toBoolean()
        val shadow: Boolean get() = fields[SHADOW].toBoolean()
        val alpha: Float get() = (fields[ALPHA].toInt(HEX) / OPAQUE).let { (it * PERCENT).roundToInt() / PERCENT }
        val radiusShare: Float get() = fields[RADIUS].toFloat()
        val monochrome: Boolean get() = fields[MONOCHROME].toBoolean()
        val logo: SearchBarLogo get() = logo(fields[LOGO])
        val googleApp: Boolean get() = fields[LOGO].contains(GOOGLE_SEARCH)
        val chips: List<SearchBarChip>
            get() = BUTTON.findAll(fields[BUTTONS_FIELD]).mapNotNull { BUTTONS[it.groupValues[1]] }.toList().reversed()
    }

    internal fun parse(raw: String?): BarStyle? = raw?.let(STYLE::matchEntire)?.let { BarStyle(it.groupValues) }

    private fun style(raw: String, bar: DesktopSearchBarConfig): DesktopSearchBarConfig {
        val style = parse(raw) ?: return bar
        return bar.copy(
            wireframe = style.wireframe,
            shadow = style.shadow,
            alpha = style.alpha,
            radius = (style.radiusShare * DesktopSearchBarConfig.MAX_RADIUS).roundToInt(),
            logoMonochrome = style.monochrome,
            logo = style.logo.name,
            googleApp = style.googleApp,
            chips = style.chips.map { it.name }
        )
    }

    private fun logo(raw: String): SearchBarLogo = when {
        raw.contains(MAGNIFIER) -> SearchBarLogo.SEARCH
        raw.contains(FRAMED_SEARCH) -> SearchBarLogo.APPS_FRAMED
        raw.contains(GOOGLE_SEARCH) -> SearchBarLogo.GOOGLE
        else -> SearchBarLogo.APPS
    }

    private val STYLE = Regex(
        """\{(true|false):(true|false):#([0-9a-fA-F]{2})[0-9a-fA-F]{6}:([0-9.]+)\}:(true|false):(\{.+?\}):(\{.*\})"""
    )
    private val BUTTON = Regex("""\{([A-Z_]+)\}""")
    private const val WIREFRAME = 1
    private const val SHADOW = 2
    private const val ALPHA = 3
    private const val RADIUS = 4
    private const val MONOCHROME = 5
    private const val LOGO = 6
    private const val BUTTONS_FIELD = 7
    private const val GOOGLE_SEARCH = "GOOGLE_SEARCH"
    private const val MAGNIFIER = "ic_qsb_fatter_search"
    private const val FRAMED_SEARCH = "ic_pref_appsearch"
    private const val GEMINI = "GOOGLE_GEMINI"
    private const val HEX = 16
    private const val OPAQUE = 255f
    private const val PERCENT = 100f

    private val PLACEMENTS = mapOf(
        "NONE" to SearchBarPlacement.NONE,
        "DOCK_ABOVE_ICONS" to SearchBarPlacement.DOCK_ABOVE,
        "DOCK_BELOW_ICONS" to SearchBarPlacement.DOCK_BELOW,
        "PERSISTENT" to SearchBarPlacement.TOP,
        "WIDGET" to SearchBarPlacement.WIDGET
    )
    private val BUTTONS = mapOf(
        "VOICE_SEARCH" to SearchBarChip.VOICE,
        "ASSIST" to SearchBarChip.ASSISTANT,
        "PLAY_STORE" to SearchBarChip.PLAY_STORE,
        "APP_SEARCH" to SearchBarChip.APP_SEARCH,
        "APP_DRAWER" to SearchBarChip.APP_DRAWER,
        "DATE" to SearchBarChip.DATE,
        "GOOGLE_LENS" to SearchBarChip.LENS
    )
    private val DATES = mapOf(
        ":ICON" to SearchBarDate.ICON,
        "MMMMd" to SearchBarDate.MONTH_NAME_DAY,
        "Md" to SearchBarDate.NUMERIC
    )
}
