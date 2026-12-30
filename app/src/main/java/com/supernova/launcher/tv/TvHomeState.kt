package com.supernova.launcher.tv

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.Normalizer

internal enum class TvScreen { HOME, APPS, SETTINGS, SETUP, CUSTOM, WELCOME, NOTICES, NOTICE_APPS, ACCESS }

// What the focus is on in the rail, for an app's row: its icon, or, to the
// left of it, the controls that move the row and hide it.
internal enum class RailControl { ICON, REORDER, REMOVE }

// What a menu or a key asks the activity to do outside the home itself.
@Suppress("TooManyFunctions")
internal interface TvHost {
    fun launch(app: TvApp)
    fun play(program: TvProgram)
    fun openShortcut(shortcut: TvShortcut, app: TvApp)
    fun openApp(packageName: String, link: android.content.Intent?)
    fun allowChannels()
    fun showInfo(app: TvApp)
    fun openAndroidSettings()
    fun openAssistant()
    fun ask(access: List<TvAccess>)
    fun copyCommand(access: TvAccess)
    // False when what [from] had left to do can't be done any more.
    fun send(intent: android.app.PendingIntent, from: String): Boolean
    fun showSamplePopup()
    fun requestHome()
    fun uninstall(app: TvApp)
    fun message(kind: TvMessage, app: TvApp? = null)
    fun restoreHome()
    fun allowShizuku()
    fun forgetShots()
}

// A short line at the bottom of the screen; [id] tells two equal lines apart.
@Immutable
internal data class TvToast(val text: String, val id: Long)

internal enum class TvMessage {
    HIDDEN, FAVOURITE_ADDED, FAVOURITE_REMOVED, ONE_SECTION, ALL_SHOWN, MOVE_HINT, ROW_HIDDEN
}

// A row of the home: apps (one of the home's sections), or programs (the
// "continue watching" section, or a row an app published, [channel]).
@Immutable
internal data class TvRow(
    val key: String,
    val section: TvStore.Section?,
    val apps: List<TvApp> = emptyList(),
    val seeAll: Boolean = false,
    val programs: List<TvProgram> = emptyList(),
    val channel: TvChannel? = null,
    val owner: TvApp? = null
) {
    // The "See all" card closes the last row.
    val size get() = if (hasPrograms) programs.size else apps.size + if (seeAll) 1 else 0
    val hasPrograms get() = programs.isNotEmpty()

    constructor(section: TvStore.Section, apps: List<TvApp>, seeAll: Boolean) :
        this(section.name, section, apps, seeAll)
}

// The TV home's whole state and what each key of the remote does to it, as
// the mockup the owner approved: a focus that is ours, not Compose's, so its
// moves are exact and instant.
@Suppress("TooManyFunctions")
internal class TvHomeState(val store: TvStore, val setup: TvSetup, val host: TvHost) {

    var apps by mutableStateOf<List<TvApp>>(emptyList())
    var screen by mutableStateOf(if (store.welcomeDone) TvScreen.HOME else TvScreen.WELCOME)
        private set

    // Home: the focused row (-1 for the buttons at the top) and card.
    var row by mutableIntStateOf(0)
        private set
    var col by mutableIntStateOf(0)
        private set
    var topButton by mutableIntStateOf(0)
        private set
    var assistantAvailable by mutableStateOf(false)

    // The assistant's button shows only when the device has one, the bell
    // unless the user removed it.
    val topButtons: List<TvTopButton>
        get() = TvTopButton.entries.filter {
            when (it) {
                TvTopButton.ASSISTANT -> assistantAvailable
                TvTopButton.NOTICES -> store.bell
                else -> true
            }
        }
    val focusedTopButton: TvTopButton? get() = if (row < 0) topButtons.getOrNull(topButton) else null
    private val searchButton get() = topButtons.indexOf(TvTopButton.SEARCH)
    // The rail style: the focus can sit on a row's icon in the rail, left of
    // its cards. Each row remembers the card it was left on.
    var onRail by mutableStateOf(false)
        private set
    private val colMemory = HashMap<String, Int>()
    // The focus is on the button, under the last row, that opens the apps'
    // rows to customize.
    var onCustomize by mutableStateOf(false)
        private set
    var railControl by mutableStateOf(RailControl.ICON)
        private set
    // The row is being moved: up and down take it along, OK drops it.
    var reordering by mutableStateOf(false)
        private set

