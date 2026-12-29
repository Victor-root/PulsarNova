package com.supernova.launcher.tv

import android.view.KeyEvent

// What the keys of a remote stand for.
internal object TvRemote {

    val ARROWS = mapOf(
        KeyEvent.KEYCODE_DPAD_LEFT to (-1 to 0),
        KeyEvent.KEYCODE_DPAD_RIGHT to (1 to 0),
        KeyEvent.KEYCODE_DPAD_UP to (0 to -1),
        KeyEvent.KEYCODE_DPAD_DOWN to (0 to 1)
    )
    val OK_KEYS = setOf(
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A
    )
    val BACK_KEYS = setOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_B)

    // The keys every app needs. One Android has no name for can't be told
    // from the others.
    private val KEPT = ARROWS.keys + OK_KEYS + BACK_KEYS + setOf(
        KeyEvent.KEYCODE_UNKNOWN, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
        KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_SLEEP, KeyEvent.KEYCODE_WAKEUP
    )

    // Whether a key can be given to the notifications.
    fun free(keyCode: Int) = keyCode !in KEPT
}
