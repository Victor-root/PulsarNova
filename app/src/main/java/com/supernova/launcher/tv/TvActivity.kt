package com.supernova.launcher.tv

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.R
import com.supernova.launcher.notification.SupernovaNotificationListener
import com.supernova.launcher.ui.PendingStarts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The Android TV home: enabled in place of LauncherActivity on a TV (see the
// manifest). Draws with Compose and takes the remote's keys itself.
class TvActivity : ComponentActivity() {

    private lateinit var store: TvStore
    private lateinit var state: TvHomeState
    private lateinit var setup: TvSetup
    private lateinit var posters: TvPosters
    private lateinit var arts: TvArts
    private lateinit var shortcuts: TvShortcuts
    private val popup by lazy { TvNoticePopup(applicationContext) }
    private var focusBounds: android.graphics.Rect? = null
    private var loadJob: Job? = null
    private var channelsJob: Job? = null

    // The apps' rows change often (an app refreshing them every hour): read
    // again once they settle.
    private val channelsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = loadChannels(CHANNELS_SETTLE_MS)
    }

    private val askChannels = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        loadChannels()
    }

    // Android's own window for choosing the home, where the TV has one.
    private val askHome = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        setup.asked()
    }

    private lateinit var keys: TvKeys
    private lateinit var homeKey: TvHomeKey

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            store.forget(packageName)
            TvRecents.forget(this@TvActivity, packageName)
            reload()
        }
        override fun onPackageAdded(packageName: String, user: UserHandle) = reload()
        override fun onPackageChanged(packageName: String, user: UserHandle) = reload()
        override fun onPackagesAvailable(packages: Array<out String>, user: UserHandle, replacing: Boolean) =
            reload()
        override fun onShortcutsChanged(packageName: String, changed: List<ShortcutInfo>, user: UserHandle) =
            shortcuts.load()
        override fun onPackagesUnavailable(packages: Array<out String>, user: UserHandle, replacing: Boolean) =
            reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = TvStore.of(this)
        setup = TvSetup(this, store)
        state = TvHomeState(store, setup, host)
        keys = TvKeys(state, ::runSetup)
        homeKey = TvHomeKey(this) { over -> if (over) state.comeBack() else state.reset() }
        lifecycle.addObserver(homeKey)
        TvHomeService.home = homeKey
        // From Android 16 the Back key reaches the app only as a back gesture,
        // not as a key event: on a home, it steps back inside the home and
        // never leaves it.
        onBackPressedDispatcher.addCallback(this) { state.back() }
        posters = TvPosters(this, lifecycleScope) { store.webImages }
        arts = TvArts(lifecycleScope, posters)
        shortcuts = TvShortcuts(this, lifecycleScope) { state.menu.shortcuts = it }
        getSystemService(LauncherApps::class.java).registerCallback(packageCallback)
        state.channelsAvailable = TvChannels.available(this)
        state.assistantAvailable = hasAssistant()
        if (state.channelsAvailable) {
            runCatching { contentResolver.registerContentObserver(TvChannels.ROOT, true, channelsObserver) }
        }
        reload()
        lifecycleScope.launch { TvNotices.apps.collect { state.noticeApps.posting = it } }
        lifecycleScope.launch { TvNotices.list.collect(state.center::update) }
        lifecycleScope.launch {
            // While the panel is on screen, a popup would only repeat it.
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    snapshotFlow { state.screen == TvScreen.NOTICES }.collect { TvNotices.watched = it }
                } finally {
                    TvNotices.watched = false
                }
            }
        }
        lifecycle.addObserver(
            TvView(this, { store.saveMemory }, onLeft = {
                posters.trim()
                arts.clear()
            }) { Home() }
        )
    }

    @Composable
    private fun Home() {
        val branded = state.screen in BRANDED
        val art = arts.rememberArt(if (branded) TvArts.BRAND else arts.source(state))
        val plain = arts.rememberArt(TvArts.PLAIN)
        val backdrop = if (store.background == TvStore.Background.PLAIN && !branded) plain else art
        // Read as the halo is drawn, so the focus on another app redraws the
        // halo and nothing else.
        val glow = {
            if (store.halos) (arts[arts.source(state)] ?: art.value)?.light ?: TvTheme.accent else Color.Transparent
        }
        val onFocusBounds = { bounds: android.graphics.Rect -> focusBounds = bounds }
        LaunchedEffect(Unit) {
            // The rows change under the focus (an app opened, hidden,
            // installed): the focus stays with its app.
            snapshotFlow { state.rows }.collect { state.follow() }
        }
        TvComing(homeKey.takeIf { TvRecents.available() }) { coming ->
            TvStage(coming) {
                Box(Modifier.under(LocalTvCover.current)) {
                    TvBackdrop(backdrop.value?.backdrop, store.grain)
                    TvShownScreen(state, posters, glow, onFocusBounds) { TvPreview(state, arts, it) }
                }
                TvPanels(state, glow, onFocusBounds)
                TvMenu(state, posters)
                TvToastLine(state)
            }
        }
        LaunchedEffect(state.screen) {
            state.accessHelp.watch(this@TvActivity)
            if (state.screen == TvScreen.SETUP) {
                // The role can be given from a computer at any time.
                while (true) {
                    setup.refresh(state.setupPlace.method)
                    delay(SETUP_POLL_MS)
                }
            }
        }
    }

    private fun reload() {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            val apps = withContext(Dispatchers.Default) { TvApps.load(this@TvActivity) }
            arts.keepApps(apps.map { it.packageName }.toSet())
            TvStarters.fill(this@TvActivity, store, apps)
            if (!store.welcomeDone && state.channelsAvailable) state.samples = TvSamples.rows(this@TvActivity)
            state.apps = apps
            // Until now the home had no tile to show.
            reportFullyDrawn()
            state.clampFocus()
        }
        loadChannels()
    }

    private fun loadChannels(after: Long = 0) {
        state.channelsAllowed = TvChannels.allowed(this)
        if (!state.channelsAvailable) return
        channelsJob?.cancel()
        channelsJob = lifecycleScope.launch {
            delay(after)
            val listings = withContext(Dispatchers.IO) { TvChannels.load(this@TvActivity) }
            val uris = (listings.channels.flatMap { it.programs } + listings.watchNext).mapNotNull { it.poster }.toSet()
            posters.keep(uris)
            arts.keepPosters(uris)
            state.listings = listings
            state.clampFocus()
        }
    }

    override fun onResume() {
        super.onResume()
        state.assistantAvailable = hasAssistant()
        setup.refresh()
        state.center.refresh(this)
        state.recents.refresh(this)
        SupernovaNotificationListener.rebindIfDropped(applicationContext)
        // Back on the home (after a video, from the system's settings): read
        // the apps' rows again, as an app can have changed them while this
        // process was cached, when no change notice reaches it. The same goes
        // for their shortcuts, given only once this is the default home.
        loadChannels()
        shortcuts.load()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The Home key, from an app or from the home's own screens: back to
        // the start of the home, or on to the recent apps.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homeKey.pressed()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) posters.trim()
    }

    override fun onDestroy() {
        getSystemService(LauncherApps::class.java).unregisterCallback(packageCallback)
        contentResolver.unregisterContentObserver(channelsObserver)
        if (TvHomeService.home === homeKey) TvHomeService.home = null
        super.onDestroy()
    }

    // The remote's keys go to the home before any view. (Lint takes the
    // super call for one into androidx.core's restricted API.)
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        homeKey.handle(event) || keys.handle(event) || super.dispatchKeyEvent(event)

    private fun runSetup(method: TvSetup.Method) {
        if (!setup.held) setup.tried = method
        when {
            method == TvSetup.Method.SYSTEM -> setup.systemAsk()?.let(askHome::launch)
            method == TvSetup.Method.COMPUTER -> {
                TvCommand.copy(this, setup.takeOver())
                state.say(getString(R.string.copied_to_clipboard))
            }
            !setup.held && setup.begin() -> lifecycleScope.launch {
                try {
                    val steps = { step: Int -> setup.reached(method, step) }
                    val error = if (method == TvSetup.Method.ROOT) {
                        TvRoot.run(this@TvActivity, setup.takeOver(), steps)
                    } else {
                        TvShizuku.run(this@TvActivity, setup.takeOver(), steps)
                    }
                    error?.let { setup.fail(method, it) }
                } finally {
                    setup.end()
                }
            }
        }
    }

    // What the home asks of the activity: starting apps and system screens,
    // and the short messages.
    @Suppress("TooManyFunctions")
    private val host = object : TvHost {
        // Wakes the system home paused for us, with Shizuku; without it, says
        // what to type on a computer.
        override fun restoreHome() {
            val commands = setup.giveBack()
            if (commands.isEmpty() || !setup.begin()) return
            lifecycleScope.launch {
                try {
                    // Shizuku, then root; with neither, the commands for a computer.
                    val failed = TvShizuku.run(this@TvActivity, commands) {} != null &&
                        TvRoot.run(this@TvActivity, commands) {} != null
                    if (failed) {
                        TvCommand.copy(this@TvActivity, commands)
                        state.say(getString(R.string.tv_toast_restore_with_computer, TvCommand.typed(commands)))
                    }
                } finally {
                    setup.end()
                }
            }
        }

        override fun launch(app: TvApp) {
            if (start(app.launchIntent, app.label, growFromFocus)) {
                store.markOpened(app.packageName, System.currentTimeMillis())
            }
        }

        // A program opens in its app; one with no intent of its own opens
        // the app.
        override fun play(program: TvProgram) {
            val intent = program.intent() ?: return openApp(program.packageName, null)
            if (start(intent, program.title, growFromFocus)) {
                store.markOpened(program.packageName, System.currentTimeMillis())
            }
        }

        override fun openShortcut(shortcut: TvShortcut, app: TvApp) {
            if (shortcuts.start(shortcut, focusBounds, growFromFocus)) {
                store.markOpened(app.packageName, System.currentTimeMillis())
            } else {
                state.say(getString(R.string.tv_toast_cant_open, shortcut.label))
            }
        }

        override fun openApp(packageName: String, link: Intent?) {
            val app = state.appOf(packageName) ?: return
            if (link == null) return launch(app)
            if (start(link, app.label, growFromFocus)) store.markOpened(packageName, System.currentTimeMillis())
        }

        override fun allowChannels() = askChannels.launch(TvChannels.PERMISSION)

        // The app's window grows from the focused card.
        private val growFromFocus: Bundle?
            get() = focusBounds?.let {
                ActivityOptions.makeScaleUpAnimation(window.decorView, it.left, it.top, it.width(), it.height())
                    .toBundle()
            }

        // Android's own settings, not the home's.
        override fun requestHome() = runSetup(TvSetup.Method.SYSTEM)

        override fun openAssistant() {
            start(assistIntent(), getString(R.string.tv_assistant_title))
        }

        override fun openAndroidSettings() = openSettings(Intent(Settings.ACTION_SETTINGS))

        private fun openSettings(intent: Intent) {
            start(intent, getString(R.string.tv_action_android_settings))
        }

        // Shizuku where it runs, as it needs nothing more from the user, then
        // Android's page for it, then root; with none of them, the command
        // for a computer. Given already, its page, to take it back.
        override fun ask(access: List<TvAccess>) {
            val missing = { access.filterNot { it.given(this@TvActivity) } }
            if (missing().isEmpty()) opensPage(access.first())
            if (missing().isEmpty() || !setup.begin()) return
            lifecycleScope.launch {
                try {
                    val commands = missing().flatMap { it.commands(this@TvActivity) }
                    val error = TvShizuku.run(this@TvActivity, commands) {}
                    val next = missing().firstOrNull() ?: return@launch
                    if (opensPage(next)) return@launch
                    TvRoot.run(this@TvActivity, commands) {}
                    missing().firstOrNull()?.let { state.accessHelp.show(it, error.orEmpty()) }
                } finally {
                    state.center.refresh(this@TvActivity)
                    state.recents.refresh(this@TvActivity)
                    setup.end()
                }
            }
        }

        // Some TVs answer for a page they don't have with a stand-in, that
        // only says so.
        private fun opensPage(access: TvAccess): Boolean {
            val page = access.page(this@TvActivity)
            val standIn = page.resolveActivity(packageManager)?.packageName?.endsWith(STAND_IN) == true
            return !standIn && opens(page)
        }

        override fun allowShizuku() {
            lifecycleScope.launch {
                TvShizuku.allow(this@TvActivity)?.let(state::say)
                state.recents.refresh(this@TvActivity)
            }
        }

        override fun forgetShots() {
            lifecycleScope.launch(Dispatchers.IO) { TvShots.keep(applicationContext, emptySet()) }
        }

        override fun copyCommand(access: TvAccess) {
            TvCommand.copy(this@TvActivity, access.commands(this@TvActivity))
            state.say(getString(R.string.copied_to_clipboard))
        }

        override fun send(intent: PendingIntent, from: String): Boolean = try {
            PendingStarts.send(intent)
            true
        } catch (ignored: PendingIntent.CanceledException) {
            state.say(getString(R.string.tv_toast_cant_open, from))
            false
        }

        override fun showSamplePopup() = popup.show(
            TvNotice(
                key = packageName,
                groupKey = packageName,
                app = TvNoticeApp(
                    packageName, getString(R.string.app_label),
                    TvApps.square(applicationInfo.loadIcon(packageManager), SAMPLE_ICON_PX).asImageBitmap(), true
                ),
                title = getString(R.string.tv_popup_sample_title),
                text = getString(R.string.tv_popup_sample_text),
                body = "", time = System.currentTimeMillis(), lasting = false
            )
        )

        override fun showInfo(app: TvApp) {
            start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(app)), app.label)
        }

        override fun uninstall(app: TvApp) {
            start(Intent(Intent.ACTION_DELETE, packageUri(app)), app.label)
        }

        private fun packageUri(app: TvApp) = Uri.fromParts("package", app.packageName, null)

        // False, and a line saying so, when the app or screen can't open.
        private fun start(intent: Intent, label: String, options: Bundle? = null): Boolean {
            val opened = opens(intent, options)
            if (!opened) state.say(getString(R.string.tv_toast_cant_open, label))
            return opened
        }

        private fun opens(intent: Intent, options: Bundle? = null): Boolean = try {
            store.away = null
            // Left with Back, an app gives way to the home: the recent apps
            // can have put another one right behind it.
            val behind = if (TvRecents.on(this@TvActivity)) Intent.FLAG_ACTIVITY_TASK_ON_HOME else 0
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or behind), options)
            true
        } catch (ignored: ActivityNotFoundException) {
            false
        } catch (ignored: SecurityException) {
            false
        }

        override fun message(kind: TvMessage, app: TvApp?) {
            val label = app?.label.orEmpty()
            state.say(
                when (kind) {
                    TvMessage.HIDDEN -> getString(R.string.tv_toast_hidden, label)
                    TvMessage.FAVOURITE_ADDED -> getString(R.string.tv_toast_favourite_added)
                    TvMessage.FAVOURITE_REMOVED -> getString(R.string.tv_toast_favourite_removed)
                    TvMessage.ONE_SECTION -> getString(R.string.tv_toast_one_section)
                    TvMessage.ALL_SHOWN -> getString(R.string.tv_toast_all_shown)
                    TvMessage.MOVE_HINT -> getString(R.string.tv_toast_move)
                    TvMessage.ROW_HIDDEN -> getString(R.string.tv_toast_row_hidden)
                }
            )
        }
    }

    private companion object {
        // The screens drawn in the logo's colours rather than an app's.
        val BRANDED = setOf(TvScreen.SETTINGS, TvScreen.SETUP, TvScreen.WELCOME)
        const val SAMPLE_ICON_PX = 192
        const val SETUP_POLL_MS = 2000L
        const val STAND_IN = "frameworkpackagestubs"
        const val CHANNELS_SETTLE_MS = 600L
    }
}