    // All apps: the focused cell, -1 for the search field.
    var gridIndex by mutableIntStateOf(0)
        private set
    var query by mutableStateOf("")
    var typing by mutableStateOf(false)
        private set
    // The apps list opened from the "add" card: OK puts the app in the
    // favourites instead of opening it.
    var picking by mutableStateOf(false)
        private set

    // The menu opened by holding OK.
    val menu = TvMenuState(store)
    val menuOpen get() = menu.of != null

    // The rows video apps publish, once the user let the home read them.
    var listings by mutableStateOf(TvListings.EMPTY)
    var channelsAvailable by mutableStateOf(false)
    var channelsAllowed by mutableStateOf(false)

    // Moving a favourite along its row.
    var moving by mutableStateOf(false)
        private set

    // The apps' rows to customize.
    val custom = TvCustomizer(this)
    val welcome = TvWelcome(this, host)
    val center = TvNoticeCenter(this, host)
    val recents = TvRecentsSwitch(this)
    val noticeApps = TvNoticeApps(this)
    val accessHelp = TvAccessHelp(this)

    val settings = TvSettingsPlace()
    val setupPlace = TvSetupPlace(setup)

    var toast by mutableStateOf<TvToast?>(null)
        private set

    fun say(text: String) {
        toast = TvToast(text, (toast?.id ?: 0) + 1)
    }

    fun clearToast(shown: TvToast) {
        if (toast == shown) toast = null
    }

    private val visible by derivedStateOf { apps.filter { it.packageName !in store.hidden } }
    private val byPackage by derivedStateOf { visible.associateBy { it.packageName } }

    fun appOf(packageName: String): TvApp? = byPackage[packageName]

    // The button that opens the apps' rows, once they can exist.
    val customizeShown get() = rail && channelsAvailable

    // An app's row shows when the user turned it on, or by default when the
    // app asked for it (or, never asked, for the app's first row).
    fun channelShown(channel: TvChannel): Boolean = when (channel.key) {
        in store.channelsHidden -> false
        in store.channelsShown -> true
        else -> channel.browsable || listings.channels.filter { it.packageName == channel.packageName }
            .let { own -> own.none { it.browsable } && own.firstOrNull() === channel }
    }

    // Under the welcome, the home shows small on the steps that shape it.
    private val previewed get() = screen == TvScreen.WELCOME
    private val rowsShown get() = screen == TvScreen.HOME || previewed
    val rail get() = (welcome.styleShown.takeIf { previewed } ?: store.style) == TvStore.Style.RAIL

    val rows by derivedStateOf { if (rail) railRows() else classicRows() }

    // The rail style: the favourites with an "add" card (which opens the apps
    // list), then what the apps published. One row always stays.
    // The rows of the apps, or the made-up ones of the welcome's preview.
    var samples by mutableStateOf<List<TvRow>>(emptyList())
    private fun published() =
        if (previewed) samples else programRows(store, listings, ::appOf, ::channelShown)

    private fun railRows(): List<TvRow> {
        val result = ArrayList<TvRow>()
        if (TvStore.Section.FAVOURITES in store.sections) result += favouritesRow()
        result += published()
        return result.ifEmpty { listOf(favouritesRow()) }
    }

    private fun favouritesRow() =
        TvRow(TvStore.Section.FAVOURITES, store.favourites.mapNotNull(byPackage::get), seeAll = true)

    private fun classicRows(): List<TvRow> {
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
        result += published()
        if (TvStore.Section.ALL in store.sections && visible.isNotEmpty()) {
            result += TvRow(TvStore.Section.ALL, visible, true)
        }
        return result
    }

    val grid by derivedStateOf {
        val wanted = fold(query)
        val named = if (wanted.isEmpty()) visible else visible.filter { fold(it.label).contains(wanted) }
        val shown = if (picking) named.filter { it.packageName !in store.favourites } else named
        if (rail) TvLayout.panelGrid(shown) else TvLayout.grid(shown)
    }

    val hiddenCount get() = store.hidden.count { pkg -> apps.any { it.packageName == pkg } }
    val visibleCount get() = visible.size

    // The app the focus is on, wherever it is.
    val focusedApp: TvApp?
        get() = when {
            menuOpen -> menu.of?.app
            rowsShown -> if (onRail || onCustomize) null else rows.getOrNull(row)?.apps?.getOrNull(col)
            screen == TvScreen.APPS -> grid.cells.getOrNull(gridIndex)?.app
            else -> null
        }

