package com.supernova.launcher.tv

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.Normalizer

internal enum class TvScreen { HOME, APPS, SETTINGS, SETUP }

// What a menu or a key asks the activity to do outside the home itself.
internal interface TvHost {
    fun launch(app: TvApp)
    fun showInfo(app: TvApp)
    fun uninstall(app: TvApp)
    fun message(kind: TvMessage, app: TvApp? = null)
    fun restoreHome()
}

// A short line at the bottom of the screen; [id] tells two equal lines apart.
@Immutable
internal data class TvToast(val text: String, val id: Long)

internal enum class TvMessage { HIDDEN, FAVOURITE_ADDED, FAVOURITE_REMOVED, ONE_SECTION, ALL_SHOWN, MOVE_HINT }

@Immutable
internal data class TvRow(val section: TvStore.Section, val apps: List<TvApp>, val seeAll: Boolean) {
    // The "See all" card closes the last row.
    val size get() = apps.size + if (seeAll) 1 else 0
}

// The TV home's whole state and what each key of the remote does to it, as
// the mockup the owner approved: a focus that is ours, not Compose's, so its
// moves are exact and instant.
@Suppress("TooManyFunctions")
internal class TvHomeState(val store: TvStore, val setup: TvSetup, private val host: TvHost) {

    var apps by mutableStateOf<List<TvApp>>(emptyList())
    var screen by mutableStateOf(TvScreen.HOME)
        private set

    // Home: the focused row (-1 for the buttons at the top) and card.
    var row by mutableIntStateOf(0)
        private set
    var col by mutableIntStateOf(0)
        private set
    var topButton by mutableIntStateOf(0)
        private set

    // All apps: the focused cell, -1 for the search field.
    var gridIndex by mutableIntStateOf(0)
        private set
    var query by mutableStateOf("")
    var typing by mutableStateOf(false)
        private set

    // The menu of one app, opened by holding OK.
    var menuApp by mutableStateOf<TvApp?>(null)
        private set
    var menuIndex by mutableIntStateOf(0)
        private set

    // Moving a favourite along its row.
    var moving by mutableStateOf(false)
        private set

    var settingsIndex by mutableIntStateOf(0)
    var setupIndex by mutableIntStateOf(0)

    var toast by mutableStateOf<TvToast?>(null)
        private set

    fun say(text: String) {
        toast = TvToast(text, (toast?.id ?: 0) + 1)
    }

    fun clearToast(shown: TvToast) {
        if (toast == shown) toast = null
    }

    private val visible by derivedStateOf { apps.filter { it.packageName !in store.hidden } }

    val rows by derivedStateOf {
        val byPackage = visible.associateBy { it.packageName }
        val result = ArrayList<TvRow>()
        if (TvStore.Section.FAVOURITES in store.sections) {
            val favourites = store.favourites.mapNotNull(byPackage::get)
            if (favourites.isNotEmpty()) result += TvRow(TvStore.Section.FAVOURITES, favourites, false)
        }
        if (TvStore.Section.RECENT in store.sections) {
            val recent = store.opened.entries.sortedByDescending { it.value }
                .mapNotNull { byPackage[it.key] }.take(RECENT_COUNT)
            if (recent.isNotEmpty()) result += TvRow(TvStore.Section.RECENT, recent, false)
        }
        if (TvStore.Section.ALL in store.sections && visible.isNotEmpty()) {
            result += TvRow(TvStore.Section.ALL, visible, true)
        }
        result
    }

    val grid by derivedStateOf {
        val wanted = fold(query)
        TvLayout.grid(if (wanted.isEmpty()) visible else visible.filter { fold(it.label).contains(wanted) })
    }

    val hiddenCount get() = store.hidden.count { pkg -> apps.any { it.packageName == pkg } }
    val visibleCount get() = visible.size

    // The app the focus is on, wherever it is.
    val focusedApp: TvApp?
        get() = when {
            menuApp != null -> menuApp
            screen == TvScreen.HOME -> rows.getOrNull(row)?.apps?.getOrNull(col)
            screen == TvScreen.APPS -> grid.cells.getOrNull(gridIndex)?.app
            else -> null
        }

    // The card the focus was put on, by section and app, so it can be found
    // again once the rows change under it (an app opened, hidden, moved).
    private var anchor: Pair<TvStore.Section, String?>? = null

    private fun anchorFocus() {
        val current = rows.getOrNull(row)
        anchor = current?.let { it.section to it.apps.getOrNull(col)?.packageName }
    }

