package com.supernova.launcher.ui

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

// Holds one action until the keyboard is gone: at once when none is up,
// otherwise when the view's insets report it down, or after a timeout for a
// keyboard that never does.
class KeyboardGate(private val view: () -> View?) {

    private var pending: (() -> Unit)? = null
    private val timeout = Runnable { release() }

    fun afterDown(action: () -> Unit) {
        val root = view()
        val up = root != null && ViewCompat.getRootWindowInsets(root)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        if (!up) {
            action()
            return
        }
        pending = action
        root?.postDelayed(timeout, WAIT_MS)
    }

    // The insets as they arrive.
    fun onInsets(insets: WindowInsetsCompat) {
        if (pending != null && insets.getInsets(WindowInsetsCompat.Type.ime()).bottom == 0) release()
    }

    fun cancel() {
        pending = null
    }

    private fun release() {
        view()?.removeCallbacks(timeout)
        val action = pending ?: return
        pending = null
        action()
    }

    private companion object {
        const val WAIT_MS = 250L
    }
}