    // The program the focus is on, in one of the home's rows.
    val focusedProgram: TvProgram?
        get() = when {
            menuOpen -> menu.of?.program
            rowsShown && !onRail && !onCustomize ->
                rows.getOrNull(row)?.programs?.getOrNull(col)
            else -> null
        }

    // The row whose icon in the rail has the focus.
    val railRow: TvRow?
        get() = if (onRail && screen == TvScreen.HOME) rows.getOrNull(row) else null

    // The card a row was left on, for the rows the focus is not on.
    fun rowCol(index: Int): Int {
        val current = rows.getOrNull(index) ?: return 0
        return if (index == row) col else (colMemory[current.key] ?: 0).coerceIn(0, (current.size - 1).coerceAtLeast(0))
    }

    // The card the focus was put on, by row and card, so it can be found
    // again once the rows change under it (an app opened, hidden, moved).
    private var anchor: Pair<String, String?>? = null

    private fun TvRow.cardKey(index: Int): String? =
        if (hasPrograms) programs.getOrNull(index)?.key else apps.getOrNull(index)?.packageName

    private fun anchorFocus() {
        // Before the apps are loaded a row has only its "add" card: the focus
        // must not be anchored to it.
        if (apps.isEmpty()) {
            anchor = null
            return
        }
        val current = rows.getOrNull(row)
        anchor = current?.let { it.key to it.cardKey(col) }
    }

