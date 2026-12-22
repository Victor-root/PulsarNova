package com.supernova.launcher.ui

import com.supernova.launcher.AppFormat
import com.supernova.launcher.data.SearchWindowMode
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.runLogged
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Where the desktop search bar sits. PERSISTENT is the bottom bar that stays
// when the dock is off; TOP is pinned under the status bar on every page.
// WIDGET is declared ahead of its consumer (the workspace-widget placement
// arrives in a later phase) so configs written then decode now; settings
// never offers it yet.
enum class SearchBarPlacement {
    NONE, DOCK_ABOVE, DOCK_BELOW, PERSISTENT, TOP, WIDGET;

    companion object {
        fun fromName(name: String): SearchBarPlacement =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NONE
    }
}

// The buttons at a search bar's right end (SearchBarButtons), on the home
// bar in the order its config's chips list names them and in the drawer
// field in drawerActionButtons order. The home bar alone offers the last
// three; the others have them in no list.
enum class SearchBarChip {
    VOICE, ASSISTANT, DATE, PLAY_STORE, SETTINGS, APP_DRAWER, APP_SEARCH, LENS;

    companion object {
        fun fromName(name: String): SearchBarChip? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

// The icon on the home bar's left.
enum class SearchBarLogo {
    SEARCH, GOOGLE, APPS, APPS_FRAMED;

    companion object {
        fun fromName(name: String): SearchBarLogo = entries.firstOrNull { it.name == name } ?: SEARCH
    }
}

// How the Date button reads: an icon, or the day as text.
enum class SearchBarDate(val skeleton: String?) {
    ICON(null), MONTH_DAY(AppFormat.MONTH_DAY), MONTH_NAME_DAY("LLLLd"), NUMERIC("Md");

    companion object {
        fun fromName(name: String): SearchBarDate = entries.firstOrNull { it.name == name } ?: MONTH_DAY
    }
}

@Serializable
data class DesktopSearchBarConfig(
    // SearchBarPlacement name; tolerated free-form, unknown decodes as NONE.
    val placement: String = "NONE",
    // Pill corner radius in dp (0..22; 22 on the 44dp bar = full pill).
    val radius: Int = 22,
    // Background opacity 0..1.
    val alpha: Float = 1f,
    // Outline-only rendering: transparent fill, text-colored stroke.
    val wireframe: Boolean = false,
    val shadow: Boolean = false,
    // SearchBarChip names; unknown entries are ignored.
    val chips: List<String> = emptyList(),
    // Every button's row on the settings page, ticked or not, in the order
    // the user put them; chips are the ticked ones in that order. Empty
    // until the rows are first moved or ticked.
    val chipRows: List<String> = emptyList(),
    // SearchBarLogo name: the icon on the bar's left.
    val logo: String = "SEARCH",
    // The logo and the buttons in the bar's text colour, or in their own.
    val logoMonochrome: Boolean = true,
    // A tap on the bar opens the Google app, when the phone has it, in place
    // of this launcher's search.
    val googleApp: Boolean = false,
    // The Assistant button wears the Gemini mark.
    val assistantGemini: Boolean = false,
    // SearchBarDate name: how the Date button reads.
    val dateStyle: String = "MONTH_DAY",
    // The "Search" text beside the magnifier. The fresh bar has none.
    val hint: Boolean = true,
    // IconGlass name: the pill as the same glass the icons get - white
    // frost, or dark for Smoked. It takes the place of wireframe and shadow.
    val glass: String = "OFF"
) {
    // These field defaults are what a config that leaves a field out has
    // always meant, so a bar set up before a field existed keeps its look. A
    // fresh install starts on FRESH instead.
    companion object {
        // Half the bar's height: rounder than this is the same pill. A
        // radius saved when the bar was taller (up to 26) draws as it.
        const val MAX_RADIUS = 22

        // The outline of a wireframe bar, drawn in the bar's own colour.
        const val WIREFRAME_DP = 3

        // The bar as a fresh install shows it: under the dock, with a
        // shadow, the app search logo, Assistant on the right and no text.
        val FRESH = DesktopSearchBarConfig(
            placement = SearchBarPlacement.DOCK_BELOW.name,
            shadow = true,
            logo = SearchBarLogo.APPS.name,
            logoMonochrome = false,
            chips = listOf(SearchBarChip.ASSISTANT.name),
            hint = false
        )
    }
}

@Serializable
data class DrawerSearchBarConfig(
    // Whether the drawer's search field is shown at all. Kept alongside
    // placement for compat; HIDDEN placement and enabled=false mean the same.
    val enabled: Boolean = true,
    // Tapping the drawer field opens the global overlay instead of focusing
    // the local filter.
    val globalOnTap: Boolean = false,
    // DrawerBarPlacement name; "" derives from enabled (TOP or HIDDEN).
    val placement: String = "",
    // Box corner radius in dp; null keeps the stock outlined-box radius.
    // 24 on the 48dp field is a full pill, which is the default look.
    val radius: Int? = 24,
    // Solid filled box instead of the stock outline.
    val filled: Boolean = true,
    val shadow: Boolean = false,
    // SearchBarLogo name: the icon on the field's left, in the field's text
    // colour or in its own.
    val logo: String = "SEARCH",
    val logoMonochrome: Boolean = true,
    // The "Search" text in the empty field, as the home bar's hint.
    val hint: Boolean = true,
    // IconGlass name: the field as the icons' glass, as the home bar's
    // glass. It takes the place of the filled box and the outline.
    val glass: String = "OFF"
) {
    companion object {
        // Half the field's height; a radius saved against the 52dp field
        // draws as the same pill.
        const val MAX_RADIUS = 24

        // The field as a fresh install shows it: a shadow, and the app search
        // logo in its own colours.
        val FRESH = DrawerSearchBarConfig(shadow = true, logo = SearchBarLogo.APPS.name, logoMonochrome = false)
    }
}

@Serializable
data class FeedSearchBarConfig(
    val shadow: Boolean = false,
    // The corners, as a percentage of the bar's height: 50 is a full pill.
    val radiusPercent: Int = 25
) {
    companion object {
        const val MAX_RADIUS_PERCENT = 50
    }
}

// Where the drawer's search field sits (C7).
enum class DrawerBarPlacement {
    TOP, BOTTOM, HIDDEN;

    companion object {
        fun fromConfig(config: DrawerSearchBarConfig): DrawerBarPlacement {
            entries.firstOrNull { it.name.equals(config.placement, ignoreCase = true) }?.let { return it }
            return if (config.enabled) TOP else HIDDEN
        }
    }
}

// The whole search-bar document behind the searchBarConfig pref. "" decodes to
// the defaults: no desktop bar, and a drawer field that is visible, locally
// filtering, and drawn as a filled pill.
@Serializable
data class SearchBarConfig(
    val desktop: DesktopSearchBarConfig = DesktopSearchBarConfig(),
    val drawer: DrawerSearchBarConfig = DrawerSearchBarConfig(),
    val feed: FeedSearchBarConfig = FeedSearchBarConfig()
) {

    fun encode(): String = if (this == DEFAULT) "" else json.encodeToString(serializer(), this)

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
        }

        val DEFAULT = SearchBarConfig()

        fun decode(raw: String): SearchBarConfig =
            if (raw.isBlank()) DEFAULT
            else runLogged("read search bar settings") {
                json.decodeFromString(serializer(), raw)
            }.getOrDefault(DEFAULT)

        // Whether search opens its window rather than the drawer: in Window
        // style, or where the drawer's field can't be typed in, being hidden
        // or handing its taps to the window (#520).
        fun searchesInWindow(prefs: LauncherPrefs): Boolean {
            val drawer = decode(prefs.searchBarConfig).drawer
            return prefs.searchWindowMode == SearchWindowMode.WINDOW || drawer.globalOnTap ||
                DrawerBarPlacement.fromConfig(drawer) == DrawerBarPlacement.HIDDEN
        }
    }
}
