package com.supernova.launcher.tv

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supernova.launcher.R

// The settings' pages, in the order they are listed.
internal enum class TvSettingsPage(@param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    DISPLAY(R.string.tv_pref_display, R.drawable.ic_tv_display),
    ROWS(R.string.tv_page_rows, R.drawable.ic_tv_rows),
    NOTICES(R.string.tv_notices_title, R.drawable.ic_tv_bell),
    REMOTE(R.string.tv_pref_remote, R.drawable.ic_tv_remote),
    PERFORMANCE(R.string.tv_page_performance, R.drawable.ic_tv_speed),
    HOME(R.string.tv_pref_default, R.drawable.ic_tv_home);

    fun note(state: TvHomeState): Int = when (this) {
        DISPLAY -> R.string.tv_page_display_note
        ROWS -> R.string.tv_page_rows_note
        NOTICES -> R.string.tv_page_notices_note
        REMOTE -> if (TvRecents.available()) R.string.tv_page_remote_note else R.string.tv_page_remote_note_keys
        PERFORMANCE -> R.string.tv_page_performance_note
        HOME -> if (state.setup.held) R.string.tv_setup_done else R.string.tv_setup_not_yet
    }
}

// Where the settings are: the page on screen, null on the list of them, and
// the focus on each.
internal class TvSettingsPlace {

    var page by mutableStateOf<TvSettingsPage?>(null)
        private set
    private val focus = mutableStateMapOf<Int, Int>()
    var index: Int
        get() = indexOn(page)
        set(value) {
            focus[page?.ordinal ?: LIST] = value
        }

    fun indexOn(page: TvSettingsPage?): Int = focus[page?.ordinal ?: LIST] ?: 0

    fun reset() {
        focus.clear()
        page = null
    }

    fun open(next: TvSettingsPage) {
        page = next
        index = 0
    }

    // Back to the list, on the page just left.
    fun leavePage() {
        page = null
    }

    private companion object {
        const val LIST = -1
    }
}

// What each page holds.
internal object TvSettingsPages {

    private val optionsKeyLabels = listOf(
        R.string.tv_action_menu, R.string.tv_action_info, R.string.tv_action_hide,
        R.string.tv_action_search, R.string.tv_action_settings, R.string.tv_action_android_settings
    )
    private val tileSizeLabels = listOf(
        R.string.tv_size_xsmall, R.string.tv_size_small, R.string.tv_size_medium, R.string.tv_size_large
    )
    private val cornerLabels = listOf(
        R.string.tv_corner_top_right, R.string.tv_corner_top_left,
        R.string.tv_corner_bottom_right, R.string.tv_corner_bottom_left
    )
    private const val DATE_SHORT = "EEEdMMM"
    private const val DATE_FULL = "EEEEdMMMM"
    private val okHoldLabels = listOf(R.string.tv_action_menu, R.string.tv_action_move, R.string.tv_action_info)

    // The way in to each page. With no home of the TV's to bring back, the
    // last one would hold a single line: straight to where it leads.
    fun all(state: TvHomeState): List<TvPref> = TvSettingsPage.entries.map { page ->
        val direct = page == TvSettingsPage.HOME && state.setup.paused.isEmpty()
        TvPref.Page(TvLabel.Res(page.title), TvLabel.Res(page.note(state)), page.icon) {
            if (direct) state.open(TvScreen.SETUP) else state.settings.open(page)
        }
    }

    fun rows(state: TvHomeState, page: TvSettingsPage): List<TvPref> = when (page) {
        TvSettingsPage.DISPLAY -> display(state)
        TvSettingsPage.ROWS -> sections(state)
        TvSettingsPage.NOTICES -> notices(state)
        TvSettingsPage.REMOTE -> remote(state)
        TvSettingsPage.PERFORMANCE -> performance(state.store)
        TvSettingsPage.HOME -> home(state)
    }

    private fun display(state: TvHomeState): List<TvPref> {
        val store = state.store
        val date = if (store.clock) {
            listOf(
                TvPref.Choice(
                    TvLabel.Res(R.string.tv_pref_date), TvLabel.Res(R.string.tv_pref_date_note),
                    listOf(TvLabel.Date(DATE_SHORT), TvLabel.Date(DATE_FULL)), if (store.dateFull) 1 else 0
                ) { store.dateFull = it == 1 }
            )
        } else {
            emptyList()
        }
        return listOf(
            TvPref.Choice(
                R.string.tv_pref_style, R.string.tv_pref_style_note,
                listOf(R.string.tv_style_rail, R.string.tv_style_classic), store.style.ordinal
            ) { state.setStyle(TvStore.Style.entries[it]) },
            TvPref.Choice(
                R.string.tv_pref_tile_size, R.string.tv_pref_tile_size_note,
                tileSizeLabels,
                store.tileSize.ordinal
            ) { store.tileSize = TvStore.TileSize.entries[it] },
            TvPref.Choice(
                R.string.tv_pref_background, R.string.tv_pref_background_note,
                listOf(R.string.tv_background_app, R.string.tv_background_plain),
                store.background.ordinal
            ) { store.background = TvStore.Background.entries[it] },
            TvPref.Choice(
                R.string.tv_pref_logo, R.string.tv_pref_logo_note,
                listOf(R.string.tv_logo_pulsar, R.string.tv_logo_android, R.string.tv_logo_home), store.logo.ordinal
            ) { store.logo = TvStore.Logo.entries[it] },
            TvPref.Toggle(R.string.tv_pref_halos, R.string.tv_pref_halos_note, store.halos) { store.halos = it },
            TvPref.Toggle(R.string.tv_pref_app_details, R.string.tv_pref_app_details_note, store.appDetails) {
                store.appDetails = it
            },
            TvPref.Toggle(R.string.tv_pref_clock, null, store.clock) { store.clock = it }
        ) + date
    }

