package com.supernova.launcher.ui

import android.animation.ValueAnimator
import androidx.core.animation.doOnCancel
import androidx.core.animation.doOnEnd
import kotlin.math.abs
import kotlin.math.floor

// The DOTS style's current-page dot: where it is drawn, in pages, walking
// toward the position the scroll asks for.
internal class StretchingDot(private val redraw: () -> Unit) {

    var position = 0f
        private set
    private var target = 0f
    private var walk: ValueAnimator? = null

    // The page the dot sits settled on, or -1 between pages.
    fun settledOn(): Int = if (position == floor(position)) position.toInt() else -1

    fun jumpTo(scroll: Float, pageCount: Int) {
        walk?.cancel()
        target = PageIndicatorMath.dotTarget(scroll, pageCount)
        position = target
    }

    // Launcher3's animateToPosition: a step at a time toward the latest
    // target, picking the next step up when one ends, so a target that moves
    // mid-step is simply where the walk goes next.
    fun follow(scroll: Float, pageCount: Int, motion: Float) {
        target = PageIndicatorMath.dotTarget(scroll, pageCount)
        step(motion)
    }

    fun cancel() {
        walk?.cancel()
    }

    private fun step(motion: Float) {
        if (abs(position - target) < PageIndicatorMath.SETTLE_ZONE) position = target
        if (walk != null || position == target) return
        val duration = (STEP_MS * motion).toLong()
        if (duration <= 0L) {
            position = target
            return
        }
        var cancelled = false
        walk = ValueAnimator.ofFloat(position, PageIndicatorMath.nextDotStop(position, target)).apply {
            this.duration = duration
            addUpdateListener {
                position = it.animatedValue as Float
                redraw()
            }
            doOnCancel { cancelled = true }
            doOnEnd {
                if (walk === it) walk = null
                if (!cancelled) step(motion)
            }
            start()
        }
    }

    private companion object {
        const val STEP_MS = 150L
    }
}
