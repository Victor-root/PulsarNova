package com.supernova.launcher.tv

import android.content.Context
import android.content.Intent
import android.provider.Settings

// The favourites a fresh install starts with, so that the home is not empty.
internal object TvStarters {

    // What tells an app's place among them.
    data class App(val packageName: String, val system: Boolean, val video: Boolean)

    private const val MOST = 8

    // Filled once, during the welcome: from then on the row is the user's,
    // empty or not.
    fun fill(context: Context, store: TvStore, apps: List<TvApp>) {
        if (store.welcomeDone || store.favouritesSet) return
        // Android's settings have their button at the top of the home.
        val settings = Intent(Settings.ACTION_SETTINGS).resolveActivity(context.packageManager)?.packageName
        val made = apps.filter { it.leanback && it.packageName != settings }
        store.saveFavourites(choose(made.map { App(it.packageName, it.system, it.video) }))
    }

    // The apps the user installed before the ones the TV came with, and the
    // video ones first in each, otherwise in the order given.
    fun choose(apps: List<App>): List<String> =
        apps.sortedWith(compareBy({ it.system }, { !it.video })).take(MOST).map { it.packageName }
}
