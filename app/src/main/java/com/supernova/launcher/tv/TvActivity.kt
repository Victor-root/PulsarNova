package com.supernova.launcher.tv

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.LauncherApps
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
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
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
        setup.refresh()
    }

    private lateinit var keys: TvKeys

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            store.forget(packageName)
            reload()
        }
        override fun onPackageAdded(packageName: String, user: UserHandle) = reload()
        override fun onPackageChanged(packageName: String, user: UserHandle) = reload()
        override fun onPackagesAvailable(packages: Array<out String>, user: UserHandle, replacing: Boolean) =
            reload()
        override fun onPackagesUnavailable(packages: Array<out String>, user: UserHandle, replacing: Boolean) =
            reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = TvStore.of(this)
        setup = TvSetup(this)
        state = TvHomeState(store, setup, host)
        keys = TvKeys(state, ::runSetup)
        // From Android 16 the Back key reaches the app only as a back gesture,
        // not as a key event: on a home, it steps back inside the home and
        // never leaves it.
        onBackPressedDispatcher.addCallback(this) { state.back() }
        posters = TvPosters(this, lifecycleScope) { store.webImages }
        arts = TvArts(lifecycleScope, posters)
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
        setContent { Home() }
    }

    @Composable
    private fun Home() {
        val branded = state.screen in BRANDED
        val source = arts.source(state)
        val art = arts.rememberArt(source)
        val backdrop = arts.rememberArt(
            when {
                branded -> TvArts.BRAND
                store.background == TvStore.Background.PLAIN -> TvArts.PLAIN
                else -> source
            }
        )
        val glow = if (store.halos) (arts[source] ?: art)?.light ?: TvTheme.accent else Color.Transparent
        LaunchedEffect(Unit) {
            // The rows change under the focus (an app opened, hidden,
            // installed): the focus stays with its app.
            snapshotFlow { state.rows }.collect { state.follow() }
        }
        TvStage {
            TvBackdrop(backdrop?.backdrop, store.grain)
            Screens(glow)
            TvMenu(state, posters)
            TvToastLine(state)
        }
        LaunchedEffect(state.screen) {
            state.accessHelp.watch(this@TvActivity)
            if (state.screen == TvScreen.SETUP) {
                // The role can be given from a computer at any time.
                while (true) {
                    setup.refresh()
                    delay(SETUP_POLL_MS)
                }
            }
        }
    }

    // The screen shown. The rail style keeps its home under the apps list,
    // which slides over it.
    @Composable
    private fun Screens(glow: Color) {
        Crossfade(screenUnder(state, state.screen), animationSpec = tween(SCREEN_FADE_MS), label = "screen") { screen ->
            when (screen) {
                TvScreen.HOME ->
                    if (state.rail) TvRailHome(state, posters, glow) { focusBounds = it }
                    else TvHomeScreen(state, posters, glow) { focusBounds = it }
                TvScreen.APPS -> TvAppsScreen(state, glow) { focusBounds = it }
                TvScreen.SETTINGS -> TvSettingsScreen(state)
                TvScreen.SETUP -> TvSetupScreen(state, setup)
                TvScreen.WELCOME -> TvWelcomeScreen(state)
                TvScreen.CUSTOM, TvScreen.NOTICES, TvScreen.NOTICE_APPS, TvScreen.ACCESS -> Unit
            }
        }
        if (state.rail) TvAppsPanel(state, glow) { focusBounds = it }
        TvCustomPanel(state)
        TvNoticePanel(state)
        TvNoticeAppsPanel(state)
        TvAccessPanel(state)
    }

    private fun reload() {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) { TvApps.load(this@TvActivity) }
            arts.keepApps(apps.map { it.packageName }.toSet())
            state.apps = apps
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
        SupernovaNotificationListener.rebindIfDropped(applicationContext)
        // Back on the home (after a video, from the system's settings): read
        // the apps' rows again, as an app can have changed them while this
        // process was cached, when no change notice reaches it.
        loadChannels()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The Home key, from an app or from the home's own screens: back to
        // the start of the home. (Android pauses the activity before handing
        // it the intent, so it can't tell the two apart anyway.)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) state.reset()
    }

    override fun onDestroy() {
        getSystemService(LauncherApps::class.java).unregisterCallback(packageCallback)
        contentResolver.unregisterContentObserver(channelsObserver)
        super.onDestroy()
    }

    // The remote's keys go to the home before any view. (Lint takes the
    // super call for one into androidx.core's restricted API.)
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = keys.handle(event) || super.dispatchKeyEvent(event)

    private fun runSetup(method: TvSetup.Method) {
        if (method == TvSetup.Method.SYSTEM) {
            setup.systemAsk()?.let(askHome::launch)
            return
        }
        if (method == TvSetup.Method.COMPUTER || setup.held || !setup.begin()) return
        lifecycleScope.launch {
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
                        state.say(getString(R.string.tv_toast_restore_with_computer, setup.typed(commands)))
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

        // Android's page for it, then Shizuku, then root; with none of them,
        // the command for a computer.
        override fun ask(access: TvAccess) {
            if (opens(access.page(this@TvActivity)) || access.given(this@TvActivity) || !setup.begin()) return
            lifecycleScope.launch {
                try {
                    val commands = listOf(access.command(this@TvActivity))
                    val error = TvShizuku.run(this@TvActivity, commands) {}
                    if (error != null) TvRoot.run(this@TvActivity, commands) {}
                    state.center.refresh(this@TvActivity)
                    if (!access.given(this@TvActivity)) state.accessHelp.show(access, error.orEmpty())
                } finally {
                    setup.end()
                }
            }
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
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options)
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
        const val SCREEN_FADE_MS = 300
        // The screens drawn in the logo's colours rather than an app's.
        val BRANDED = setOf(TvScreen.SETTINGS, TvScreen.SETUP, TvScreen.WELCOME)
        const val SAMPLE_ICON_PX = 192
        const val SETUP_POLL_MS = 2000L
        const val CHANNELS_SETTLE_MS = 600L
    }
}