    fun follow() {
        val (section, pkg) = anchor ?: run {
            clampFocus()
            anchorFocus()
            return
        }
        val r = rows.indexOfFirst { it.section == section }
        if (row >= 0 && r >= 0) {
            row = r
            val c = rows[r].apps.indexOfFirst { it.packageName == pkg }
            if (c >= 0) col = c
        }
        clampFocus()
    }

    fun clampFocus() {
        // With no rows yet (the apps still loading), the focus waits on the
        // first one.
        if (row >= rows.size) row = (rows.size - 1).coerceAtLeast(0)
        if (row >= 0 && rows.isNotEmpty()) col = col.coerceIn(0, (rows[row].size - 1).coerceAtLeast(0))
        if (gridIndex >= grid.cells.size) gridIndex = grid.cells.size - 1
    }

    // The Home key while the home is shown: back to its start.
    fun reset() {
        menuApp = null
        moving = false
        typing = false
        query = ""
        screen = TvScreen.HOME
        row = 0
        col = 0
        anchorFocus()
    }

    fun open(next: TvScreen) {
        screen = next
        when (next) {
            TvScreen.APPS -> {
                query = ""
                gridIndex = 0
            }
            TvScreen.SETTINGS -> settingsIndex = 0
            TvScreen.SETUP -> setupIndex = 0
            TvScreen.HOME -> Unit
        }
    }

    fun move(dx: Int, dy: Int) {
        when {
            menuApp != null -> menuIndex = (menuIndex + dy).coerceIn(0, menuItems().lastIndex)
            moving -> if (dx != 0) shiftFavourite(dx)
            screen == TvScreen.HOME -> moveHome(dx, dy)
            screen == TvScreen.APPS -> moveGrid(dx, dy)
            else -> Unit
        }
    }

    private fun moveHome(dx: Int, dy: Int) {
        moveHomeFocus(dx, dy)
        anchorFocus()
    }

    private fun moveHomeFocus(dx: Int, dy: Int) {
        if (row < 0) {
            if (dy > 0 && rows.isNotEmpty()) {
                row = 0
                col = col.coerceIn(0, rows[0].size - 1)
            } else if (dx != 0) {
                topButton = (topButton + dx).coerceIn(0, 1)
            }
            return
        }
        if (dx != 0) col = (col + dx).coerceIn(0, rows[row].size - 1)
        if (dy != 0) {
            val next = row + dy
            if (next < 0) {
                row = -1
                topButton = 0
            } else if (next < rows.size) {
                row = next
                col = col.coerceIn(0, rows[next].size - 1)
            }
        }
    }

    private fun moveGrid(dx: Int, dy: Int) {
        val cells = grid.cells
        if (gridIndex < 0) {
            if (dy > 0 && cells.isNotEmpty()) gridIndex = 0
            return
        }
        val next = TvLayout.gridStep(cells, gridIndex, dx, dy)
        if (next != null) gridIndex = next else if (dy < 0) gridIndex = -1
    }

    fun startTyping() {
        typing = true
    }

    fun stopTyping(toGrid: Boolean) {
        typing = false
        if (toGrid && grid.cells.isNotEmpty()) gridIndex = 0
    }

    // OK, pressed and let go.
    fun activate() {
        val app = menuApp
        when {
            app != null -> menuItems().getOrNull(menuIndex)?.takeIf { it.enabled }?.let { runMenu(it.action, app) }
            moving -> moving = false
            screen == TvScreen.HOME -> activateHome()
            screen == TvScreen.APPS ->
                if (gridIndex < 0) startTyping() else grid.cells.getOrNull(gridIndex)?.let { host.launch(it.app) }
            else -> Unit
        }
    }

    private fun activateHome() {
        if (row < 0) {
            open(if (topButton == 0) TvScreen.APPS else TvScreen.SETTINGS)
            if (topButton == 0) {
                gridIndex = -1
                startTyping()
            }
            return
        }
        val current = rows.getOrNull(row) ?: return
        val app = current.apps.getOrNull(col)
        if (app != null) host.launch(app) else open(TvScreen.APPS)
    }

    fun back(): Boolean {
        when {
            menuApp != null -> menuApp = null
            moving -> moving = false
            screen == TvScreen.SETUP -> screen = TvScreen.SETTINGS
            screen != TvScreen.HOME -> screen = TvScreen.HOME
            else -> return false
        }
        return true
    }

