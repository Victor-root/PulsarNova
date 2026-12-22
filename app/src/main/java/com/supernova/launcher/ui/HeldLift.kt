package com.supernova.launcher.ui

import android.view.View
import android.view.animation.DecelerateInterpolator

// An icon lifted under the finger that long-pressed it, from the press until
// it is dragged or let go: a little larger than at rest, it follows the
// finger where its menu stands. It is the icon's own view that moves, so it
// works in any window, and its label stays behind.
internal class HeldLift(private val icon: View) {

    init {
        val scale = scaleOf(icon.width, icon.resources.displayMetrics.density)
        icon.animate().cancel()
        icon.scaleX = scale
        icon.scaleY = scale
    }

    // The finger is this far from where it pressed.
    fun follow(dx: Float, dy: Float) {
        icon.translationX = dx
        icon.translationY = dy
    }

    // Let go: back to its place.
    fun release(durationMs: Long) {
        if (durationMs <= 0L) return end()
        icon.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f)
            .setDuration(durationMs).setInterpolator(DecelerateInterpolator()).start()
    }

    // Back at once, for whatever is about to measure it.
    fun end() {
        icon.animate().cancel()
        follow(0f, 0f)
        icon.scaleX = 1f
        icon.scaleY = 1f
    }

    companion object {
        // How much wider than at rest a lifted icon's box is.
        private const val GROWTH_DP = 6f
        const val RELEASE_MS = 85L

        fun scaleOf(boxPx: Int, density: Float): Float = 1f + density * GROWTH_DP / boxPx.coerceAtLeast(1)
    }
}
