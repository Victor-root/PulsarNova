package com.supernova.launcher.tv

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

// The TV home's settings, favourites, hidden apps and when each app was last
// opened from it. Each value is Compose state, written through on change.
internal class TvStore(context: Context) {

    enum class TileSize(val widthDp: Int) { SMALL(160), MEDIUM(176), LARGE(208) }
    enum class Background { APP, PLAIN }
    enum class OptionsKey { MENU, INFO, HIDE, SEARCH, SETTINGS }
    enum class OkHold { MENU, MOVE, INFO }
    enum class Section { FAVOURITES, RECENT, ALL }

    private val prefs = context.getSharedPreferences("tv_home", Context.MODE_PRIVATE)
    private val openedPrefs = context.getSharedPreferences("tv_home_opened", Context.MODE_PRIVATE)

    var tileSize by mutableStateOf(enumAt(TILE, TileSize.MEDIUM))
        private set
    var background by mutableStateOf(enumAt(BACKGROUND, Background.APP))
        private set
    var clock by mutableStateOf(prefs.getBoolean(CLOCK, true))
        private set
    var optionsKey by mutableStateOf(enumAt(OPTIONS, OptionsKey.MENU))
        private set
    var okHold by mutableStateOf(enumAt(OK_HOLD, OkHold.MENU))
        private set
    var sections by mutableStateOf(
        Section.entries.filter { prefs.getBoolean(SECTION + it.name, true) }.toSet()
    )
        private set
    var hidden by mutableStateOf(prefs.getStringSet(HIDDEN, emptySet())!!.toSet())
        private set
    var favourites by mutableStateOf(
        prefs.getString(FAVOURITES, "")!!.split(',').filter { it.isNotEmpty() }
    )
        private set
    val opened = mutableStateMapOf<String, Long>().apply {
        openedPrefs.all.forEach { (pkg, time) -> if (time is Long) put(pkg, time) }
    }

    private inline fun <reified E : Enum<E>> enumAt(key: String, default: E): E =
        enumValues<E>().getOrNull(prefs.getInt(key, default.ordinal)) ?: default

    fun changeTileSize(value: TileSize) {
        tileSize = value
        prefs.edit { putInt(TILE, value.ordinal) }
    }

    fun changeBackground(value: Background) {
        background = value
        prefs.edit { putInt(BACKGROUND, value.ordinal) }
    }

    fun changeClock(value: Boolean) {
        clock = value
        prefs.edit { putBoolean(CLOCK, value) }
    }

    fun changeOptionsKey(value: OptionsKey) {
        optionsKey = value
        prefs.edit { putInt(OPTIONS, value.ordinal) }
    }

    fun changeOkHold(value: OkHold) {
        okHold = value
        prefs.edit { putInt(OK_HOLD, value.ordinal) }
    }

    // False when it would leave the home with no section at all.
    fun setSection(section: Section, shown: Boolean): Boolean {
        val next = if (shown) sections + section else sections - section
        if (next.isEmpty()) return false
        sections = next
        prefs.edit { putBoolean(SECTION + section.name, shown) }
        return true
    }

    fun hide(pkg: String) {
        hidden = hidden + pkg
        prefs.edit { putStringSet(HIDDEN, hidden) }
    }

    fun showAll() {
        hidden = emptySet()
        prefs.edit { putStringSet(HIDDEN, hidden) }
    }

    fun toggleFavourite(pkg: String) {
        saveFavourites(if (pkg in favourites) favourites - pkg else favourites + pkg)
    }

    fun saveFavourites(list: List<String>) {
        favourites = list
        prefs.edit { putString(FAVOURITES, list.joinToString(",")) }
    }

    fun markOpened(pkg: String, time: Long) {
        opened[pkg] = time
        openedPrefs.edit { putLong(pkg, time) }
    }

    // An uninstalled app leaves no trace behind.
    fun forget(pkg: String) {
        if (pkg in favourites) saveFavourites(favourites - pkg)
        if (pkg in hidden) {
            hidden = hidden - pkg
            prefs.edit { putStringSet(HIDDEN, hidden) }
        }
        if (opened.remove(pkg) != null) openedPrefs.edit { remove(pkg) }
    }

    private companion object {
        const val TILE = "tile_size"
        const val BACKGROUND = "background"
        const val CLOCK = "clock"
        const val OPTIONS = "options_key"
        const val OK_HOLD = "ok_hold"
        const val SECTION = "section_"
        const val HIDDEN = "hidden"
        const val FAVOURITES = "favourites"
    }
}
