package com.supernova.launcher.tv

import android.accessibilityservice.AccessibilityService
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.window.OnBackInvokedDispatcher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.supernova.launcher.runLogged
import com.supernova.launcher.ui.PendingStarts
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The notifications panel over whatever is on screen, which goes on playing
// under it. The panel has the remote until it closes.
internal class TvNoticeOverlay(private val service: AccessibilityService) {

    private var window: Window? = null

    val open get() = window?.shown == true

    fun show() {
        if (open) return
        remove()
        val window = Window()
        if (runLogged("show notifications panel") { window.add() }.isFailure) return
        this.window = window
        TvNotices.watched = true
    }

    // The app has the keys back at once, while the panel slides out.
    fun close() {
        val closing = window?.takeIf { it.shown } ?: return
        TvNotices.watched = false
        closing.leave { if (window === closing) remove() }
    }

    fun remove() {
        val gone = window ?: return
        window = null
        if (gone.shown) TvNotices.watched = false
        runLogged("remove notifications panel") { gone.remove() }
    }

    private inner class Window : LifecycleOwner, SavedStateRegistryOwner {

        private val windows = service.getSystemService(WindowManager::class.java)
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry get() = saved.savedStateRegistry

        // The panel slides in once its window has drawn a first time.
        var shown by mutableStateOf(true)
            private set
        private var ready by mutableStateOf(false)
        private val center = TvNoticeCenter(TvStore.of(service), Actions(service), ::close)
        private val root = Root(service, ::key)
        private val place = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply { title = "TvNoticeOverlay" }

        fun add() {
            saved.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
            center.refresh(service)
            lifecycleScope.launch { TvNotices.list.collect(center::update) }
            root.setViewTreeLifecycleOwner(this)
            root.setViewTreeSavedStateRegistryOwner(this)
            root.addView(ComposeView(service).apply { setContent { Panel() } })
            windows.addView(root, place)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // From Android 16 the Back key comes this way only.
                root.findOnBackInvokedDispatcher()
                    ?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, ::close)
            }
        }

        @Composable
        private fun Panel() {
            LaunchedEffect(Unit) { ready = true }
            CompositionLocalProvider(LocalTvCover provides remember { TvCover() }) {
                TvStage(Color.Transparent) {
                    TvNoticePanel(center, ready && shown, TvStore.of(service).grain)
                }
            }
        }

        private fun key(event: KeyEvent): Boolean {
            val down = event.action == KeyEvent.ACTION_DOWN
            val step = TvRemote.ARROWS[event.keyCode]
            when {
                step != null -> if (down) center.move(step.first, step.second)
                event.keyCode in TvRemote.OK_KEYS -> if (!down) center.activate()
                event.keyCode in TvRemote.BACK_KEYS -> if (!down) close()
                else -> return false
            }
            return true
        }

        fun leave(gone: () -> Unit) {
            shown = false
            place.flags = place.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            runLogged("release the remote") { windows.updateViewLayout(root, place) }
            lifecycleScope.launch {
                delay(PANEL_SLIDE_MS.toLong())
                gone()
            }
        }

        fun remove() {
            registry.currentState = Lifecycle.State.DESTROYED
            windows.removeViewImmediate(root)
        }
    }

    // Gets the keys of its window before any view.
    private class Root(context: Context, private val onKey: (KeyEvent) -> Boolean) : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean = onKey(event) || super.dispatchKeyEvent(event)
    }

    private inner class Actions(private val context: Context) : TvNoticeHost {

        override fun send(intent: PendingIntent, from: String): Boolean =
            runLogged("open a notification") { PendingStarts.send(intent) }.isSuccess

        // Left to the home, which has every way to ask for it.
        override fun ask(access: TvAccess) {
            close()
            runLogged("open the home") {
                context.startActivity(
                    Intent(context, TvActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}