    // For the boxes short of power or of memory.
    private fun performance(store: TvStore): List<TvPref> = listOf(
        TvPref.Toggle(R.string.tv_pref_save_memory, R.string.tv_pref_save_memory_note, store.saveMemory) {
            store.saveMemory = it
        },
        TvPref.Toggle(R.string.tv_pref_grain, R.string.tv_pref_grain_note, store.grain) { store.grain = it }
    )

    // Posters that are web addresses, fetched only when allowed.
    private fun web(state: TvHomeState): List<TvPref> = if (state.channelsAvailable) {
        listOf(
            TvPref.Toggle(R.string.tv_pref_web_images, R.string.tv_pref_web_images_note, state.store.webImages) {
                state.store.webImages = it
            }
        )
    } else {
        emptyList()
    }

    // The bell, then the popups: what they need is said until they have it.
    private fun notices(state: TvHomeState): List<TvPref> {
        val store = state.store
        val center = state.center
        val access = if (center.allowed) {
            TvPref.Link(R.string.tv_notices_access, R.string.tv_notices_access_on) {
                state.host.ask(listOf(TvAccess.NOTICES))
            }
        } else {
            TvPref.Link(R.string.tv_notices_allow, R.string.tv_notices_allow_note) {
                state.host.ask(listOf(TvAccess.NOTICES))
            }
        }
        val popupsNote = when {
            !center.allowed -> R.string.tv_pref_popups_needs_access
            !center.overlayAllowed -> R.string.tv_pref_popups_needs_overlay
            else -> R.string.tv_pref_popups_note
        }
        val popups = if (!center.popupsOn) emptyList() else listOf(
            TvPref.Choice(
                R.string.tv_pref_popup_corner, null, cornerLabels, store.popupCorner.ordinal
            ) { store.popupCorner = TvStore.Corner.entries[it] },
            TvPref.Link(R.string.tv_pref_popup_apps, R.string.tv_popup_apps_sub) { state.open(TvScreen.NOTICE_APPS) },
            TvPref.Link(R.string.tv_pref_popup_sample, null, state.host::showSamplePopup)
        )
        return listOf(
            TvPref.Toggle(R.string.tv_pref_bell, R.string.tv_pref_bell_note, store.bell) { store.bell = it },
            access,
            TvPref.Toggle(R.string.tv_pref_popups, popupsNote, center.popupsOn, center::setPopups)
        ) + popups
    }

    private fun remote(state: TvHomeState): List<TvPref> {
        val store = state.store
        return listOf(
            TvPref.Choice(
                R.string.tv_pref_options_key, R.string.tv_pref_options_key_note,
                optionsKeyLabels, store.optionsKey.ordinal
            ) { store.optionsKey = TvStore.OptionsKey.entries[it] },
            TvPref.Choice(
                R.string.tv_pref_ok_hold, R.string.tv_pref_ok_hold_note,
                okHoldLabels, store.okHold.ordinal
            ) { store.okHold = TvStore.OkHold.entries[it] }
        ) + state.recents.rows()
    }

    private fun home(state: TvHomeState): List<TvPref> = listOf(
        TvPref.Link(R.string.tv_pref_set_default, R.string.tv_pref_set_default_note) { state.open(TvScreen.SETUP) },
        TvPref.Link(R.string.tv_pref_restore_home, R.string.tv_pref_restore_home_note, state.host::restoreHome)
    )

    // The home's own rows (the rail style has its favourites, the classic one
    // three sections), then a single way into the apps' rows.
    private fun sections(state: TvHomeState): List<TvPref> {
        val own = if (state.rail) {
            listOf(TvPref.Head(R.string.tv_pref_rows), section(state, TvStore.Section.FAVOURITES, null))
        } else {
            listOf(
                TvPref.Head(R.string.tv_pref_sections),
                section(state, TvStore.Section.FAVOURITES, null),
                section(state, TvStore.Section.RECENT, null),
                section(state, TvStore.Section.ALL, R.string.tv_pref_sections_note)
            )
        }
        val custom = TvPref.Link(R.string.tv_pref_custom, R.string.tv_pref_custom_note) { state.open(TvScreen.CUSTOM) }
        return own + (if (state.channelsAvailable) listOf(custom) else emptyList()) + listOf(
            TvPref.Head(R.string.tv_pref_apps),
            TvPref.Count(R.string.tv_pref_hidden, R.string.tv_pref_hidden_note, state.hiddenCount, state::showAllApps)
        ) + web(state)
    }

    private fun section(state: TvHomeState, section: TvStore.Section, note: Int?) =
        TvPref.Toggle(section.title, note, section in state.store.sections) { state.setSection(section, it) }
}
