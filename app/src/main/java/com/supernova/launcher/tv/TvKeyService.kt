package com.supernova.launcher.tv

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent

// Opens the notifications over any app with the key the user chose. Android
// hands every key of the remote to such a service alone; the others go on
// their way at once, and nothing is kept of them. On TVs only (TvMode).
class TvKeyService : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    private val overlay by lazy { TvNoticeOverlay(this) }
    // The key whose press is ours: its release must not reach the app alone.
    private var taken = KeyEvent.KEYCODE_UNKNOWN

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        overlay.remove()
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val picking = picker
        if (picking != null) return TvRemote.free(event.keyCode) && picking(event.keyCode, down)
        if (event.keyCode == KeyEvent.KEYCODE_HOME && down) overlay.close()
        val store = TvStore.of(this)
        return if (store.noticesAnywhere && event.keyCode == store.noticeKey) {
            if (down) pressed(event, store.noticeKeyHold) else released(event)
        } else {
            false
        }
    }

    // Held: the app gets the start of the press, as a short one is its own,
    // and Android cancels it there once the panel takes the keys.
    private fun pressed(event: KeyEvent, hold: Boolean): Boolean {
        val shown = overlay.open
        when {
            event.repeatCount > 0 -> Unit
            shown -> overlay.close()
            // The home already shows them.
            TvNotices.watched -> Unit
            hold -> main.postDelayed(overlay::show, ViewConfiguration.getLongPressTimeout().toLong())
            else -> overlay.show()
        }
        if (event.repeatCount == 0 && (shown || overlay.open)) taken = event.keyCode
        return taken == event.keyCode
    }

    private fun released(event: KeyEvent): Boolean {
        main.removeCallbacksAndMessages(null)
        val ours = taken == event.keyCode
        taken = KeyEvent.KEYCODE_UNKNOWN
        return ours
    }

    companion object {
        // Set while the user picks the key: given each one, pressed or let go.
        internal var picker: ((keyCode: Int, down: Boolean) -> Boolean)? = null

        // The services turned on in Android's settings.
        private fun enabled(context: Context): List<String> =
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                .orEmpty().split(':').filter { it.isNotEmpty() }

        private fun own(context: Context) = ComponentName(context, TvKeyService::class.java)

        fun isEnabled(context: Context): Boolean =
            enabled(context).any { ComponentName.unflattenFromString(it) == own(context) }

        // Turns it on without turning the others off.
        fun turnOn(context: Context): List<List<String>> = listOf(
            listOf(
                "settings", "put", "secure", Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                (enabled(context) + own(context).flattenToString()).distinct().joinToString(":")
            ),
            listOf("settings", "put", "secure", Settings.Secure.ACCESSIBILITY_ENABLED, "1")
        )
    }
}
