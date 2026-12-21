package com.supernova.launcher.tv

import androidx.compose.runtime.Immutable

internal enum class TvMenuAction { OPEN, FAVOURITE, MOVE, HIDE, INFO, UNINSTALL, OPEN_APP, HIDE_ROW }

@Immutable
internal data class TvMenuItem(val action: TvMenuAction, val enabled: Boolean)

// What the menus opened by holding OK offer.
internal object TvMenus {

    val program = listOf(TvMenuAction.OPEN, TvMenuAction.OPEN_APP, TvMenuAction.HIDE_ROW).map { TvMenuItem(it, true) }

    // An app's row has its app to open; the "up next" row can only be hidden.
    fun rail(row: TvRow): List<TvMenuItem> = listOfNotNull(
        TvMenuAction.OPEN_APP.takeIf { row.owner != null }, TvMenuAction.HIDE_ROW
    ).map { TvMenuItem(it, true) }

    fun app(app: TvApp, favourites: List<String>): List<TvMenuItem> = buildList {
        add(TvMenuItem(TvMenuAction.OPEN, true))
        add(TvMenuItem(TvMenuAction.FAVOURITE, true))
        if (app.packageName in favourites && favourites.size > 1) add(TvMenuItem(TvMenuAction.MOVE, true))
        add(TvMenuItem(TvMenuAction.HIDE, true))
        add(TvMenuItem(TvMenuAction.INFO, true))
        add(TvMenuItem(TvMenuAction.UNINSTALL, !app.system))
    }
}