    // OK held down: the action chosen in the settings.
    fun hold() {
        if (menuApp != null || moving) return
        val app = focusedApp ?: return
        when (store.okHold) {
            TvStore.OkHold.MENU -> openMenu(app)
            TvStore.OkHold.INFO -> host.showInfo(app)
            TvStore.OkHold.MOVE -> startMoving(app)
        }
    }

    // The remote's menu key, for remotes that have one.
    fun optionsKey() {
        if (menuApp != null) {
            menuApp = null
            return
        }
        val app = focusedApp
        when (store.optionsKey) {
            TvStore.OptionsKey.MENU -> app?.let(::openMenu)
            TvStore.OptionsKey.INFO -> app?.let(host::showInfo)
            TvStore.OptionsKey.HIDE -> app?.let(::hide)
            TvStore.OptionsKey.SEARCH -> {
                open(TvScreen.APPS)
                gridIndex = -1
                startTyping()
            }
            TvStore.OptionsKey.SETTINGS -> open(TvScreen.SETTINGS)
        }
    }

    fun openMenu(app: TvApp) {
        menuApp = app
        menuIndex = 0
    }

    enum class MenuAction { OPEN, FAVOURITE, MOVE, HIDE, INFO, UNINSTALL }

    @Immutable
    data class MenuItem(val action: MenuAction, val enabled: Boolean)

    fun menuItems(): List<MenuItem> {
        val app = menuApp ?: return emptyList()
        val inFavourites = app.packageName in store.favourites
        return buildList {
            add(MenuItem(MenuAction.OPEN, true))
            add(MenuItem(MenuAction.FAVOURITE, true))
            if (inFavourites && store.favourites.size > 1) add(MenuItem(MenuAction.MOVE, true))
            add(MenuItem(MenuAction.HIDE, true))
            add(MenuItem(MenuAction.INFO, true))
            add(MenuItem(MenuAction.UNINSTALL, !app.system))
        }
    }

    private fun runMenu(action: MenuAction, app: TvApp) {
        menuApp = null
        when (action) {
            MenuAction.OPEN -> host.launch(app)
            MenuAction.FAVOURITE -> {
                val adding = app.packageName !in store.favourites
                store.toggleFavourite(app.packageName)
                host.message(if (adding) TvMessage.FAVOURITE_ADDED else TvMessage.FAVOURITE_REMOVED, app)
            }
            MenuAction.MOVE -> startMoving(app)
            MenuAction.HIDE -> hide(app)
            MenuAction.INFO -> host.showInfo(app)
            MenuAction.UNINSTALL -> host.uninstall(app)
        }
    }

    private fun hide(app: TvApp) {
        store.hide(app.packageName)
        clampFocus()
        host.message(TvMessage.HIDDEN, app)
    }

    // Moving works along the favourites row, where the order is the owner's.
    private fun startMoving(app: TvApp) {
        val favourites = rows.indexOfFirst { it.section == TvStore.Section.FAVOURITES }
        val index = rows.getOrNull(favourites)?.apps?.indexOfFirst { it.packageName == app.packageName } ?: -1
        if (index < 0) {
            openMenu(app)
            return
        }
        screen = TvScreen.HOME
        row = favourites
        col = index
        anchorFocus()
        moving = true
        host.message(TvMessage.MOVE_HINT, app)
    }

    private fun shiftFavourite(dx: Int) {
        val list = rows.getOrNull(row)?.apps?.map { it.packageName } ?: return
        val to = col + dx
        if (to !in list.indices) return
        val reordered = list.toMutableList().apply { add(to, removeAt(col)) }
        // Favourites hidden or not installed keep their place at the end.
        store.saveFavourites(reordered + store.favourites.filter { it !in reordered })
        col = to
    }

    // Settings: one rule, at least one section stays.
    fun setSection(section: TvStore.Section, shown: Boolean) {
        if (!store.setSection(section, shown)) host.message(TvMessage.ONE_SECTION) else clampFocus()
    }

    fun restoreHome() = host.restoreHome()

    fun showAllApps() {
        if (store.hidden.isEmpty()) return
        store.showAll()
        host.message(TvMessage.ALL_SHOWN)
    }

    companion object {
        const val RECENT_COUNT = 10

        // Case and accents left out, so "eco" finds "Écoute".
        fun fold(text: String): String =
            Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").trim()
    }
}
