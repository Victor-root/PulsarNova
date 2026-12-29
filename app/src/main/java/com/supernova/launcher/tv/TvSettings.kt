package com.supernova.launcher.tv

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R

// A row's words: from the app's strings, or as another app wrote them (the
// name of one of its rows).
internal sealed interface TvLabel {
    @Immutable
    data class Res(@param:StringRes val id: Int) : TvLabel

    @Immutable
    data class Text(val text: String) : TvLabel

    // Today's date written with [skeleton], as a sample of a format.
    @Immutable
    data class Date(val skeleton: String) : TvLabel

    // A key of the remote.
    @Immutable
    data class Key(val keyCode: Int) : TvLabel

    // How many of an app's rows are shown.
    @Immutable
    data class Shown(val shown: Int, val total: Int) : TvLabel
}

@Composable
internal fun TvLabel.text(): String = when (this) {
    is TvLabel.Res -> stringResource(id)
    is TvLabel.Text -> text
    is TvLabel.Date -> AppFormat.date(LocalContext.current, System.currentTimeMillis(), skeleton)
    is TvLabel.Key -> TvNoticeKey.name(LocalContext.current, keyCode)
    is TvLabel.Shown -> stringResource(R.string.tv_custom_shown, shown, total)
}

private fun label(@StringRes id: Int?) = id?.let(TvLabel::Res)

// The rows of the TV home's settings screen, and what the remote does on each.
internal sealed interface TvPref {

    @Immutable
    data class Head(@param:StringRes val title: Int) : TvPref

    sealed interface Row : TvPref {
        val name: TvLabel
        val note: TvLabel?
    }

    // Left and right step through the values, OK takes the next one.
    @Immutable
    data class Choice(
        override val name: TvLabel,
        override val note: TvLabel?,
        val values: List<TvLabel>,
        val index: Int,
        val set: (Int) -> Unit
    ) : Row {
        constructor(name: Int, note: Int?, values: List<Int>, index: Int, set: (Int) -> Unit) :
            this(TvLabel.Res(name), label(note), values.map(TvLabel::Res), index, set)
    }

    @Immutable
    data class Toggle(
        override val name: TvLabel,
        override val note: TvLabel?,
        val on: Boolean,
        val set: (Boolean) -> Unit
    ) : Row {
        constructor(name: Int, note: Int?, on: Boolean, set: (Boolean) -> Unit) :
            this(TvLabel.Res(name), label(note), on, set)
    }

    @Immutable
    data class Count(
        override val name: TvLabel,
        override val note: TvLabel?,
        val count: Int,
        val run: () -> Unit
    ) : Row {
        constructor(name: Int, note: Int?, count: Int, run: () -> Unit) :
            this(TvLabel.Res(name), label(note), count, run)
    }

    @Immutable
    data class Link(
        override val name: TvLabel,
        override val note: TvLabel?,
        val run: () -> Unit
    ) : Row {
        constructor(name: Int, note: Int?, run: () -> Unit) : this(TvLabel.Res(name), label(note), run)
    }
}

internal object TvSettings {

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

