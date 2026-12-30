package com.supernova.launcher.tv

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

// The Home key once the recent apps are on. Pressed over an app, it brings the
// home in front, but see-through, and Android draws a home under the apps: the
// app stays on screen, only paused. A second press opens the recent apps over
// it; without one the home shows, as late as Android itself makes it on a TV
// that has such a list. On such a TV, Android does the waiting: the home comes
// once, and TvHomeService has told of a second press.
internal class TvHomeKey(
    private val activity: ComponentActivity,
    // Told whether the key was pressed over something else than the home.
    private val show: (over: Boolean) -> Unit
) : DefaultLifecycleObserver {

    private enum class Place { SHOWN, BEHIND, WAITING, UNDER_LIST }

    private var place = Place.SHOWN
    // In front but not to be seen yet, and the picture of the app the home
    // then comes in over (TvComing).
    var unseen by mutableStateOf(false)
        private set
    var replaced by mutableStateOf<ImageBitmap?>(null)
        private set
    private var left: TvLeftApp? = null
    private var shownAt = 0L
    private val main = Handler(Looper.getMainLooper())

    // An app has the screen.
    val behind get() = place == Place.BEHIND

    // The Home key, whatever was on screen.
    fun pressed() {
        val heard = TvHomeService.answered()
        val again = heard?.twice == true
        left = heard?.app ?: left
        when {
            !TvRecents.on(activity) -> reveal()
            behind && (again || !TvRecents.needsHomeService(activity)) -> comeUnseen(again)
            place == Place.WAITING -> list(left)
            // Twice on the home itself: the same list, over the home.
            place == Place.SHOWN && (again || SystemClock.uptimeMillis() - shownAt < WAIT_MS) -> list(null)
            else -> reveal()
        }
    }

    // Any other key ends the wait: whoever presses it sees where it goes.
    fun handle(event: KeyEvent): Boolean {
        if (place != Place.WAITING) return false
        if (event.action == KeyEvent.ACTION_DOWN) reveal()
        return true
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun comeUnseen(again: Boolean) {
        if (!activity.setTranslucent(true)) return reveal()
        place = Place.WAITING
        unseen = true
        val app = left ?: TvLeftApp(activity.applicationContext)
        if (again) return list(app)
        left = app
        main.postDelayed(::reveal, WAIT_MS)
        // Drawn under the app itself until then: the one gives way to the
        // other with nothing to see.
        activity.lifecycleScope.launch {
            val picture = app.shot.await()?.asImageBitmap()
            if (left === app) replaced = picture
        }
    }

    private fun reveal() {
        main.removeCallbacksAndMessages(null)
        left?.cover()
        left = null
        // Android's own settings are a panel over the home, that stays in sight.
        val over = place != Place.SHOWN || !activity.hasWindowFocus()
        if (place != Place.SHOWN) opaque()
        place = Place.SHOWN
        unseen = false
        shownAt = SystemClock.uptimeMillis()
        show(over)
    }

    // The home stays right under the list, see-through, so that no older app
    // can show there.
    private fun list(over: TvLeftApp?) {
        main.removeCallbacksAndMessages(null)
        if (over != null) place = Place.UNDER_LIST
        left = null
        TvRecentsActivity.open(activity, TvRecentsActivity.Under(over, { activity.moveTaskToBack(true) }, ::uncovered))
    }

    private fun opaque() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.setTranslucent(false)
    }

    // The app under the list was closed, or the list went without a way back
    // to it: the home takes its place.
    private fun uncovered() {
        if (place == Place.UNDER_LIST) reveal()
    }

    // An app has the screen.
    override fun onStop(owner: LifecycleOwner) {
        main.removeCallbacksAndMessages(null)
        left?.cover()
        left = null
        if (place == Place.WAITING || place == Place.UNDER_LIST) opaque()
        place = Place.BEHIND
        come()
    }

    // The home is all there.
    fun come() {
        unseen = false
        replaced = null
    }

    // Back without the Home key: the app closed by itself.
    override fun onResume(owner: LifecycleOwner) {
        if (place == Place.BEHIND) place = Place.SHOWN
    }

    private companion object {
        // Android's own wait for a second press (ViewConfiguration's double
        // tap timeout).
        const val WAIT_MS = 300L
    }
}
