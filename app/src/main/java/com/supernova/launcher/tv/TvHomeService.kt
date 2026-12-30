package com.supernova.launcher.tv

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import com.supernova.launcher.HomeRole
import com.supernova.launcher.SupernovaAccessibilityService

// The Home key on a TV whose system has recent apps of its own: Android opens
// them on the second press, so that press is taken here, ahead of it. The
// first one goes on its way, a long one being Android's own, and the home it
// brings opens the list (TvHomeKey). Android passes every key through such a
// service: the others go on at once, and nothing is kept of them.
class TvHomeService : AccessibilityService() {

    // A first press, that Android has yet to answer: the app it was pressed
    // in, and whether a second one followed.
    internal class Heard(val app: TvLeftApp?) {
        var twice = false
    }

    // The end of the first press, that Android then waits on for a while.
    private var releasedAt = 0L
    // Any other press in that time, whose release must not reach Android alone.
    private var taken = false

    // On while nothing uses it, it would only cost the other apps: Compose
    // ones do more work as soon as any accessibility service is on.
    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = this
        if (!TvStore.of(this).recents) disableSelf()
    }

    override fun onDestroy() {
        if (connected === this) connected = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean = when {
        event.keyCode != KeyEvent.KEYCODE_HOME -> false
        event.action == KeyEvent.ACTION_DOWN -> pressed(event)
        else -> released(event)
    }

    private fun pressed(event: KeyEvent): Boolean {
        if (event.repeatCount > 0) return taken
        taken = event.eventTime - releasedAt < WITHIN_MS
        if (taken) heard?.let { it.twice = true } ?: home?.pressed()
        return taken
    }

    private fun released(event: KeyEvent): Boolean {
        if (taken) return true.also { taken = false }
        val short = !event.isCanceled && event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()
        if (HomeRole.defaultHomePackage(this) != packageName) {
            disableSelf()
        } else if (short && TvRecents.on(this)) {
            releasedAt = event.eventTime
            heard = Heard(if (home?.behind == true) TvLeftApp(applicationContext) else null)
        }
        return false
    }

    internal companion object {
        // Android counts its 300 ms from a little later, once the first press
        // has gone through here.
        private const val WITHIN_MS = 340L

        private var connected: TvHomeService? = null
        private var heard: Heard? = null
        var home: TvHomeKey? = null

        // The home is there: what was heard of the key that brought it.
        fun answered(): Heard? = heard.also { heard = null }

        fun isEnabled(context: Context): Boolean =
            SupernovaAccessibilityService.isEnabled(context, TvHomeService::class.java)

        // Turns it on without turning the others off.
        fun turnOn(context: Context): List<List<String>> {
            val own = ComponentName(context, TvHomeService::class.java).flattenToString()
            val services = SupernovaAccessibilityService.enabled(context) + own
            return listOf(
                listOf(
                    "settings", "put", "secure", Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    services.distinct().joinToString(":")
                ),
                listOf("settings", "put", "secure", Settings.Secure.ACCESSIBILITY_ENABLED, "1")
            )
        }

        // No key goes through here any more.
        fun turnOff() {
            connected?.disableSelf()
        }
    }
}
