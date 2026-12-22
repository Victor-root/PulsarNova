package com.supernova.launcher.ui.settings

import android.content.Context
import androidx.annotation.StringRes
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.data.StoredPref
import com.supernova.launcher.ui.FeedSearchBarConfig
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.theme.SurfaceId

// The feed page's settings about the page itself: its colours, what is over
// the cards, and its search bar.
class FeedLookRows(
    private val context: Context,
    private val viewModel: LauncherViewModel,
    private val openStyle: (SurfaceId) -> Unit
) {

    fun page(): List<SettingItem> = listOf(
        SettingItem.StyleTarget(R.string.feed_colors, SurfaceId.FEED, { openStyle(SurfaceId.FEED) }),
        SettingItem.Header(R.string.group_layout),
        toggle(R.string.feed_show_frequent, Pref.feedShowFrequent, R.string.feed_show_frequent_summary) {
            it.feedShowFrequent
        },
        rows(R.string.feed_frequent_rows, Pref.feedFrequentRows) { it.feedFrequentRows }
            .waitsOn(R.string.feed_show_frequent) { !it.feedShowFrequent },
        toggle(R.string.drawer_frequent_shortcuts, Pref.feedShowShortcuts, R.string.feed_show_shortcuts_summary) {
            it.feedShowShortcuts
        },
        rows(R.string.feed_shortcut_rows, Pref.feedShortcutRows) { it.feedShortcutRows }
            .waitsOn(R.string.drawer_frequent_shortcuts) { !it.feedShowShortcuts },
        toggle(R.string.drawer_auto_keyboard, Pref.feedShowKeyboard, R.string.feed_show_keyboard_summary) {
            it.feedShowKeyboard
        }
    )

    fun searchBar(): List<SettingItem> = listOf(
        SettingItem.Header(R.string.feed_show_search),
        toggle(R.string.feed_show_search, Pref.feedShowSearch) { it.feedShowSearch }
    ) + listOf(
        SettingItem.StyleTarget(
            R.string.feed_search_bar_colors, SurfaceId.FEED_SEARCH_BAR, { openStyle(SurfaceId.FEED_SEARCH_BAR) }
        ),
        SettingItem.Slider(
            R.string.style_corner_radius, min = 0, max = FeedSearchBarConfig.MAX_RADIUS_PERCENT,
            get = { bar(it).radiusPercent },
            set = { value -> editBar { it.copy(radiusPercent = value) } },
            display = { context.getString(R.string.opacity_percent, it) }
        ),
        SettingItem.Toggle(
            R.string.search_bar_shadow,
            get = { bar(it).shadow },
            set = { on -> editBar { it.copy(shadow = on) } }
        )
    ).map { row -> row.waitsOn(R.string.feed_show_search) { !it.feedShowSearch } }

    private fun toggle(
        @StringRes title: Int,
        pref: StoredPref<Boolean>,
        @StringRes summary: Int = 0,
        get: (LauncherPrefs) -> Boolean
    ) = SettingItem.Toggle(title, get = get, set = { viewModel.set(pref, it) }, subtitle = summary)

    private fun rows(@StringRes title: Int, pref: StoredPref<Int>, get: (LauncherPrefs) -> Int) = SettingItem.Slider(
        title, min = 1, max = Pref.FEED_ROWS_MAX,
        get = get, set = { viewModel.set(pref, it) }, display = Int::toString
    )

    private fun bar(prefs: LauncherPrefs) = SearchBarConfig.decode(prefs.searchBarConfig).feed

    private fun editBar(change: (FeedSearchBarConfig) -> FeedSearchBarConfig) {
        val bars = SearchBarConfig.decode(viewModel.state.value.prefs.searchBarConfig)
        viewModel.set(Pref.searchBarConfig, bars.copy(feed = change(bars.feed)).encode())
    }
}
