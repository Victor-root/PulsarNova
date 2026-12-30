package com.supernova.launcher.tv

import androidx.annotation.DrawableRes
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

    // How many of an app's rows are shown.
    @Immutable
    data class Shown(val shown: Int, val total: Int) : TvLabel
}

@Composable
internal fun TvLabel.text(): String = when (this) {
    is TvLabel.Res -> stringResource(id)
    is TvLabel.Text -> text
    is TvLabel.Date -> AppFormat.date(LocalContext.current, System.currentTimeMillis(), skeleton)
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

    // Leads to a page of settings.
    @Immutable
    data class Page(
        override val name: TvLabel,
        override val note: TvLabel?,
        @param:DrawableRes val icon: Int,
        val run: () -> Unit
    ) : Row
}

internal object TvSettings {

    // The list of the pages, or what [page] holds.
    fun rows(state: TvHomeState, page: TvSettingsPage?): List<TvPref> =
        if (page == null) TvSettingsPages.all(state) else TvSettingsPages.rows(state, page)

    fun focusable(rows: List<TvPref>): List<TvPref.Row> = rows.filterIsInstance<TvPref.Row>()

    // Up and down move along the rows; left and right change the value.
    fun move(state: TvHomeState, dx: Int, dy: Int) {
        val rows = focusable(rows(state, state.settings.page))
        if (dy != 0) {
            state.settings.index = (state.settings.index + dy).coerceIn(0, rows.lastIndex)
        } else {
            turn(rows.getOrNull(state.settings.index), dx)
        }
    }

    fun activate(state: TvHomeState) =
        press(focusable(rows(state, state.settings.page)).getOrNull(state.settings.index))

    // Left or right on a row.
    fun turn(row: TvPref.Row?, dx: Int) {
        when (row) {
            is TvPref.Choice -> row.set(Math.floorMod(row.index + dx, row.values.size))
            is TvPref.Toggle -> row.set(!row.on)
            is TvPref.Page -> if (dx > 0) row.run()
            else -> Unit
        }
    }

    // OK on a row.
    fun press(row: TvPref.Row?) {
        when (row) {
            is TvPref.Choice -> row.set((row.index + 1) % row.values.size)
            is TvPref.Toggle -> row.set(!row.on)
            is TvPref.Count -> row.run()
            is TvPref.Link -> row.run()
            is TvPref.Page -> row.run()
            null -> Unit
        }
    }
}
