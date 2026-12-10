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

    private fun style(raw: String, bar: DesktopSearchBarConfig): DesktopSearchBarConfig {
        val fields = STYLE.matchEntire(raw)?.groupValues ?: return bar
        return bar.copy(
            wireframe = fields[WIREFRAME].toBoolean(),
            shadow = fields[SHADOW].toBoolean(),
            alpha = (fields[ALPHA].toInt(HEX) / OPAQUE).let { (it * PERCENT).roundToInt() / PERCENT },
            radius = (fields[RADIUS].toFloat() * DesktopSearchBarConfig.MAX_RADIUS).roundToInt(),
            logoMonochrome = fields[MONOCHROME].toBoolean(),
            logo = logo(fields[LOGO]).name,
            googleApp = fields[LOGO].contains(GOOGLE_SEARCH),
            chips = BUTTON.findAll(fields[BUTTONS_FIELD]).mapNotNull { BUTTONS[it.groupValues[1]] }
                .toList().reversed().map { it.name }
        )
    }

    private fun logo(raw: String): SearchBarLogo = when {
        raw.contains(MAGNIFIER) -> SearchBarLogo.SEARCH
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
