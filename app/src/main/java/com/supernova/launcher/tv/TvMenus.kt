package com.supernova.launcher.tv

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supernova.launcher.R

internal enum class TvMenuAction(@param:DrawableRes val icon: Int, @param:StringRes val label: Int) {
    OPEN(R.drawable.ic_tv_open, R.string.tv_menu_open),
    ADD_FAVOURITE(R.drawable.ic_tv_star, R.string.tv_menu_add_favourite),
    REMOVE_FAVOURITE(R.drawable.ic_tv_close, R.string.tv_menu_remove_favourite),
    MOVE(R.drawable.ic_tv_move, R.string.tv_menu_move),
    HIDE(R.drawable.ic_tv_hide, R.string.tv_menu_hide),
    INFO(R.drawable.ic_tv_info, R.string.tv_menu_info),
    UNINSTALL(R.drawable.ic_tv_uninstall, R.string.tv_menu_uninstall),
    OPEN_APP(R.drawable.ic_tv_apps, R.string.tv_menu_open_app),
    HIDE_ROW(R.drawable.ic_tv_hide, R.string.tv_menu_hide_row)
}

@Immutable
internal sealed interface TvMenuItem {

    // What the home itself does.
    data class Action(val action: TvMenuAction, val enabled: Boolean = true) : TvMenuItem

    // What the app offers.
    data class Shortcut(val shortcut: TvShortcut) : TvMenuItem
}

// The menu opened by holding OK, of one app, one program or one row's icon in
// the rail: what it offers, set as it opens, and where the focus is in it.
internal class TvMenuState(private val store: TvStore) {

    @Immutable
    class Of(
        val items: List<TvMenuItem>,
        val app: TvApp? = null,
        val program: TvProgram? = null,
        // The program's row, or the rail icon's.
        val row: TvRow? = null
    )

    var of by mutableStateOf<Of?>(null)
        private set
    var index by mutableIntStateOf(0)
        private set
    // Every app's shortcuts, by package.
    var shortcuts = emptyMap<String, List<TvShortcut>>()

    fun open(app: TvApp) = show(Of(appItems(app), app = app))

    fun open(program: TvProgram, row: TvRow?) = show(
        Of(actions(TvMenuAction.OPEN, TvMenuAction.OPEN_APP, TvMenuAction.HIDE_ROW), program = program, row = row)
    )

    // An app's row has its app to open; the "up next" row can only be hidden.
    fun openRail(row: TvRow) = show(
        Of(
            if (row.owner == null) actions(TvMenuAction.HIDE_ROW)
            else actions(TvMenuAction.OPEN_APP, TvMenuAction.HIDE_ROW),
            row = row
        )
    )

    private fun show(menu: Of) {
        of = menu
        index = 0
    }

    fun close() {
        of = null
    }

    fun move(dy: Int) {
        index = (index + dy).coerceIn(0, of?.items?.lastIndex ?: 0)
    }

    private fun actions(vararg actions: TvMenuAction) = actions.map { TvMenuItem.Action(it) }

    // The app's own shortcuts come first.
    private fun appItems(app: TvApp): List<TvMenuItem> = buildList {
        shortcuts[app.packageName].orEmpty().forEach { add(TvMenuItem.Shortcut(it)) }
        val favourite = app.packageName in store.favourites
        add(TvMenuItem.Action(TvMenuAction.OPEN))
        add(TvMenuItem.Action(if (favourite) TvMenuAction.REMOVE_FAVOURITE else TvMenuAction.ADD_FAVOURITE))
        if (favourite && store.favourites.size > 1) add(TvMenuItem.Action(TvMenuAction.MOVE))
        add(TvMenuItem.Action(TvMenuAction.HIDE))
        add(TvMenuItem.Action(TvMenuAction.INFO))
        add(TvMenuItem.Action(TvMenuAction.UNINSTALL, enabled = !app.system))
    }
}
