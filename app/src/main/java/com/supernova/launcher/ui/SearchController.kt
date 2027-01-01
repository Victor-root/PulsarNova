package com.supernova.launcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.provider.ContactsContract
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.databinding.ActivityLauncherBinding
import com.supernova.launcher.databinding.ViewSearchOverlayBinding
import com.supernova.launcher.runLogged
import com.supernova.launcher.search.AppSearchProvider
import com.supernova.launcher.search.ContactSearchProvider
import com.supernova.launcher.search.MathSearchProvider
import com.supernova.launcher.search.SearchOrchestrator
import com.supernova.launcher.search.SearchResult
import com.supernova.launcher.search.ShortcutSearchProvider
import com.supernova.launcher.search.SearchChip
import com.supernova.launcher.search.WebSearchProvider
import com.supernova.launcher.search.forSearch
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.SurfaceId
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// Owns the global search overlay: ViewStub-lazy inflation, the orchestrator
// and its providers, the results adapter, and IME choreography. Launch paths
// route back through LauncherActivity so reveal animations and launch counts
// apply exactly as they do everywhere else.
class SearchController(
    private val binding: ActivityLauncherBinding,
    private val viewModel: LauncherViewModel,
    private val scope: CoroutineScope,
    private val onLaunchApp: (View?, LaunchableApp) -> Unit,
    private val onLaunchShortcut: (View?, SearchResult.Shortcut) -> Unit,
    // A link and the page to try when no app takes it; false when nothing
    // opened, and the search stays open.
    private val onOpenUri: (String, String?) -> Boolean,
    // The top hit's gear: the system App info page for the app.
    private val onAppInfo: (LaunchableApp) -> Unit = {},
    // Folder search (D3): cheap name hits, match-time icons, and the opener.
    private val folderHits: () -> List<com.supernova.launcher.search.FolderSearchProvider.Hit> = { emptyList() },
    private val folderIcon: (com.supernova.launcher.search.FolderSearchProvider.Hit) -> android.graphics.drawable.Drawable? = { null },
    private val onOpenFolder: (SearchResult.Folder) -> Unit = {},
    // Custom cards matched by name render as full cards; the activity builds
    // the binder so launches route (and hide the overlay) its way.
    private val cardBinder: CardViewBinder? = null,
    // The drawer's column count, which the app tiles share so they line up
    // with the drawer's grid in either orientation.
    private val drawerColumns: (() -> Int)? = null,
    // The drawer's grid tile with Rows set (its row height, icon box and
    // fit), which the app tiles copy so their rows sit as close as the
    // drawer's; null keeps the tiles at their own height.
    private val drawerTiles: ((rowPx: Int) -> AppDrawerAdapter.TileLook?)? = null,
    // The overlay has opened, full screen or as the inset window.
    private val onShown: (fullScreen: Boolean) -> Unit = {},
    // The overlay has closed.
    private val onHidden: () -> Unit = {},
    // Long-presses on an app, an app shortcut or a drawer folder in the
    // results, on either surface: the item's menu, and a drag to the home
    // screen.
    private val onAppLongPress: (View, LaunchableApp) -> Unit = { _, _ -> },
    private val onShortcutLongPress: (View, SearchResult.Shortcut) -> Unit = { _, _ -> },
    private val onFolderLongPress: (View, SearchResult.Folder) -> Unit = { _, _ -> },
    // The private space's row: its name while the phone has one, and its
    // icon. onOpenFolder opens it.
    private val privateSpaceLabel: () -> String? = { null },
    private val privateSpaceIcon: () -> android.graphics.drawable.Drawable? = { null }
) {

    private var overlay: ViewSearchOverlayBinding? = null
    private var overlaySurface: Surface? = null
    private var drawerSurface: Surface? = null
    private var appliedStyle: List<Any?>? = null
    private var suppressQueryEvents = false
    private var windowMotion: SearchWindowMotion? = null
    private val keyboard = KeyboardGate { overlay?.root }
    private var tab = com.supernova.launcher.data.SearchWindowTab.RECENT
    private var windowCorner = 0f
    private val headerStyle = SearchHeaderStyle(binding.root)
    private var emptyNote: EmptyListNote? = null

    // One place the results render. The drawer search is the search
    // window, so there are two: the overlay, and the app drawer's own field
    // with a results list standing in for the drawer's.
    private inner class Surface(
        val input: android.widget.EditText,
        val ghost: android.widget.TextView,
        val results: androidx.recyclerview.widget.RecyclerView,
        val cards: CardViewBinder?,
        // After an app or shortcut launch.
        private val onLaunched: () -> Unit,
        // After anything else that leaves search behind (a web search, a
        // contact, a folder, App info).
        private val onDismissed: () -> Unit,
        // What an empty query shows.
        val onEmptyQuery: (Surface) -> Unit
    ) {
        // A query that led somewhere is kept for the empty window's
        // Recent searches.
        fun afterLaunch() {
            rememberQuery(input.text?.toString().orEmpty())
            onLaunched()
        }

        fun dismiss() {
            rememberQuery(input.text?.toString().orEmpty())
            onDismissed()
        }

        var lastResults: List<SearchResult> = emptyList()
        var appliedStyle: List<Any?>? = null
        val topHitShortcuts = TopHitShortcuts(scope, viewModel.appCatalog())
        val orchestrator: SearchOrchestrator = buildOrchestrator(cards != null)
        val adapter: SearchResultsAdapter =
            SearchResultsAdapter(viewModel.appCatalog(), adapterCallbacks(this)) {
                viewModel.state.value.pausedApps
            }.also { created ->
                cards?.let(created::setCardBinder)
                results.adapter = created
                results.itemAnimator = null
                results.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(results.context)
            }
    }

    // The app drawer's hand-off: it forwards its field's text and the IME's
    // search action, and shows the results list while a query is typed.
    interface DrawerSearch {
        fun query(text: String)

        fun submit()
    }

    fun attachDrawer(
        input: android.widget.EditText,
        ghost: android.widget.TextView,
        results: androidx.recyclerview.widget.RecyclerView,
        cards: CardViewBinder?,
        afterLaunch: () -> Unit,
        dismiss: () -> Unit
    ): DrawerSearch {
        val surface = Surface(
            input, ghost, results, cards, afterLaunch, dismiss,
            onEmptyQuery = { it.adapter.clear() }
        )
        surface.adapter.showNoMatches = false
        drawerSurface = surface
        return object : DrawerSearch {
            override fun query(text: String) = onQueryChanged(surface, text)

            override fun submit() = onSearchAction(surface)
        }
    }

    // Shared between the immediate tier and the shortcut provider, so both
    // agree on which apps matched.
    private val appProvider = AppSearchProvider(
        apps = { viewModel.searchableApps() },
        launchCounts = { viewModel.launchCounts() }
    )

    var isOpen = false
        private set

    // The empty window's Recent searches, newest first; read when the
    // window opens (the store is read off the main thread).
    private var recentQueries: List<String> = emptyList()

    // Not while the keyboard is in private mode, nor with recent searches off: nothing typed is kept then.
    private fun rememberQuery(query: String) {
        val trimmed = query.trim()
        val prefs = viewModel.state.value.prefs
        if (trimmed.isEmpty() || prefs.searchPrivateKeyboard || !prefs.searchHistory) return
        viewModel.recordSearch(trimmed)
        recentQueries = (listOf(trimmed) + recentQueries.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(com.supernova.launcher.data.LauncherPreferences.MAX_RECENT_SEARCHES)
    }

    private fun loadRecentQueries() {
        scope.launch {
            val loaded = viewModel.recentSearches()
            if (loaded == recentQueries) return@launch
            recentQueries = loaded
            if (isOpen && overlay?.searchInput?.text.isNullOrBlank()) showZeroState()
        }
    }

    private fun removeRecentQuery(query: String) {
        recentQueries = recentQueries - query
        scope.launch { viewModel.removeRecentSearch(query) }
        showZeroState()
    }

    private fun clearRecentQueries() {
        val cleared = recentQueries
        recentQueries = emptyList()
        scope.launch { cleared.forEach { viewModel.removeRecentSearch(it) } }
        showZeroState()
    }

    // A recent search tapped: typed back in, so its results are on screen.
    private fun runRecentQuery(query: String) {
        val input = overlay?.searchInput ?: return
        input.setText(query)
        input.setSelection(query.length)
    }

    // A pinned recent search lands here: open as usual, then type the query in
    // so the results are already on screen.
    fun open(query: String) {
        open()
        val ui = ensureInflated()
        ui.searchInput.setText(query)
        ui.searchInput.setSelection(query.length)
    }

    fun open() {
        val ui = ensureInflated()
        applyStyle(ui)
        applyImeOptions(ui)
        if (isOpen) {
            ui.searchInput.requestFocus()
            return
        }
        isOpen = true
        showPillEnd(ui, hasText = false)
        onShown(!windowMode())
        tab = viewModel.state.value.prefs.searchWindowTab
        showZeroState()
        loadRecentQueries()
        // From the top, where Recent searches sit, whatever was scrolled to
        // last time.
        ui.searchResults.scrollToPosition(0)
        ui.root.visibility = View.VISIBLE
        ui.root.animate().cancel()
        keyboard.cancel()
        binding.searchBackdrop.visibility = if (windowMode()) View.VISIBLE else View.GONE
        val prefs = viewModel.state.value.prefs
        ui.root.translationY = 0f
        if (windowMode()) {
            if (Animations.enabled(prefs)) windowMotion?.open(Animations.factor(prefs)) else windowMotion?.settle()
        } else if (Animations.enabled(prefs)) {
            ui.root.alpha = 0f
            ui.root.translationY = binding.root.dp(24f)
            ui.root.animate()
                .alpha(1f).translationY(0f)
                .setDuration(Animations.duration(prefs, 160L))
                .setInterpolator(Motion.OUT)
                .start()
        } else {
            ui.root.alpha = 1f
        }
        ui.searchInput.requestFocus()
        ui.searchInput.post {
            imm()?.showSoftInput(ui.searchInput, 0)
        }
    }

    fun hide() {
        if (!isOpen) return
        isOpen = false
        overlaySurface?.topHitShortcuts?.clear()
        onHidden()
        val ui = overlay ?: return
        overlaySurface?.orchestrator?.cancel()
        suppressQueryEvents = true
        ui.searchInput.text?.clear()
        suppressQueryEvents = false
        ui.searchGhost.text = null
        ui.searchInput.clearFocus()
        imm()?.hideSoftInputFromWindow(ui.searchInput.windowToken, 0)
        ui.root.animate().cancel()
        val prefs = viewModel.state.value.prefs
        val animated = Animations.enabled(prefs)
        if (animated && windowMode()) {
            // The keyboard goes down first, then the panel fades.
            keyboard.afterDown { windowMotion?.close(Animations.factor(prefs), ::finishHide) }
        } else if (animated) {
            ui.root.animate()
                .alpha(0f).translationY(binding.root.dp(16f))
                .setDuration(Animations.duration(prefs, 140L))
                .setInterpolator(Motion.OUT)
                .withEndAction(::finishHide)
                .start()
        } else {
            ui.root.alpha = 0f
            finishHide()
        }
    }

    private fun finishHide() {
        if (isOpen) return
        overlay?.root?.visibility = View.GONE
        binding.searchBackdrop.visibility = View.GONE
    }

    private fun windowMode(): Boolean = SearchBarConfig.searchesInWindow(viewModel.state.value.prefs)

    // The window rotated or was resized. The tiles' columns follow the
    // drawer's, which follow the width, and a query's rows were cut to the
    // old count, so a surface showing results runs its query again.
    fun onWindowResized() {
        overlaySurface?.appliedStyle = null
        drawerSurface?.appliedStyle = null
        refresh()
    }

    // What the results were made from has changed - an app hidden, renamed
    // or installed, a drawer folder renamed or refilled, often from one of
    // their own menus: a surface showing results runs its query again. Left
    // as they were, a renamed folder's row opened nothing (it goes by name).
    fun refresh() {
        overlaySurface?.let { surface ->
            if (isOpen) onQueryChanged(surface, surface.input.text?.toString().orEmpty())
        }
        drawerSurface?.let { surface ->
            val query = surface.input.text?.toString().orEmpty()
            if (query.isNotBlank()) onQueryChanged(surface, query)
        }
    }

    // Wallpaper-palette changes arrive without a prefs emission; drop the
    // guard so the next open re-resolves the surface.
    fun invalidateStyle() {
        appliedStyle = null
        overlaySurface?.appliedStyle = null
        drawerSurface?.appliedStyle = null
        overlay?.let(::applyStyle)
    }

    private fun ensureInflated(): ViewSearchOverlayBinding {
        overlay?.let { return it }
        val root = binding.searchStub.inflate()
        val ui = ViewSearchOverlayBinding.bind(root)
        overlay = ui
        root.visibility = View.GONE
        // The floating window's surroundings: a tap there closes search,
        // where before it reached the icons and dock left showing.
        binding.searchBackdrop.setOnClickListener { hide() }

        // The window is adjustNothing and edge-to-edge, so the panel pads
        // itself out of the system bars. The keyboard overlaps the panel, but
        // the results pad past it: a list that nearly fits can't be dragged,
        // so the drag that drops the keyboard never came and its last rows
        // stayed under it (#284). WINDOW mode's card already starts below
        // the status bar (its top margin clears it), so it pads only by what
        // the margin leaves, and it is sized by its list instead of the
        // screen: the list is capped where the keyboard (or the card's own
        // bottom gap) begins, so a short list leaves a short card (#456).
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            SearchPanelInsets.apply(ui, view, insets, windowMode())
            keyboard.onInsets(insets)
            insets
        }
        root.requestApplyInsets()

        val surface = Surface(
            ui.searchInput, ui.searchGhost, ui.searchResults, cardBinder,
            onLaunched = ::hide, onDismissed = ::hide,
            onEmptyQuery = { showZeroState() }
        )
        overlaySurface = surface
        windowMotion = SearchWindowMotion(
            panel = root,
            content = listOf(ui.searchTabs, ui.searchResults),
            cornerPx = { windowCorner },
            barPx = { binding.root.dp(WINDOW_BAR_ALONE_DP) }
        )
        emptyNote = EmptyListNote(ui.searchResults)
        ui.searchTabs.onSelected = { selected ->
            tab = selected
            viewModel.set(com.supernova.launcher.data.Pref.searchWindowTab, selected)
            showZeroState()
        }
        ui.searchClear.setOnClickListener { ui.searchInput.text?.clear() }
        ui.searchPlay.setOnClickListener {
            val query = ui.searchInput.text?.toString().orEmpty().trim()
            if (onOpenUri(SearchChip.PLAY_STORE.url(query), SearchChip.PLAY_STORE.fallbackUrl(query))) hide()
        }

        // A finger drag on the results takes the keyboard down, as in the
        // drawer, so the whole list can be read.
        ui.searchResults.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: androidx.recyclerview.widget.RecyclerView, newState: Int) {
                if (newState == androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_DRAGGING &&
                    ui.searchInput.hasFocus()
                ) {
                    ui.searchInput.clearFocus()
                    imm()?.hideSoftInputFromWindow(ui.searchInput.windowToken, 0)
                }
            }
        })

        ui.searchInput.doAfterTextChanged { text ->
            if (suppressQueryEvents) return@doAfterTextChanged
            val query = text?.toString().orEmpty()
            onQueryChanged(surface, query)
        }
        ui.searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                onSearchAction(surface)
                true
            } else {
                false
            }
        }
        return ui
    }

    private fun buildOrchestrator(hasCards: Boolean): SearchOrchestrator {
        val context = binding.root.context
        val immediate = listOf(
            MathSearchProvider(),
            appProvider,
            com.supernova.launcher.search.FolderSearchProvider(folderHits, folderIcon),
            com.supernova.launcher.search.PrivateSpaceSearchProvider(privateSpaceLabel, privateSpaceIcon),
            com.supernova.launcher.search.CardSearchProvider { viewModel.feedCards() },
            WebSearchProvider { com.supernova.launcher.search.WebEngine.of(viewModel.state.value.prefs) }
        )
        val async = listOf(
            ShortcutSearchProvider(
                context = context,
                matchedApps = { query ->
                    appProvider.search(query).mapNotNull { (it as? SearchResult.App)?.app }
                },
                userForSerial = { viewModel.appCatalog().userForSerial(it) },
                iconOf = { viewModel.appCatalog().shortcutIcon(it) },
                searchableApps = { viewModel.searchableApps() },
                nonDefaultApps = { com.supernova.launcher.search.NonDefaultApps.of(context.applicationContext) }
            ),
            ContactSearchProvider(context.applicationContext) {
                viewModel.state.value.prefs.searchContactCards
            }
        )
        return SearchOrchestrator(
            immediateProviders = immediate,
            asyncProviders = async,
            scope = scope,
            isEnabled = { id -> providerEnabled(id, hasCards) }
        )
    }

    private fun providerEnabled(id: String, hasCards: Boolean): Boolean {
        val prefs = viewModel.state.value.prefs
        return when (id) {
            MathSearchProvider.ID -> prefs.searchCalculator
            ShortcutSearchProvider.ID -> prefs.searchShortcuts
            com.supernova.launcher.search.FolderSearchProvider.ID -> prefs.searchFolders
            com.supernova.launcher.search.CardSearchProvider.ID -> prefs.searchCards && hasCards
            ContactSearchProvider.ID -> prefs.searchContacts && prefs.searchShortcuts
            else -> true
        }
    }

    // The pill's end: the Play Store search while the field is empty (window
    // only), the clear button once something is typed.
    private fun showPillEnd(ui: ViewSearchOverlayBinding, hasText: Boolean) {
        ui.searchClear.visibility = if (hasText) View.VISIBLE else View.GONE
        ui.searchPlay.visibility = if (windowMode() && !hasText) View.VISIBLE else View.GONE
    }

    private fun onQueryChanged(surface: Surface, query: String) {
        if (surface === overlaySurface) overlay?.let { showPillEnd(it, query.isNotBlank()) }
        if (surface === overlaySurface && query.isNotBlank()) showTabs(false)
        if (query.isBlank()) {
            surface.orchestrator.cancel()
            surface.topHitShortcuts.clear()
            surface.lastResults = emptyList()
            surface.ghost.text = null
            surface.onEmptyQuery(surface)
        } else {
            styleSurface(surface)
            surface.orchestrator.search(query) { results ->
                surface.lastResults = results
                submitResults(surface, query.trim())
                showCompletion(surface, query, results)
            }
        }
    }

    private fun submitResults(surface: Surface, query: String) {
        val prefs = viewModel.state.value.prefs
        surface.adapter.submitResults(surface.lastResults, query, topHit(surface, query), prefs, prefs.searchAppsOneRow)
    }

    // The list's colors and column count, per surface and only when the
    // style actually changed: the plate's text and accent, and the POPUP
    // surface for cards (custom and the top hit), as in the feed.
    private fun styleSurface(surface: Surface) {
        val prefs = viewModel.state.value.prefs
        val columns = gridColumns()
        surface.adapter.windowed = surface === overlaySurface && windowMode()
        // The window's rows are the reference's own height, the drawer's tile fitted to it. Not in
        // the key: the submit that follows every call rebinds the tiles.
        val rowPx = if (surface.adapter.windowed) (binding.root.dp(WINDOW_ROW_DP)).roundToInt() else 0
        surface.adapter.tileLook = drawerTiles?.invoke(rowPx)
        val key = listOf(
            prefs.styleConfig, prefs.paletteSource, prefs.paletteSeed, prefs.accentColor,
            prefs.labelSize, prefs.labelColor, prefs.labelFont, prefs.labelConfig, columns
        )
        if (key == surface.appliedStyle) return
        surface.appliedStyle = key
        val styles = Styles.resolve(binding.root.context, prefs)
        val plate = styles.of(if (surface === overlaySurface) SurfaceId.SEARCH_WINDOW else SurfaceId.DRAWER)
        val cards = styles.of(SurfaceId.CARDS)
        surface.adapter.columns = columns
        surface.adapter.setAppearance(
            plate.accent, plate.text, ColorUtils.blendARGB(plate.surface, plate.text, CARD_TINT), plate.text
        )
        surface.cards?.setAppearance(cards.surface, cards.text, cards.accent)
    }

    // Inline completion: the best match appears after the caret, dimmed: its
    // remaining letters when it starts with what was typed, else its whole
    // name after a dash. Enter already launches that app. The ghost keeps the
    // typed letters as transparent text so the remainder lands exactly where
    // the field's own text ends; it stays hidden when the line would not fit,
    // since the field would scroll and the ghost would not.
    private fun showCompletion(surface: Surface, query: String, results: List<SearchResult>) {
        val ghost = surface.ghost
        val app = (results.firstOrNull { it is SearchResult.App } as? SearchResult.App)?.app
        val label = app?.label
        if (query.isEmpty() || label == null) {
            ghost.text = null
            return
        }
        val full = if (label.forSearch().startsWith(query.forSearch())) {
            query + label.substring(query.length)
        } else {
            "$query$COMPLETION_JOINER$label"
        }
        val available = ghost.width - ghost.paddingLeft - ghost.paddingRight
        if (available > 0 && ghost.paint.measureText(full) > available) {
            ghost.text = null
            return
        }
        ghost.text = android.text.SpannableString(full).apply {
            setSpan(
                android.text.style.ForegroundColorSpan(android.graphics.Color.TRANSPARENT),
                0, query.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    // Top hit: once the query is a few letters, or whatever its length when
    // only one app matches, the best match becomes a card carrying its own
    // shortcuts.
    private fun topHit(surface: Surface, query: String): SearchResultsAdapter.TopHit? {
        val apps = surface.lastResults.filterIsInstance<SearchResult.App>()
        val app = apps.firstOrNull()?.app?.takeIf { query.length >= TOP_HIT_MIN_CHARS || apps.size == 1 }
        val shortcuts = surface.topHitShortcuts.forApp(app) {
            submitResults(surface, surface.input.text.toString().trim())
        }
        return app?.let { SearchResultsAdapter.TopHit(it, shortcuts) }
    }

    // The app tiles follow the drawer's column setting; automatic means as
    // many 72dp cells as fit.
    private fun gridColumns(): Int {
        drawerColumns?.let { return it().coerceAtLeast(1) }
        val prefs = viewModel.state.value.prefs
        if (prefs.drawerColumns > 0) return prefs.drawerColumns
        val metrics = binding.root.resources.displayMetrics
        return (metrics.widthPixels / (72 * metrics.density)).toInt().coerceIn(3, 8)
    }

    // Enter opens the first result, else falls through to a web search - the
    // drawer's enter-to-launch feel, extended.
    private fun onSearchAction(surface: Surface) {
        val query = surface.input.text?.toString().orEmpty().trim()
        if (query.isEmpty()) return
        when (val first = SearchResult.firstOpenable(surface.lastResults)) {
            is SearchResult.App -> {
                onLaunchApp(null, first.app)
                surface.afterLaunch()
            }
            is SearchResult.Folder -> {
                onOpenFolder(first)
                surface.dismiss()
            }
            is SearchResult.Shortcut -> {
                onLaunchShortcut(null, first)
                surface.afterLaunch()
            }
            is SearchResult.Contact -> {
                openContact(first)
                surface.dismiss()
            }
            else -> {
                val engine = com.supernova.launcher.search.WebEngine.of(viewModel.state.value.prefs)
                if (onOpenUri(engine.searchUrl(query), engine.fallbackUrl(query))) surface.dismiss()
            }
        }
    }

    private fun adapterCallbacks(surface: Surface) = SearchResultsAdapter.Callbacks(
        onApp = { view, app ->
            onLaunchApp(view, app)
            surface.afterLaunch()
        },
        onShortcut = { view, shortcut ->
            onLaunchShortcut(view, shortcut)
            surface.afterLaunch()
        },
        onContact = { contact ->
            openContact(contact)
            surface.dismiss()
        },
        onContactCall = { number ->
            runLogged("dial contact") {
                binding.root.context.startActivity(
                    Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:$number"))
                )
            }
            surface.dismiss()
        },
        onContactMessage = { number ->
            runLogged("message contact") {
                binding.root.context.startActivity(
                    Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:$number"))
                )
            }
            surface.dismiss()
        },
        onChip = { chip, query ->
            val engine = com.supernova.launcher.search.WebEngine(chip, viewModel.state.value.prefs.searchWebCustomUrl)
            if (onOpenUri(engine.searchUrl(query), engine.fallbackUrl(query))) surface.dismiss()
        },
        onWeb = { web ->
            if (onOpenUri(web.engine.searchUrl(web.query), web.engine.fallbackUrl(web.query))) surface.dismiss()
        },
        onCopyCalculation = ::copyToClipboard,
        onFrequentApp = { view, app ->
            onLaunchApp(view, app)
            surface.afterLaunch()
        },
        onFolder = { folder ->
            onOpenFolder(folder)
            surface.dismiss()
        },
        onAppInfo = { app ->
            onAppInfo(app)
            surface.dismiss()
        },
        onAppLongPress = onAppLongPress,
        onShortcutLongPress = onShortcutLongPress,
        onFolderLongPress = onFolderLongPress,
        onRecent = ::runRecentQuery,
        onRemoveRecent = ::removeRecentQuery,
        onClearRecents = ::clearRecentQueries
    )

    // The empty search window: recent searches, suggested shortcuts, the
    // recently opened apps, then - under a hairline - the drawer's folders
    // and every app that isn't in one. The floating window is not a second
    // drawer: it shows a tab's apps instead (#456).
    private fun showZeroState() {
        if (windowMode()) {
            showWindowApps()
            return
        }
        val frequent = viewModel.recentApps(gridColumns())
        // Suggested shortcuts are app shortcuts too: "Search app shortcuts"
        // off leaves them out (#510).
        val shortcuts = if (viewModel.state.value.prefs.searchShortcuts) {
            SuggestedShortcuts.pills(viewModel)
        } else {
            emptyList()
        }
        // Folder members live inside their folder, as in the drawer.
        // A folder inside another (#229) lives inside it too.
        val groups = viewModel.drawerFolderGroups().filter { viewModel.drawerFolderHasContent(it) }
        val inFolders = groups.filter { viewModel.leavesMainList(it) }.flatMapTo(HashSet()) { it.members }
        val shown = groups.filterNot { com.supernova.launcher.data.TabFolders.keyOf(it.id) in inFolders }
        val folders = shown.map { group ->
            SearchResult.Folder(
                itemId = null, groupId = group.id, label = group.name,
                icon = folderIcon(com.supernova.launcher.search.FolderSearchProvider.Hit(null, group.id, group.name))
            )
        }
        val allApps = com.supernova.launcher.data.LabelOrder.sorted(
            viewModel.visibleApps().filterNot { viewModel.hiddenKey(it) in inFolders }
        ) { it.label }
        val surface = overlaySurface ?: return
        styleSurface(surface)
        surface.adapter.submitZeroState(
            viewModel.state.value.prefs, shortcuts, frequent, allApps, folders,
            recentQueries.takeIf { viewModel.state.value.prefs.searchHistory }.orEmpty()
        )
    }

    // The window's empty state: the selected tab's apps in the drawer's grid,
    // two rows of them.
    private fun showWindowApps() {
        val surface = overlaySurface ?: return
        val count = gridColumns() * WINDOW_ROWS
        val prefs = viewModel.state.value.prefs
        styleSurface(surface)
        showTabs(true)
        overlay?.searchTabs?.select(tab)
        val opened = when (tab) {
            com.supernova.launcher.data.SearchWindowTab.FREQUENT -> viewModel.frequentApps(count)
            com.supernova.launcher.data.SearchWindowTab.RECENT -> viewModel.recentApps(count)
            com.supernova.launcher.data.SearchWindowTab.NEW_UPDATED -> emptyList()
        }
        surface.adapter.submitWindowApps(prefs, opened)
        emptyNote?.text = tab.emptyText?.takeIf { opened.isEmpty() }?.let(binding.root.context::getString)
        if (tab == com.supernova.launcher.data.SearchWindowTab.NEW_UPDATED) showNewestApps(surface, count)
    }

    private fun showNewestApps(surface: Surface, count: Int) {
        val shown = tab
        scope.launch {
            val apps = viewModel.newestApps(count)
            if (isOpen && tab == shown && overlay?.searchInput?.text.isNullOrBlank()) {
                surface.adapter.submitWindowApps(viewModel.state.value.prefs, apps)
            }
        }
    }

    // The tabs, with their two rows of room under them; away while typing.
    private fun showTabs(shown: Boolean) {
        val ui = overlay ?: return
        ui.searchTabs.visibility = if (shown) View.VISIBLE else View.GONE
        if (!shown) emptyNote?.text = null
        // The list's cap leaves the tabs their room.
        ViewCompat.requestApplyInsets(ui.root)
        ui.searchResults.minimumHeight = if (shown) (overlaySurface?.adapter?.tileLook?.rowPx ?: 0) * WINDOW_ROWS else 0
    }

    private fun openContact(contact: SearchResult.Contact) {
        val uri = ContactsContract.Contacts.getLookupUri(contact.contactId, contact.lookupKey)
        runLogged("open contact") {
            binding.root.context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        }
    }

    private fun copyToClipboard(value: String) {
        val context = binding.root.context
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("calculation", value))
        Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
    }

    private fun applyStyle(ui: ViewSearchOverlayBinding) {
        val prefs = viewModel.state.value.prefs
        val key = listOf(
            prefs.searchBarConfig, prefs.themedIcons,
            prefs.styleConfig, prefs.paletteSource, prefs.paletteSeed, prefs.accentColor,
            prefs.labelSize, prefs.labelColor, prefs.labelFont, prefs.searchWindowMode,
            prefs.searchWindowHint
        )
        if (key == appliedStyle) return
        appliedStyle = key
        val styles = Styles.resolve(binding.root.context, prefs)
        // Search window: the plate wears its own surface, the drawer's until
        // styled, and the pill on it the search bar's, so the two read as
        // bar-on-drawer the way the drawer's own field does. A style-picker
        // alpha below 1.0 is a deliberate user choice and passes through.
        // WINDOW mode (D2) floats the panel as a rounded inset card instead
        // of the full-screen sheet.
        val resolved = styles.of(SurfaceId.SEARCH_WINDOW)
        val bar = styles.of(SurfaceId.SEARCH_BAR)
        val windowMode = windowMode()
        val params = ui.root.layoutParams as? android.view.ViewGroup.MarginLayoutParams
        if (params != null) {
            val side = if (windowMode) binding.root.dp(WINDOW_SIDE_DP).toInt() else 0
            params.leftMargin = side
            params.rightMargin = side
            // The inset listener sets the window's distance from the top.
            params.topMargin = 0
            params.bottomMargin = 0
            // The floating card wraps its list; the full-screen sheet fills
            // the window.
            params.height = if (windowMode) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT
            ui.root.layoutParams = params
            // The inset listener caps the card's list from these margins.
            ViewCompat.requestApplyInsets(ui.root)
        }
        (ui.searchResults.layoutParams as? LinearLayout.LayoutParams)?.let { list ->
            list.height = if (windowMode) ViewGroup.LayoutParams.WRAP_CONTENT else 0
            list.weight = if (windowMode) 0f else 1f
            ui.searchResults.layoutParams = list
        }
        if (windowMode) {
            windowCorner = resolved.cornerRadiiDp?.firstOrNull()?.let { binding.root.dp(it) }
                ?: binding.root.dp(WINDOW_CORNER_DP)
            ui.root.background = com.supernova.launcher.ui.theme.SurfaceShapes.background(
                resolved.surface,
                resolved.cornerRadiiDp?.let { radii -> FloatArray(radii.size) { binding.root.dp(radii[it]) } },
                windowCorner
            )
            windowMotion?.attach()
            headerStyle.window(ui, resolved, prefs.searchWindowHint)
            emptyNote?.setColor(resolved.text)
        } else {
            ui.root.setBackgroundColor(resolved.surface)
            windowMotion?.detach()
            showTabs(false)
            headerStyle.sheet(ui, prefs, bar)
        }
        overlaySurface?.let { surface ->
            surface.appliedStyle = null
            styleSurface(surface)
        }
    }

    // IME_FLAG_NO_PERSONALIZED_LEARNING is applied before focus, so the flag
    // is present when the input connection starts. No full-screen keyboard
    // (a phone in landscape): the live results stay in view while typing.
    private fun applyImeOptions(ui: ViewSearchOverlayBinding) {
        val privateKeyboard = viewModel.state.value.prefs.searchPrivateKeyboard
        val target = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_FLAG_NO_FULLSCREEN or
            (if (privateKeyboard) EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING else 0)
        if (ui.searchInput.imeOptions != target) {
            ui.searchInput.imeOptions = target
        }
    }

    private fun imm(): InputMethodManager? =
        binding.root.context.getSystemService(InputMethodManager::class.java)


    private companion object {
        // The window as measured on the reference: its margins, corner, its
        // rows, and the bar alone that the open starts from.
        const val WINDOW_SIDE_DP = 8f
        const val WINDOW_CORNER_DP = 16f
        const val WINDOW_ROWS = 2
        const val WINDOW_ROW_DP = 107.67f
        const val WINDOW_BAR_ALONE_DP = 43
        const val TOP_HIT_MIN_CHARS = 3
        // How far a card's color goes from the window's toward its text's.
        const val CARD_TINT = 0.094f
        const val COMPLETION_JOINER = " - "
    }
}
