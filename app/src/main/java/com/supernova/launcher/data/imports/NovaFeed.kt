package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.ui.FeedSearchBarConfig
import com.supernova.launcher.ui.SearchBarConfig
import kotlin.math.roundToInt

// A .novabackup's feed page: whether it is there, what is over its cards, and
// its search bar, "enabled:radius:shadow" with the radius a share of the
// bar's height. A setting the backup does not state stays as it was.
internal object NovaFeed {

    fun applied(nova: Map<String, String>, prefs: LauncherPrefs): LauncherPrefs {
        fun flag(key: String, default: Boolean) = nova[key]?.toBooleanStrictOrNull() ?: default
        fun rows(key: String, default: Int) = nova[key]?.toIntOrNull()?.coerceIn(1, Pref.FEED_ROWS_MAX) ?: default
        val bar = nova["feed_page_searchbar_config"]?.split(':')?.takeIf { it.size == BAR_FIELDS }
        val bars = SearchBarConfig.decode(prefs.searchBarConfig)
        return prefs.copy(
            feedEnabled = flag("nova_now", prefs.feedEnabled),
            feedShowFrequent = flag("nova_now_predictive_apps", prefs.feedShowFrequent),
            feedFrequentRows = rows("nova_now_predictive_apps_rows", prefs.feedFrequentRows),
            feedShowShortcuts = flag("nova_now_predictive_shortcuts", prefs.feedShowShortcuts),
            feedShortcutRows = rows("nova_now_predictive_shortcuts_rows", prefs.feedShortcutRows),
            feedShowKeyboard = flag("nova_now_show_keyboard", prefs.feedShowKeyboard),
            feedEdgeSwipe = flag("google_now_bezel_swipe", prefs.feedEdgeSwipe),
            feedShowSearch = bar?.get(0)?.toBooleanStrictOrNull() ?: prefs.feedShowSearch,
            searchBarConfig = if (bar == null) prefs.searchBarConfig else bars.copy(feed = bar(bar)).encode()
        )
    }

    private fun bar(fields: List<String>): FeedSearchBarConfig {
        val default = FeedSearchBarConfig()
        return FeedSearchBarConfig(
            radiusPercent = fields[1].toFloatOrNull()?.let { (it * PERCENT).roundToInt() }
                ?.coerceIn(0, FeedSearchBarConfig.MAX_RADIUS_PERCENT) ?: default.radiusPercent,
            shadow = fields[2].toBoolean()
        )
    }

    private const val BAR_FIELDS = 3
    private const val PERCENT = 100
}
