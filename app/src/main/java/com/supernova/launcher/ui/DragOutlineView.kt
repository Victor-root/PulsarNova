package com.supernova.launcher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator

// The cells a drop would take, outlined over the page's items. The outline
// does not slide: a new target's fades in while the last one's fades out.
class DragOutlineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // One target's outline, on its way in or out.
    private class Outline(val rect: RectF) {
        var strength = 0f
        var fade: ValueAnimator? = null
    }

    private val outlines = mutableListOf<Outline>()
    private var current: Outline? = null

    private val radius = RADIUS_DP * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = STROKE_DP * resources.displayMetrics.density
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun update(hover: GridHover, color: Int, fadeMs: Long) {
        paint.color = color
        aim(hover.target?.takeIf { hover.outlined }?.let { cells ->
            RectF(
                hover.area.left + cells.left * hover.cellWidth, hover.area.top + cells.top * hover.cellHeight,
                hover.area.left + cells.right * hover.cellWidth, hover.area.top + cells.bottom * hover.cellHeight
            )
        }, fadeMs)
    }

    fun dismiss(fadeMs: Long) = aim(null, fadeMs)

    private fun aim(rect: RectF?, fadeMs: Long) {
        if (rect == current?.rect) return
        current?.let { fade(it, 0f, fadeMs) }
        // Back on one still fading out, that one returns.
        current = rect?.let { outlines.firstOrNull { it.rect == rect } ?: Outline(rect).also(outlines::add) }
        current?.let { fade(it, 1f, fadeMs) }
    }

    private fun fade(outline: Outline, target: Float, durationMs: Long) {
        outline.fade?.cancel()
        if (durationMs <= 0L || !isShown) return reach(outline, target)
        outline.fade = ValueAnimator.ofFloat(outline.strength, target).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                outline.strength = it.animatedValue as Float
                if (it.animatedFraction == 1f) reach(outline, target) else invalidate()
            }
            start()
        }
    }

    private fun reach(outline: Outline, strength: Float) {
        outline.strength = strength
        if (strength == 0f) outlines.remove(outline)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val color = paint.color
        val opaque = paint.alpha
        for (outline in outlines) {
            paint.alpha = (opaque * outline.strength).toInt()
            canvas.drawRoundRect(outline.rect, radius, radius, paint)
        }
        paint.color = color
    }

    private companion object {
        const val STROKE_DP = 8f / 3f
        const val RADIUS_DP = 10f
    }
}
