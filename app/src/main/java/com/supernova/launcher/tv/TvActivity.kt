package com.supernova.launcher.tv

import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import android.view.KeyEvent
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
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

    // OK: pressed, and whether holding it already did its action.
    private var okDown = false
    private var okHeld = false

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            store.forget(packageName)
            reload()
        }
        override fun onPackageAdded(packageName: String, user: UserHandle) = reload()
        override fun onPackageChanged(packageName: String, user: UserHandle) = reload()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = TvStore(this)
        state = TvHomeState(store, host)
        setup = TvSetup(this)
        getSystemService(LauncherApps::class.java).registerCallback(packageCallback)
        reload()
        setContent {
            val focused = state.focusedApp
            LaunchedEffect(focused) { focused?.let(::prepareArt) }
            val branded = state.screen == TvScreen.SETTINGS || state.screen == TvScreen.SETUP
            val wanted = if (branded) TvArtMaker.brand else focused?.let { arts[it.packageName] }
            // The background keeps the last app's art while the next one is
            // made, or while the focus is on something else than an app.
            var art by remember { mutableStateOf<TvArt?>(null) }
            LaunchedEffect(wanted) { if (wanted != null) art = wanted }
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
        // Home pressed while the home is already in front: back to its start.
        if (intent.hasCategory(Intent.CATEGORY_HOME) && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            state.reset()
        }
    }

    override fun onDestroy() {
        getSystemService(LauncherApps::class.java).unregisterCallback(packageCallback)
        super.onDestroy()
    }

    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        if (state.typing) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (!down) state.stopTyping(toGrid = event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP -> return true
            }
            return super.dispatchKeyEvent(event)
        }
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) arrow(-1, 0)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) arrow(1, 0)
            KeyEvent.KEYCODE_DPAD_UP -> if (down) arrow(0, -1)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) arrow(0, 1)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A -> ok(event)
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_B -> if (!down) back()
            KeyEvent.KEYCODE_MENU -> if (!down) state.optionsKey()
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    private fun arrow(dx: Int, dy: Int) {
        when (state.screen) {
            TvScreen.SETTINGS -> if (state.menuApp == null) TvSettings.move(state, dx, dy) else state.move(dx, dy)
            TvScreen.SETUP -> if (dy != 0) {
                state.setupIndex = (state.setupIndex + dy).coerceIn(0, TvSetup.Method.entries.lastIndex)
            }
            else -> state.move(dx, dy)
        }
    }

    private fun ok(event: KeyEvent) {
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) {
                okDown = true
                okHeld = false
            } else if (okDown && !okHeld && event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()) {
                okHeld = true
                state.hold()
            }
            return
        }
        if (okDown && !okHeld) activate()
        okDown = false
    }

    private fun activate() {
        when {
            state.menuApp != null -> state.activate()
            state.screen == TvScreen.SETTINGS -> TvSettings.activate(state)
            state.screen == TvScreen.SETUP -> runSetup(TvSetup.Method.entries[state.setupIndex])
            else -> state.activate()
        }
    }

    private fun back() {
        state.back()
    }

    private fun runSetup(method: TvSetup.Method) {
        if (method == TvSetup.Method.COMPUTER || setup.held || !setup.begin()) return
        lifecycleScope.launch {
            try {
                TvShizuku.run(this@TvActivity, setup)
            } finally {
                setup.end()
            }
        }
    }

    // What the home asks of the activity: starting apps and system screens,
    // and the short messages.
    private val host = object : TvHost {
        override fun launch(app: TvApp) {
            val bounds = focusBounds
            val options = bounds?.let {
                ActivityOptions.makeScaleUpAnimation(window.decorView, it.left, it.top, it.width(), it.height())
            }
            try {
                startActivity(app.launchIntent, options?.toBundle())
                store.markOpened(app.packageName, System.currentTimeMillis())
            } catch (e: ActivityNotFoundException) {
                state.say(getString(R.string.tv_toast_cant_open, app.label))
            } catch (e: SecurityException) {
                state.say(getString(R.string.tv_toast_cant_open, app.label))
            }
        }

        override fun showInfo(app: TvApp) {
            start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)), app)
        }

        override fun uninstall(app: TvApp) {
            start(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null)), app)
        }

        private fun start(intent: Intent, app: TvApp) {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                state.say(getString(R.string.tv_toast_cant_open, app.label))
            }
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
