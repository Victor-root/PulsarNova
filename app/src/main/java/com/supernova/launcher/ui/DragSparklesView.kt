package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.withTranslation
import com.supernova.launcher.data.WorkspaceGeometry
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// One frame of a drag over a page: its cells, spread over the px rect
// (left, top, width, height) of the page, the finger there, and the cells
// aimed at, if any. Whether those are outlined: not while the item would go
// into a folder instead.
class GridHover(
    val cols: Int,
    val rows: Int,
    val area: android.graphics.RectF,
    val finger: android.graphics.PointF,
    val target: WorkspaceGeometry.CellRect?,
    val outlined: Boolean
) {
    val cellWidth: Float get() = area.width() / cols
    val cellHeight: Float get() = area.height() / rows
}

// The drag grid's sparkles, under the page's items: a four-point one on every
// cell corner, brightest by the finger and gone about a cell and a half away.
// Those at the corners of the cells aimed at (DragOutlineView) light up
// fully; a subgrid target, whose corners fall between sparkles, lights none.
// The view spans the whole page rather than just the canvas, so the ones on
// the grid's outer edge are drawn whole.
class DragSparklesView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val sparkle = sparklePath(RADIUS_DP * density)
    private val shadowRadius = SHADOW_RADIUS_DP * density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private var hover: GridHover? = null
    private var showing = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = INVISIBLE
    }

    // Fades in over `fadeMs` if it was not showing.
    fun update(hover: GridHover, fadeMs: Long) {
        this.hover = hover
        if (!showing) {
            showing = true
            // Caught mid fade-out, it fades back in from where it is.
            if (visibility != VISIBLE) alpha = 0f
            visibility = VISIBLE
            fadeTo(1f, fadeMs) {}
        }
        invalidate()
    }

    fun dismiss(fadeMs: Long) {
        if (!showing) return
        showing = false
        fadeTo(0f, fadeMs) { if (!showing) visibility = INVISIBLE }
    }

    private fun fadeTo(target: Float, durationMs: Long, onEnd: () -> Unit) {
        animate().cancel()
        if (durationMs > 0L && isShown) {
            animate().alpha(target).setDuration(durationMs).setInterpolator(FADE_CURVE).withEndAction(onEnd).start()
        } else {
            alpha = target
            onEnd()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val hover = hover ?: return
        val reach = FADE_DIAGONALS * hypot(hover.cellWidth, hover.cellHeight)
        for (row in 0..hover.rows) {
            val y = hover.area.top + row * hover.cellHeight
            for (col in 0..hover.cols) {
                val x = hover.area.left + col * hover.cellWidth
                val near = 1f - hypot(x - hover.finger.x, y - hover.finger.y) / reach
                val strength = max(near, cornerGlow(hover, col, row))
                if (strength > MIN_STRENGTH) drawSparkle(canvas, x, y, strength.coerceAtMost(1f))
            }
        }
    }

    // 1 on a corner of the cells aimed at, 0 from half a cell away.
    private fun cornerGlow(hover: GridHover, col: Int, row: Int): Float {
        val target = hover.target ?: return 0f
        val dx = min(abs(col - target.left), abs(col - target.right)) * hover.cellWidth
        val dy = min(abs(row - target.top), abs(row - target.bottom)) * hover.cellHeight
        return 1f - hypot(dx, dy) / (min(hover.cellWidth, hover.cellHeight) / 2f)
    }

    private fun drawSparkle(canvas: Canvas, x: Float, y: Float, strength: Float) {
        paint.alpha = (strength * OPAQUE).toInt()
        // The shadow keeps the white legible over a pale wallpaper. It must
        // fade with the sparkle: a translucent shadow colour is not scaled by
        // the paint's alpha.
        paint.setShadowLayer(shadowRadius, 0f, 0f, Color.argb((strength * SHADOW_ALPHA).toInt(), 0, 0, 0))
        canvas.withTranslation(x, y) {
            drawPath(sparkle, paint)
        }
    }

    private companion object {
        const val RADIUS_DP = 10f
        const val SHADOW_RADIUS_DP = 2f
        const val SHADOW_ALPHA = 70f
        const val OPAQUE = 255
        const val FADE_DIAGONALS = 1.4f
        const val MIN_STRENGTH = 0.02f
        val FADE_CURVE = android.view.animation.DecelerateInterpolator(1.5f)

        // The side curves' control points, as fractions of the radius: near
        // the axis for sharp tips, further out for a full body - a ✦.
        const val CURVE_NEAR = 0.10f
        const val CURVE_FAR = 0.45f

        // Four points joined by concave curves, centred on the origin.
        fun sparklePath(radius: Float): Path {
            val near = CURVE_NEAR * radius
            val far = CURVE_FAR * radius
            return Path().apply {
                moveTo(0f, -radius)
                cubicTo(near, -far, far, -near, radius, 0f)
                cubicTo(far, near, near, far, 0f, radius)
                cubicTo(-near, far, -far, near, -radius, 0f)
                cubicTo(-far, -near, -near, -far, 0f, -radius)
                close()
            }
        }
    }
}