    fun follow() {
        // Until the apps are loaded, the focus stays on the first card.
        if (apps.isEmpty()) return
        val (key, card) = anchor ?: run {
            clampFocus()
            anchorFocus()
            return
        }
        val r = rows.indexOfFirst { it.key == key }
        if (row >= 0 && r >= 0) {
            row = r
            val c = (0 until rows[r].size).indexOfFirst { rows[r].cardKey(it) == card }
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
        if (screen == TvScreen.WELCOME) return
        toRows()
        onCustomize = false
        colMemory.clear()
        onRail = false
        row = 0
        col = 0
        anchorFocus()
    }

    // The Home key over an app: the home's rows, on the app that was left. An
    // app with no card there leaves the focus where it was.
    fun comeBack() {
        if (screen == TvScreen.WELCOME) return
        toRows()
        val left = store.away
        val focused = focusedApp?.packageName ?: focusedProgram?.packageName ?: railRow?.owner?.packageName
        val target = rows.indexOfFirst { r -> r.apps.any { it.packageName == left } }
        if (focused != left && target >= 0) {
            remember()
            enterRow(target)
            col = rows[target].apps.indexOfFirst { it.packageName == left }
            anchorFocus()
        }
    }

    // Whatever is open over the rows closes.
    private fun toRows() {
        menu.close()
        picking = false
        reordering = false
        railControl = RailControl.ICON
        moving = false
        typing = false
        query = ""
        screen = TvScreen.HOME
    }

    fun open(next: TvScreen) {
        picking = false
        screen = next
        when (next) {
            TvScreen.APPS -> {
                query = ""
                gridIndex = 0
            }
            TvScreen.SETTINGS -> settings.reset()
            TvScreen.SETUP -> setupPlace.reset()
            TvScreen.CUSTOM -> custom.reset()
            TvScreen.NOTICES -> center.reset()
            TvScreen.NOTICE_APPS -> noticeApps.reset()
            TvScreen.HOME, TvScreen.WELCOME, TvScreen.ACCESS -> Unit
        }
    }

    fun move(dx: Int, dy: Int) {
        when {
            menuOpen -> menu.move(dy)
            moving -> if (dx != 0) shiftFavourite(dx)
            screen == TvScreen.HOME -> moveHome(dx, dy)
            screen == TvScreen.APPS -> moveGrid(dx, dy)
            screen == TvScreen.CUSTOM -> custom.move(dx, dy)
            screen == TvScreen.NOTICES -> center.move(dx, dy)
            screen == TvScreen.NOTICE_APPS -> noticeApps.move(dx, dy)
            screen == TvScreen.WELCOME -> welcome.move(dx, dy)
            screen == TvScreen.ACCESS -> accessHelp.move(dy)
            else -> Unit
        }
    }

    private fun moveHome(dx: Int, dy: Int) {
        if (rail) moveRail(dx, dy) else moveHomeFocus(dx, dy)
        anchorFocus()
    }

    // Left from a row's first card leads to its icon in the rail, right goes
    // back; up and down change row, on the rail or not.
    private fun moveRail(dx: Int, dy: Int) {
        val current = rows.getOrNull(row)
        when {
            row < 0 -> if (dy > 0) enterRow(0) else topButton = (topButton + dx).coerceIn(0, topButtons.size - 1)
            current == null -> Unit
            onCustomize || reordering || onRail -> moveOnRail(current, dx, dy)
            dx < 0 && col == 0 -> onRail = true
            dx != 0 -> col = (col + dx).coerceIn(0, current.size - 1)
            else -> stepRow(dy)
        }
    }

    // On the button under the rows, while moving a row, on its controls or
    // on its icon.
    private fun moveOnRail(current: TvRow, dx: Int, dy: Int) {
        when {
            onCustomize -> if (dy < 0) onCustomize = false
            reordering -> if (dy != 0) moveChannelRow(dy)
            railControl != RailControl.ICON -> moveOnControls(dx)
            else -> moveOnIcon(current, dx, dy)
        }
    }

    // An app's row has controls to the left of its icon.
    private fun moveOnIcon(current: TvRow, dx: Int, dy: Int) {
        when {
            dx > 0 -> onRail = false
            dx < 0 -> if (current.channel != null) railControl = RailControl.REORDER
            else -> stepRow(dy)
        }
    }

    // Left goes from the move control to the hide one, right comes back.
    private fun moveOnControls(dx: Int) {
        railControl = when {
            dx < 0 -> RailControl.REMOVE
            dx > 0 && railControl == RailControl.REMOVE -> RailControl.REORDER
            dx > 0 -> RailControl.ICON
            else -> railControl
        }
    }

    // The rows of apps, in order: the ones a row can swap places with.
    private fun channelKeys(): List<String> = rows.mapNotNull { it.channel?.key }

    fun canMove(dy: Int, index: Int = row): Boolean {
        val keys = channelKeys()
        val at = keys.indexOf(rows.getOrNull(index)?.channel?.key)
        return at >= 0 && at + dy in keys.indices
    }

    private fun moveChannelRow(dy: Int) {
        val current = rows.getOrNull(row)?.takeIf { canMove(dy) } ?: return
        val keys = channelKeys().toMutableList()
        val at = keys.indexOf(current.key)
        keys.add(at + dy, keys.removeAt(at))
        store.saveChannelOrder(keys + store.channelOrder.filter { it !in keys })
        row = rows.indexOfFirst { it.key == current.key }
        anchorFocus()
    }

    private fun stepRow(dy: Int) {
        val next = row + dy
        when {
            next == rows.size && customizeShown -> {
                remember()
                onRail = false
                railControl = RailControl.ICON
                onCustomize = true
            }
            next < 0 -> {
                remember()
                row = -1
                onRail = false
                topButton = searchButton
                railControl = RailControl.ICON
            }
            next < rows.size -> {
                remember()
                enterRow(next, keepRail = onRail)
            }
        }
    }

    private fun remember() {
        rows.getOrNull(row)?.let { colMemory[it.key] = col }
    }

    private fun enterRow(index: Int, keepRail: Boolean = false) {
        onCustomize = false
        railControl = RailControl.ICON
        row = index
        onRail = keepRail
        col = (colMemory[rows[index].key] ?: 0).coerceIn(0, (rows[index].size - 1).coerceAtLeast(0))
    }

    private fun moveHomeFocus(dx: Int, dy: Int) {
        if (row < 0) {
            if (dy > 0 && rows.isNotEmpty()) {
                row = 0
                col = col.coerceIn(0, rows[0].size - 1)
            } else if (dx != 0) {
                topButton = (topButton + dx).coerceIn(0, topButtons.size - 1)
            }
            return
        }
        if (dx != 0) col = (col + dx).coerceIn(0, rows[row].size - 1)
        if (dy != 0) {
            val next = row + dy
            if (next < 0) {
                row = -1
                topButton = searchButton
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
        when {
            menuOpen -> runMenu()
            moving -> moving = false
            screen == TvScreen.HOME -> activateHome()
            screen == TvScreen.CUSTOM -> custom.activate()
            screen == TvScreen.NOTICES -> center.activate()
            screen == TvScreen.NOTICE_APPS -> noticeApps.activate()
            screen == TvScreen.ACCESS -> accessHelp.activate()
            screen == TvScreen.WELCOME -> welcome.activate()
            screen == TvScreen.APPS ->
                if (gridIndex < 0) startTyping() else grid.cells.getOrNull(gridIndex)?.let { chosen(it.app) }
            else -> Unit
        }
    }

    private fun activateHome() {
        val current = rows.getOrNull(row)
        when {
            row < 0 -> activateTop()
            current == null -> Unit
            onCustomize -> open(TvScreen.CUSTOM)
            onRail -> activateRail(current)
            current.hasPrograms -> current.programs.getOrNull(col)?.let(host::play)
            else -> current.apps.getOrNull(col)?.let(host::launch) ?: if (rail) startPicking() else open(TvScreen.APPS)
        }
    }

    private fun activateTop() {
        when (focusedTopButton) {
            TvTopButton.SEARCH -> openSearch()
            TvTopButton.NOTICES -> open(TvScreen.NOTICES)
            TvTopButton.SETTINGS -> open(TvScreen.SETTINGS)
            TvTopButton.ANDROID -> host.openAndroidSettings()
            TvTopButton.ASSISTANT -> host.openAssistant()
            null -> Unit
        }
    }

    private fun openSearch() {
        open(TvScreen.APPS)
        gridIndex = -1
        startTyping()
    }

    // The apps list, to choose an app for the favourites.
    private fun startPicking() {
        open(TvScreen.APPS)
        picking = true
    }

    // An app of the apps list: opened, or (picking) added to the favourites,
    // where the focus follows it.
    private fun chosen(app: TvApp) {
        if (!picking) {
            host.launch(app)
            return
        }
        store.saveFavourites(store.favourites + app.packageName)
        picking = false
        screen = TvScreen.HOME
        row = rows.indexOfFirst { it.section == TvStore.Section.FAVOURITES }.coerceAtLeast(0)
        col = store.favourites.indexOf(app.packageName).coerceAtLeast(0)
        onRail = false
        anchorFocus()
        host.message(TvMessage.FAVOURITE_ADDED, app)
    }

    // On a row's icon: the favourites open the apps list, an app's row opens
    // the app, the "up next" row goes into its cards.
    private fun activateRail(current: TvRow) {
        val owner = current.owner
        when {
            reordering -> {
                reordering = false
                railControl = RailControl.ICON
            }
            railControl == RailControl.REORDER -> reordering = true
            railControl == RailControl.REMOVE -> {
                railControl = RailControl.ICON
                hideRow(current)
            }
            current.section == TvStore.Section.FAVOURITES -> open(TvScreen.APPS)
            owner != null -> host.openApp(owner.packageName, current.channel?.appLink())
            else -> onRail = false
        }
    }

    fun back(): Boolean {
        when {
            menuOpen -> menu.close()
            moving -> moving = false
            reordering -> reordering = false
            onCustomize -> onCustomize = false
            railControl != RailControl.ICON -> railControl = RailControl.ICON
            screen != TvScreen.HOME -> backFromScreen()
            rail -> backOnRail()
            else -> return false
        }
        return true
    }

    private fun backFromScreen() {
        when {
            screen == TvScreen.SETUP && setupPlace.welcoming -> reset()
            screen in FROM_SETTINGS -> screen = TvScreen.SETTINGS
            screen == TvScreen.SETTINGS && settings.page != null -> settings.leavePage()
            screen == TvScreen.WELCOME -> welcome.back()
            screen == TvScreen.CUSTOM && custom.app != null -> custom.up()
            else -> {
                screen = if (screen == TvScreen.ACCESS) accessHelp.from else TvScreen.HOME
                picking = false
            }
        }
    }

    // From the cards to the rail, from the top bar to the rows, from the rail
    // to the start.
    private fun backOnRail() {
        when {
            row < 0 -> enterRow(0)
            !onRail -> onRail = true
            else -> {
                colMemory.clear()
                row = 0
                col = 0
                onRail = false
            }
        }
        anchorFocus()
    }

    fun setStyle(style: TvStore.Style) {
        store.style = style
        reset()
    }

    // OK held down: the action chosen in the settings.
    // On a program, its menu.
    fun hold() {
        if (menuOpen || moving || previewed) return
        val program = focusedProgram
        val app = focusedApp
        when {
            onRail && screen == TvScreen.HOME -> openRailMenu()
            program != null -> menu.open(program, rows.getOrNull(row))
            app == null -> Unit
            store.okHold == TvStore.OkHold.MENU -> menu.open(app)
            store.okHold == TvStore.OkHold.INFO -> host.showInfo(app)
            else -> startMoving(app)
        }
    }

    // The remote's menu key, for remotes that have one.
    fun optionsKey() {
        if (menuOpen || previewed) {
            menu.close()
            return
        }
        // On a program or a row icon, the key opens its menu, or acts on its app.
        val program = focusedProgram
        val app = focusedApp ?: program?.let { appOf(it.packageName) }
        when {
            store.optionsKey in PROGRAM_KEYS && onRail && screen == TvScreen.HOME -> openRailMenu()
            store.optionsKey in PROGRAM_KEYS && program != null -> menu.open(program, rows.getOrNull(row))
            else -> runOptionsKey(app)
        }
    }

    private fun runOptionsKey(app: TvApp?) {
        when (store.optionsKey) {
            TvStore.OptionsKey.MENU -> app?.let(menu::open)
            TvStore.OptionsKey.INFO -> app?.let(host::showInfo)
            TvStore.OptionsKey.HIDE -> app?.let(::hide)
            TvStore.OptionsKey.SEARCH -> openSearch()
            TvStore.OptionsKey.SETTINGS -> open(TvScreen.SETTINGS)
            TvStore.OptionsKey.ANDROID_SETTINGS -> host.openAndroidSettings()
        }
    }

    // The favourites row has no menu: it only opens the apps list.
    private fun openRailMenu() {
        val current = rows.getOrNull(row)?.takeIf { it.section != TvStore.Section.FAVOURITES } ?: return
        if (railControl != RailControl.ICON) return
        menu.openRail(current)
    }

    private fun runMenu() {
        val of = menu.of ?: return
        val item = of.items.getOrNull(menu.index)
        if (item is TvMenuItem.Action && !item.enabled) return
        menu.close()
        when (item) {
            is TvMenuItem.Shortcut -> of.app?.let { host.openShortcut(item.shortcut, it) }
            is TvMenuItem.Action ->
                if (of.app != null) runAppMenu(item.action, of.app) else runProgramMenu(item.action, of.program, of.row)
            null -> Unit
        }
    }

    private fun runAppMenu(action: TvMenuAction, app: TvApp) {
        when (action) {
            TvMenuAction.OPEN -> host.launch(app)
            TvMenuAction.ADD_FAVOURITE, TvMenuAction.REMOVE_FAVOURITE -> {
                val adding = app.packageName !in store.favourites
                store.toggleFavourite(app.packageName)
                host.message(if (adding) TvMessage.FAVOURITE_ADDED else TvMessage.FAVOURITE_REMOVED, app)
            }
            TvMenuAction.MOVE -> startMoving(app)
            TvMenuAction.HIDE -> hide(app)
            TvMenuAction.INFO -> host.showInfo(app)
            TvMenuAction.UNINSTALL -> host.uninstall(app)
            TvMenuAction.OPEN_APP, TvMenuAction.HIDE_ROW -> Unit
        }
    }

    // A program's menu, or (with no [program]) a row icon's.
    private fun runProgramMenu(action: TvMenuAction, program: TvProgram?, programRow: TvRow?) {
        when (action) {
            TvMenuAction.OPEN -> program?.let(host::play)
            TvMenuAction.OPEN_APP -> (program?.packageName ?: programRow?.owner?.packageName)
                ?.let { host.openApp(it, programRow?.channel?.appLink()) }
            TvMenuAction.HIDE_ROW -> programRow?.let(::hideRow)
            else -> Unit
        }
    }

    private fun hideRow(row: TvRow) {
        val channel = row.channel
        if (channel != null) {
            store.showChannel(channel.key, false)
        } else {
            row.section?.let { setSection(it, false) }
        }
        clampFocus()
        host.message(TvMessage.ROW_HIDDEN)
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
            menu.open(app)
            return
        }
        screen = TvScreen.HOME
        row = favourites
        col = index
        onRail = false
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

    fun showAllApps() {
        if (store.hidden.isEmpty()) return
        store.showAll()
        host.message(TvMessage.ALL_SHOWN)
    }

    companion object {
        const val RECENT_COUNT = 10
        private val FROM_SETTINGS = setOf(TvScreen.SETUP, TvScreen.NOTICE_APPS)
        private val PROGRAM_KEYS = setOf(TvStore.OptionsKey.MENU, TvStore.OptionsKey.HIDE)

        // Case and accents left out, so "eco" finds "Écoute".
        fun fold(text: String): String =
            Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").trim()
    }
}
