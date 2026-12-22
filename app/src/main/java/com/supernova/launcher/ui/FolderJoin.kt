package com.supernova.launcher.ui

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.hypot

// The icon a dragged one would join in a folder: while the hover stays on it,
// a folder's plate swells out behind it - behind an app, to show the folder a
// drop makes, or behind a folder, whose own plate then seems to open.
internal class FolderJoin(private val plate: () -> Drawable, private val durationMs: () -> Long) {

    // The icon image joined, on a page or in the dock.
    var target: View? = null
        private set
    private var ring: Ring? = null

    fun show(icon: View?) {
        if (icon === target) return
        ring?.shrink(durationMs())
        target = icon
        ring = icon?.let { Ring(it, plate()).apply { grow(durationMs()) } }
    }

    private class Ring(private val icon: View, private val plate: Drawable) : Drawable() {

        private var size = 1f
        private var motion: ValueAnimator? = null

        init {
            icon.background = this
        }

        override fun onBoundsChange(bounds: Rect) {
            plate.setBounds(
                bounds.left + icon.paddingLeft, bounds.top + icon.paddingTop,
                bounds.right - icon.paddingRight, bounds.bottom - icon.paddingBottom
            )
        }

        fun grow(durationMs: Long) = sizeTo(GROWN, durationMs) {}

        fun shrink(durationMs: Long) = sizeTo(1f, durationMs) { if (icon.background === this) icon.background = null }

        private fun sizeTo(target: Float, durationMs: Long, onEnd: () -> Unit) {
            motion?.cancel()
            motion = ValueAnimator.ofFloat(size, target).apply {
                duration = durationMs
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    size = it.animatedValue as Float
                    invalidateSelf()
                    if (it.animatedFraction == 1f) onEnd()
                }
                start()
            }
        }

        override fun draw(canvas: Canvas) {
            val saved = canvas.save()
            canvas.scale(size, size, plate.bounds.exactCenterX(), plate.bounds.exactCenterY())
            plate.draw(canvas)
            canvas.restoreToCount(saved)
        }

        override fun setAlpha(alpha: Int) = Unit

        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    companion object {
        private const val GROWN = 1.2f
        const val SWELL_MS = 100L
        // How near the two icons' centres come, in shares of the icon.
        private const val REACH = 0.51f

        // Whether a picture centred at (dx, dy) off an icon drawn `size` px
        // wide would join it.
        fun reaches(dx: Float, dy: Float, size: Float): Boolean = hypot(dx, dy) <= size * REACH
    }
}
