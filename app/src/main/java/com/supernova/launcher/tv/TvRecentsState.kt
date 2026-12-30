package com.supernova.launcher.tv

import android.view.KeyEvent
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap

// One app of the list. [current]: it was on screen as the list was called.
@Immutable
internal data class TvRecent(val app: TvApp, val time: Long, val current: Boolean) {
    val key get() = app.packageName
}

// What the list asks of its activity.
internal interface TvRecentsHost {
    fun start(app: TvApp)
    fun backToApp()
    fun close(recent: TvRecent)
    fun leave()
}

// The recent apps: what is listed, where the focus is, and how the list comes
// and goes.
internal class TvRecentsState(private val host: TvRecentsHost) {

    enum class Phase { LOADING, SHOWN, LEAVING }

    var phase by mutableStateOf(Phase.LOADING)
        private set
    var items by mutableStateOf<List<TvRecent>>(emptyList())
        private set
    var index by mutableIntStateOf(0)
        private set
    // The focus: on the button that closes the app, or on its picture.
    var onClose by mutableStateOf(false)
        private set
    // The app on its way out of the list.
    var closing by mutableStateOf<String?>(null)
        private set
    // The app whose picture fills the screen at the start and at the end.
    var full by mutableStateOf<String?>(null)
        private set
    val shots = mutableStateMapOf<String, ImageBitmap>()
    val focused: TvRecent? get() = items.getOrNull(index)

    private val current get() = items.firstOrNull { it.current }
    private var then: () -> Unit = {}
    private var okDown = false

    fun show(list: List<TvRecent>) {
        items = list
        full = current?.key?.takeIf { it in shots }
        phase = Phase.SHOWN
    }

    fun handle(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val step = TvKeys.ARROWS[event.keyCode]
        when {
            step != null -> if (down) move(step.first, step.second)
            event.keyCode in TvKeys.OK_KEYS -> ok(event, down)
            event.keyCode in TvKeys.BACK_KEYS -> if (!down) back()
            else -> return false
        }
        return true
    }

    private fun ok(event: KeyEvent, down: Boolean) {
        if (down && event.repeatCount == 0) okDown = true
        if (!down && okDown) {
            okDown = false
            if (onClose) close() else open()
        }
    }

    private fun move(dx: Int, dy: Int) {
        if (phase != Phase.SHOWN || items.isEmpty()) return
        if (dy != 0) onClose = dy > 0 else index = (index + dx).coerceIn(0, items.lastIndex)
    }

    private fun open() {
        val chosen = focused ?: return
        when {
            chosen.current -> back()
            chosen.key in shots -> leave(chosen.key) { host.start(chosen.app) }
            // Nothing to grow: the app comes over the list.
            phase == Phase.SHOWN -> host.start(chosen.app)
        }
    }

    // To the app the list was called from, or to the home.
    fun back() {
        val under = current
        if (under != null) leave(under.key.takeIf { it in shots }, host::backToApp) else leave(null, host::leave)
    }

    private fun leave(growing: String?, next: () -> Unit) {
        if (phase == Phase.LEAVING) return
        full = growing
        then = next
        phase = Phase.LEAVING
    }

    // The list is off the screen.
    fun left() = then()

    private fun close() {
        if (phase == Phase.SHOWN && closing == null) closing = focused?.key
    }

    // Its card is gone; the focus stays on the button, for the next one.
    fun closed(key: String) {
        val gone = items.firstOrNull { it.key == key }
        closing = null
        if (gone == null) return
        items = items - gone
        shots -= key
        if (full == key) full = null
        index = index.coerceIn(0, items.lastIndex.coerceAtLeast(0))
        host.close(gone)
        if (items.isEmpty()) leave(null, host::leave)
    }
}
