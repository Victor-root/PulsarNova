package com.supernova.launcher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator

// How the search window comes and goes, fitted to frames measured on the
// reference. Opening: the bar alone fades in, then the panel's bottom edge
// grows from the bar to its full height while what is under the bar fades in.
// Closing: the whole panel fades out.
//
// Fits: the bar's opacity and the content's follow t^1.5 (Accelerate 0.75);
// the edge follows easeInOutSine, cubic-bezier(.37,0,.63,1), over 300 ms
// (within 5 px of 800 against the measured frames); the close follows
// (1-t)^2 (Decelerate 1.0).
class SearchWindowMotion(
    private val panel: View,
    // Everything under the bar.
    private val content: List<View>,
    private val cornerPx: () -> Float,
    // The panel's height with the bar alone showing.
    private val barPx: () -> Int
) {
    private var revealed = 1f
    private var animators = emptyList<Animator>()

    private val outline = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            val bottom = barPx() + ((view.height - barPx()) * revealed).toInt()
            outline.setRoundRect(0, 0, view.width, bottom.coerceAtMost(view.height), cornerPx())
        }
    }

    // The panel clipped to its shape, and to the growing edge while it grows.
    fun attach() {
        panel.outlineProvider = outline
        panel.clipToOutline = true
    }

    fun detach() {
        cancel()
        panel.outlineProvider = ViewOutlineProvider.BACKGROUND
        panel.clipToOutline = false
    }

    fun cancel() {
        animators.forEach(Animator::cancel)
        animators = emptyList()
    }

    // Fully shown, at once.
    fun settle() {
        cancel()
        panel.alpha = 1f
        content.forEach { it.alpha = 1f }
        reveal(1f)
    }

    fun open(factor: Float) {
        cancel()
        panel.alpha = 0f
        content.forEach { it.alpha = 0f }
        reveal(0f)
        animators = listOf(
            ramp(0f, 1f, BAR_FADE_MS, 0L, factor, AccelerateInterpolator(ACCELERATE)) { panel.alpha = it },
            ramp(0f, 1f, CONTENT_FADE_MS, CONTENT_DELAY_MS, factor, AccelerateInterpolator(ACCELERATE)) { alpha ->
                content.forEach { it.alpha = alpha }
            },
            ramp(0f, 1f, GROW_MS, GROW_DELAY_MS, factor, PathInterpolator(SINE_X1, 0f, SINE_X2, 1f), ::reveal)
        )
        animators.forEach(Animator::start)
    }

    fun close(factor: Float, end: () -> Unit) {
        cancel()
        animators = listOf(
            ramp(panel.alpha, 0f, CLOSE_MS, 0L, factor, DecelerateInterpolator(DECELERATE)) { panel.alpha = it }
                .apply {
                    addListener(object : AnimatorListenerAdapter() {
                        private var cancelled = false

                        override fun onAnimationCancel(animation: Animator) {
                            cancelled = true
                        }

                        override fun onAnimationEnd(animation: Animator) {
                            if (!cancelled) end()
                        }
                    })
                }
        )
        animators.forEach(Animator::start)
    }

    private fun reveal(fraction: Float) {
        revealed = fraction
        panel.invalidateOutline()
    }

    @Suppress("LongParameterList")
    private fun ramp(
        from: Float,
        to: Float,
        ms: Long,
        delayMs: Long,
        factor: Float,
        interpolator: android.view.animation.Interpolator,
        update: (Float) -> Unit
    ): ValueAnimator = ValueAnimator.ofFloat(from, to).apply {
        duration = (ms * factor).toLong()
        startDelay = (delayMs * factor).toLong()
        this.interpolator = interpolator
        addUpdateListener { update(it.animatedValue as Float) }
    }

    companion object {
        private const val BAR_FADE_MS = 80L
        private const val CONTENT_FADE_MS = 90L
        private const val CONTENT_DELAY_MS = 100L
        private const val GROW_MS = 300L
        private const val GROW_DELAY_MS = 96L
        private const val CLOSE_MS = 125L
        private const val ACCELERATE = 0.75f
        private const val DECELERATE = 1f
        private const val SINE_X1 = 0.37f
        private const val SINE_X2 = 0.63f
    }
}
