package com.supernova.launcher.tv

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.R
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
    private val arts = mutableStateMapOf<String, TvArt>()
    private var focusBounds: android.graphics.Rect? = null
    private var loadJob: Job? = null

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
        store = TvStore(this)
        setup = TvSetup(this)
        state = TvHomeState(store, setup, host)
        keys = TvKeys(state, ::runSetup)
        getSystemService(LauncherApps::class.java).registerCallback(packageCallback)
        reload()
        setContent { Home() }
    }

    @Composable
    private fun Home() {
        val focused = state.focusedApp
        val branded = state.screen == TvScreen.SETTINGS || state.screen == TvScreen.SETUP
        val art = rememberArt(focused, branded)
        val glow = (focused?.let { arts[it.packageName] } ?: art)?.light ?: TvTheme.accent
        LaunchedEffect(Unit) {
            // The rows change under the focus (an app opened, hidden,
            // installed): the focus stays with its app.
            snapshotFlow { state.rows }.collect { state.follow() }
        }
        TvStage {
            TvBackdrop(art, store.background == TvStore.Background.PLAIN && !branded)
            Crossfade(state.screen, animationSpec = tween(SCREEN_FADE_MS), label = "screen") { screen ->
                when (screen) {
                    TvScreen.HOME -> TvHomeScreen(state, glow) { focusBounds = it }
                    TvScreen.APPS -> TvAppsScreen(state, glow) { focusBounds = it }
                    TvScreen.SETTINGS -> TvSettingsScreen(state)
                    TvScreen.SETUP -> TvSetupScreen(state, setup)
                }
            }
            TvMenu(state)
            TvToastLine(state)
        }
        LaunchedEffect(state.screen) {
            if (state.screen == TvScreen.SETUP) {
                // The role can be given from a computer at any time.
                while (true) {
                    setup.refresh()
                    delay(SETUP_POLL_MS)
                }
            }
        }
    }

    // The background keeps the last app's art while the next one is made,
    // or while the focus is on something else than an app.
    @Composable
    private fun rememberArt(focused: TvApp?, branded: Boolean): TvArt? {
        LaunchedEffect(focused) { focused?.let(::prepareArt) }
        val wanted = if (branded) TvArtMaker.brand else focused?.let { arts[it.packageName] }
        var art by remember { mutableStateOf<TvArt?>(null) }
        LaunchedEffect(wanted) { if (wanted != null) art = wanted }
        return art
    }

    private fun prepareArt(app: TvApp) {
        if (app.packageName in arts) return
        lifecycleScope.launch {
            val art = withContext(Dispatchers.Default) { TvArtMaker.of(app) }
            arts[app.packageName] = art
        }
    }

    private fun reload() {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) { TvApps.load(this@TvActivity) }
            arts.keys.retainAll(apps.map { it.packageName }.toSet())
            state.apps = apps
            state.clampFocus()
        }
    }

    override fun onResume() {
        super.onResume()
        setup.refresh()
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
        super.onDestroy()
    }

    // The remote's keys go to the home before any view. (Lint takes the
    // super call for one into androidx.core's restricted API.)
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = keys.handle(event) || super.dispatchKeyEvent(event)

    private fun runSetup(method: TvSetup.Method) {
        if (method == TvSetup.Method.COMPUTER || setup.held || !setup.begin()) return
        lifecycleScope.launch {
            try {
                TvShizuku.run(this@TvActivity, setup.takeOver()) { setup.reached(method, it) }
                    ?.let { setup.fail(method, it) }
            } finally {
                setup.end()
            }
        }
    }

    // What the home asks of the activity: starting apps and system screens,
    // and the short messages.
    private val host = object : TvHost {
        // Wakes the system home paused for us, with Shizuku; without it, says
        // what to type on a computer.
        override fun restoreHome() {
            val commands = setup.giveBack()
            if (commands.isEmpty() || !setup.begin()) return
            lifecycleScope.launch {
                try {
                    if (TvShizuku.run(this@TvActivity, commands) {} != null) {
                        state.say(getString(R.string.tv_toast_restore_with_computer, setup.typed(commands)))
                    }
                } finally {
                    setup.end()
                }
            }
        }

        override fun launch(app: TvApp) {
            val bounds = focusBounds
            val options = bounds?.let {
                ActivityOptions.makeScaleUpAnimation(window.decorView, it.left, it.top, it.width(), it.height())
            }
            if (start(app.launchIntent, app, options?.toBundle())) {
                store.markOpened(app.packageName, System.currentTimeMillis())
            }
        }

        override fun showInfo(app: TvApp) {
            start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(app)), app)
        }

        override fun uninstall(app: TvApp) {
            start(Intent(Intent.ACTION_DELETE, packageUri(app)), app)
        }

        private fun packageUri(app: TvApp) = Uri.fromParts("package", app.packageName, null)

        // False, and a line saying so, when the app or screen can't open.
        private fun start(intent: Intent, app: TvApp, options: Bundle? = null): Boolean {
            val opened = try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options)
                true
            } catch (ignored: ActivityNotFoundException) {
                false
            } catch (ignored: SecurityException) {
                false
            }
            if (!opened) state.say(getString(R.string.tv_toast_cant_open, app.label))
            return opened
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
                }
            )
        }
    }

    private companion object {
        const val SCREEN_FADE_MS = 300
        const val SETUP_POLL_MS = 2000L
    }
}