    fun rows(state: TvHomeState): List<TvPref> {
        val store = state.store
        return display(state) + sections(state) + notices(state) + listOf(
            TvPref.Head(R.string.tv_pref_remote),
            TvPref.Choice(
                R.string.tv_pref_options_key, R.string.tv_pref_options_key_note,
                optionsKeyLabels, store.optionsKey.ordinal
            ) { store.optionsKey = TvStore.OptionsKey.entries[it] },
            TvPref.Choice(
                R.string.tv_pref_ok_hold, R.string.tv_pref_ok_hold_note,
                okHoldLabels, store.okHold.ordinal
            ) { store.okHold = TvStore.OkHold.entries[it] },
            TvPref.Head(R.string.tv_pref_apps),
            TvPref.Count(R.string.tv_pref_hidden, R.string.tv_pref_hidden_note, state.hiddenCount, state::showAllApps),
            TvPref.Head(R.string.tv_pref_default),
            TvPref.Link(R.string.tv_pref_set_default, R.string.tv_pref_set_default_note) { state.open(TvScreen.SETUP) }
        ) + if (state.setup.paused.isEmpty()) emptyList() else listOf(
            TvPref.Link(R.string.tv_pref_restore_home, R.string.tv_pref_restore_home_note, state.host::restoreHome)
        )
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
            TvPref.Head(R.string.tv_pref_display),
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
            TvPref.Toggle(R.string.tv_pref_grain, R.string.tv_pref_grain_note, store.grain) { store.grain = it },
            TvPref.Toggle(R.string.tv_pref_app_details, R.string.tv_pref_app_details_note, store.appDetails) {
                store.appDetails = it
            },
            TvPref.Toggle(R.string.tv_pref_clock, null, store.clock) { store.clock = it }
        ) + date + web(state) + TvPref.Toggle(
            R.string.tv_pref_save_memory, R.string.tv_pref_save_memory_note, store.saveMemory
        ) { store.saveMemory = it }
    }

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
            TvPref.Link(R.string.tv_notices_access, R.string.tv_notices_access_on) { state.host.ask(TvAccess.NOTICES) }
        } else {
            TvPref.Link(R.string.tv_notices_allow, R.string.tv_notices_allow_note) { state.host.ask(TvAccess.NOTICES) }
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
            TvPref.Head(R.string.tv_notices_title),
            TvPref.Toggle(R.string.tv_pref_bell, R.string.tv_pref_bell_note, store.bell) { store.bell = it },
            access,
            TvPref.Toggle(R.string.tv_pref_popups, popupsNote, center.popupsOn, center::setPopups)
        ) + popups + anywhere(state)
    }

    // The panel over any app, then the key that opens it.
    private fun anywhere(state: TvHomeState): List<TvPref> {
        val store = state.store
        val center = state.center
        val note = when {
            !center.allowed -> R.string.tv_pref_popups_needs_access
            !center.keysAllowed -> R.string.tv_pref_anywhere_needs_keys
            else -> R.string.tv_pref_anywhere_note
        }
        val toggle = TvPref.Toggle(R.string.tv_pref_anywhere, note, center.anywhereOn, center::setAnywhere)
        return listOf(toggle) + if (!center.anywhereOn) emptyList() else listOf(
            TvPref.Link(TvLabel.Res(R.string.tv_pref_anywhere_key), TvLabel.Key(store.noticeKey)) {
                state.open(TvScreen.KEY)
            },
            TvPref.Choice(
                R.string.tv_pref_anywhere_press,
                if (store.noticeKeyHold) R.string.tv_pref_anywhere_hold_note else R.string.tv_pref_anywhere_short_note,
                listOf(R.string.tv_press_hold, R.string.tv_press_short), if (store.noticeKeyHold) 0 else 1
            ) { store.noticeKeyHold = it == 0 }
        )
    }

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
        return own + if (state.channelsAvailable) listOf(custom) else emptyList()
    }

    private fun section(state: TvHomeState, section: TvStore.Section, note: Int?) =
        TvPref.Toggle(section.title, note, section in state.store.sections) { state.setSection(section, it) }

    fun focusable(rows: List<TvPref>): List<TvPref.Row> = rows.filterIsInstance<TvPref.Row>()

    // Up and down move along the rows; left and right change the value.
    fun move(state: TvHomeState, dx: Int, dy: Int) {
        val rows = focusable(rows(state))
        if (dy != 0) {
            state.settingsIndex = (state.settingsIndex + dy).coerceIn(0, rows.lastIndex)
            return
        }
        when (val row = rows.getOrNull(state.settingsIndex)) {
            is TvPref.Choice -> row.set(Math.floorMod(row.index + dx, row.values.size))
            is TvPref.Toggle -> row.set(!row.on)
            else -> Unit
        }
    }

    fun activate(state: TvHomeState) {
        when (val row = focusable(rows(state)).getOrNull(state.settingsIndex)) {
            is TvPref.Choice -> row.set((row.index + 1) % row.values.size)
            is TvPref.Toggle -> row.set(!row.on)
            is TvPref.Count -> row.run()
            is TvPref.Link -> row.run()
            null -> Unit
        }
    }
}
