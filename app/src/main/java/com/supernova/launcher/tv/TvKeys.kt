package com.supernova.launcher.tv

import android.os.SystemClock
import android.view.KeyEvent
import android.view.ViewConfiguration

// The remote's keys, turned into moves of the TV home. OK acts when let go,
// unless it was held long enough for its hold action (timed here: keys
// injected by adb or scrcpy carry no usable down time).
internal class TvKeys(private val state: TvHomeState, private val runSetup: (TvSetup.Method) -> Unit) {

    private var okDown = false
    private var okHeld = false
    private var okSince = 0L

    // True when the key was the home's; false leaves it to the window (the
    // search field while typing, volume keys).
    fun handle(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        return when {
            // Something else took the keys during the press.
            event.isCanceled -> {
                okDown = false
                true
            }
            state.typing -> typing(event, down)
            state.screen == TvScreen.KEY && event.keyCode !in TvRemote.BACK_KEYS ->
                state.noticeKey.pressed(event.keyCode, down)
            else -> remote(event, down)
        }
    }

    private fun remote(event: KeyEvent, down: Boolean): Boolean {
        val step = TvRemote.ARROWS[event.keyCode]
        when {
            step != null -> if (down) arrow(step.first, step.second)
            event.keyCode in TvRemote.OK_KEYS -> ok(event)
            event.keyCode in TvRemote.BACK_KEYS -> if (!down) state.back()
            event.keyCode == KeyEvent.KEYCODE_MENU -> if (!down) state.optionsKey()
            else -> return false
        }
        return true
    }

    // Down or Back leave the search field; the rest is the field's.
    private fun typing(event: KeyEvent, down: Boolean): Boolean = when (event.keyCode) {
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_DOWN -> {
            if (!down) state.stopTyping(toGrid = event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN)
            true
        }
        KeyEvent.KEYCODE_DPAD_UP -> true
        else -> false
    }

    private fun arrow(dx: Int, dy: Int) {
        when {
            state.menuOpen -> state.move(dx, dy)
            state.screen == TvScreen.SETTINGS -> TvSettings.move(state, dx, dy)
            state.screen == TvScreen.SETUP -> if (dy != 0) {
                state.setupIndex = (state.setupIndex + dy).coerceIn(0, state.setup.methods.lastIndex)
            }
            else -> state.move(dx, dy)
        }
    }

    private fun ok(event: KeyEvent) {
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) {
                okDown = true
                okHeld = false
                okSince = SystemClock.uptimeMillis()
            } else if (okDown && !okHeld && heldLongEnough(event)) {
                okHeld = true
                state.hold()
            }
            return
        }
        if (okDown && !okHeld) activate()
        okDown = false
    }

    private fun heldLongEnough(event: KeyEvent) =
        event.isLongPress || SystemClock.uptimeMillis() - okSince >= HOLD_MS

    private fun activate() {
        when {
            state.menuOpen -> state.activate()
            state.screen == TvScreen.SETTINGS -> TvSettings.activate(state)
            state.screen == TvScreen.SETUP -> runSetup(state.setup.methods[state.setupIndex])
            else -> state.activate()
        }
    }

    private companion object {
        val HOLD_MS = ViewConfiguration.getLongPressTimeout()
    }
}
