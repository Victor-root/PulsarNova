package com.supernova.launcher.tv

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.supernova.launcher.R

// The rows of the TV home's settings screen, and what the remote does on each.
internal sealed interface TvPref {

    @Immutable
    data class Head(@param:StringRes val title: Int) : TvPref

    sealed interface Row : TvPref {
        val name: Int
        val note: Int?
    }

    // Left and right step through the values, OK takes the next one.
    @Immutable
    data class Choice(
        @param:StringRes override val name: Int,
        @param:StringRes override val note: Int?,
        val values: List<Int>,
        val index: Int,
        val set: (Int) -> Unit
    ) : Row

    @Immutable
    data class Toggle(
        @param:StringRes override val name: Int,
        @param:StringRes override val note: Int?,
        val on: Boolean,
        val set: (Boolean) -> Unit
    ) : Row

    @Immutable
    data class Count(
        @param:StringRes override val name: Int,
        @param:StringRes override val note: Int?,
        val count: Int,
        val run: () -> Unit
    ) : Row

    @Immutable
    data class Link(
        @param:StringRes override val name: Int,
        @param:StringRes override val note: Int?,
        val run: () -> Unit
    ) : Row
}

internal object TvSettings {

    private val optionsKeyLabels = listOf(
        R.string.tv_action_menu, R.string.tv_action_info, R.string.tv_action_hide,
        R.string.tv_action_search, R.string.tv_action_settings
    )
    private val okHoldLabels = listOf(R.string.tv_action_menu, R.string.tv_action_move, R.string.tv_action_info)

    fun rows(state: TvHomeState): List<TvPref> {
        val store = state.store
        return listOf(
            TvPref.Head(R.string.tv_pref_display),
            TvPref.Choice(
                R.string.tv_pref_tile_size, R.string.tv_pref_tile_size_note,
                listOf(R.string.tv_size_small, R.string.tv_size_medium, R.string.tv_size_large),
                store.tileSize.ordinal
            ) { store.tileSize = TvStore.TileSize.entries[it] },
            TvPref.Choice(
                R.string.tv_pref_background, R.string.tv_pref_background_note,
                listOf(R.string.tv_background_app, R.string.tv_background_plain),
                store.background.ordinal
            ) { store.background = TvStore.Background.entries[it] },
            TvPref.Toggle(R.string.tv_pref_clock, null, store.clock) { store.clock = it },
            TvPref.Head(R.string.tv_pref_sections),
            section(state, TvStore.Section.FAVOURITES, null),
            section(state, TvStore.Section.RECENT, null),
            section(state, TvStore.Section.ALL, R.string.tv_pref_sections_note),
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
            TvPref.Link(R.string.tv_pref_restore_home, R.string.tv_pref_restore_home_note, state::restoreHome)
        )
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
