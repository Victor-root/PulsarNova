package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withSave
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.min

// The dots of a folder's pages, in a row beside its name or in a column
// beside its grid: the home screen's stretching dots, in the folder's color.
class FolderDotsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val span = FloatArray(2)
    private val dot = StretchingDot(::invalidate)
    private var upright = false
    private var pages = 1
    private var motion = 1f

    // surface and text: the folder's own colors.
    internal fun configure(upright: Boolean, surface: Int, text: Int, motion: Float) {
        this.upright = upright
        this.motion = motion
        paint.color = ColorUtils.blendARGB(surface or OPAQUE, text or OPAQUE, TEXT_SHARE)
    }

    // Follows the grid's pages, as they scroll and as apps come and go.
    internal fun follow(grid: RecyclerView, manager: PagedGridLayoutManager, pagesOf: (Int) -> Int) {
        val adapter = grid.adapter ?: return
        fun count() {
            pages = pagesOf(adapter.itemCount)
            isVisible = pages > 1
            requestLayout()
        }
        count()
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() = count()

            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = count()

            override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = count()
        })
        grid.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (manager.pitch > 0) dot.follow(manager.offset / manager.pitch.toFloat(), pages, motion)
                invalidate()
            }
        })
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val along = ((SPACING_DP * (pages - 1) + 2 * RADIUS_DP + 2 * END_DP) * density).toInt()
        val across = ((2 * RADIUS_DP + 2 * SIDE_DP) * density).toInt()
        setMeasuredDimension(
            resolveSize(if (upright) across else along, widthMeasureSpec),
            resolveSize(if (upright) along else across, heightMeasureSpec)
        )
    }

    override fun onDetachedFromWindow() {
        dot.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (pages <= 1) return
        val length = if (upright) height else width
        val across = if (upright) width else height
        val middle = across / 2f
        val natural = SPACING_DP * density
        val spacing = min(natural, (length - 2 * RADIUS_DP * density) / (pages - 1))
        canvas.withSave {
            if (upright) {
                // Drawn as a row, stood on its end: the first page's dot on top.
                rotate(QUARTER_TURN)
                translate(0f, -across.toFloat())
            } else if (layoutDirection == LAYOUT_DIRECTION_RTL) {
                scale(-1f, 1f, length / 2f, 0f)
            }
            drawRow(this, (length - spacing * (pages - 1)) / 2f, middle, spacing)
        }
    }

    private fun drawRow(canvas: Canvas, first: Float, middle: Float, spacing: Float) {
        val radius = min(RADIUS_DP * density, spacing / 2f)
        val settled = dot.settledOn()
        paint.alpha = RESTING_ALPHA
        for (page in 0 until pages) {
            if (page != settled) canvas.drawCircle(first + page * spacing, middle, radius, paint)
        }
        paint.alpha = Color.alpha(OPAQUE)
        PageIndicatorMath.dotSpan(dot.position, radius, spacing, span)
        rect.set(first + span[0], middle - radius, first + span[1], middle + radius)
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    private companion object {
        const val RADIUS_DP = 4f
        const val SPACING_DP = 12f
        const val END_DP = 6f
        const val SIDE_DP = 8f
        const val QUARTER_TURN = 90f

        // The folder's color darkened by its text's, as measured.
        const val TEXT_SHARE = 0.28f
        const val RESTING_ALPHA = 128
        const val OPAQUE = Color.BLACK
    }
}
