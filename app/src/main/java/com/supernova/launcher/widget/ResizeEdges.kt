package com.supernova.launcher.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import com.supernova.launcher.R
import com.supernova.launcher.data.WidgetResize
import com.supernova.launcher.data.WorkspaceGeometry
import com.supernova.launcher.ui.WorkspaceCanvas
import com.supernova.launcher.ui.dp
import com.supernova.launcher.ui.widgetOrigin
import com.supernova.launcher.ui.widgetSize
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class ResizeEdge(val sideways: Boolean, val atEnd: Boolean) {
    LEFT(true, false), TOP(false, false), RIGHT(true, true), BOTTOM(false, true)
}

// A widget's edges on the grid, in steps of `units` to a cell.
internal data class ResizeSteps(val left: Int, val top: Int, val right: Int, val bottom: Int, val units: Int) {

    fun of(edge: ResizeEdge) = when (edge) {
        ResizeEdge.LEFT -> left
        ResizeEdge.TOP -> top
        ResizeEdge.RIGHT -> right
        ResizeEdge.BOTTOM -> bottom
    }

    fun with(edge: ResizeEdge, at: Int) = when (edge) {
        ResizeEdge.LEFT -> copy(left = at)
        ResizeEdge.TOP -> copy(top = at)
        ResizeEdge.RIGHT -> copy(right = at)
        ResizeEdge.BOTTOM -> copy(bottom = at)
    }

    // Where that edge may go: a step from the other one at least, up to the
    // grid's `last`.
    fun range(edge: ResizeEdge, last: Int): IntRange = when (edge) {
        ResizeEdge.LEFT -> 0..right - 1
        ResizeEdge.TOP -> 0..bottom - 1
        ResizeEdge.RIGHT -> left + 1..last
        ResizeEdge.BOTTOM -> top + 1..last
    }

    fun resize(itemId: String, push: Pair<Int, Int>) =
        WidgetResize(itemId, WorkspaceGeometry.CellRect(cells(left), cells(top), cells(right), cells(bottom)), push)

    fun putOn(params: WorkspaceCanvas.WidgetParams) {
        params.cellX = cells(left)
        params.cellY = cells(top)
        params.spanX = cells(right - left)
        params.spanY = cells(bottom - top)
    }

    // The widget's own edges on a canvas this size, less the padding around it.
    fun onCanvas(params: WorkspaceCanvas.WidgetParams, width: Int, height: Int): RectF {
        val x = widgetOrigin(cells(left), params.cols, width, params.inset)
        val y = widgetOrigin(cells(top), params.rows, height, params.inset)
        val across = widgetSize(cells(right - left), params.cols, width, params.inset)
        val along = widgetSize(cells(bottom - top), params.rows, height, params.inset)
        return RectF(x.toFloat(), y.toFloat(), (x + across).toFloat(), (y + along).toFloat())
    }

    private fun cells(steps: Int) = steps / units.toFloat()

    companion object {
        fun of(params: WorkspaceCanvas.WidgetParams, units: Int): ResizeSteps {
            fun step(cell: Float) = (cell * units).roundToInt()
            return ResizeSteps(
                step(params.cellX), step(params.cellY),
                step(params.cellX + params.spanX), step(params.cellY + params.spanY), units
            )
        }
    }
}

// The outline's edge moved by the finger's travel, no further than `limit` and
// no closer to the other one than `least`.
internal fun RectF.stretch(edge: ResizeEdge, travel: Float, limit: Float, least: Float) {
    when (edge) {
        ResizeEdge.LEFT -> left = (left + travel).coerceIn(limit, max(limit, right - least))
        ResizeEdge.TOP -> top = (top + travel).coerceIn(limit, max(limit, bottom - least))
        ResizeEdge.RIGHT -> right = max(left + least, minOf(right + travel, limit))
        ResizeEdge.BOTTOM -> bottom = max(top + least, minOf(bottom + travel, limit))
    }
}

// The edges a press takes: the one whose band it is in, or two at a corner.
internal fun RectF.edgesAt(x: Float, y: Float, band: Float): List<ResizeEdge> {
    if (!grown(band).contains(x, y)) return emptyList()
    val across = nearEnd(x - left, width(), band)?.let { if (it) ResizeEdge.RIGHT else ResizeEdge.LEFT }
    val along = nearEnd(y - top, height(), band)?.let { if (it) ResizeEdge.BOTTOM else ResizeEdge.TOP }
    return listOfNotNull(across, along)
}

internal fun RectF.grown(by: Float) = RectF(this).also { it.inset(-by, -by) }

internal fun View.placedBounds() = RectF(x, y, x + width, y + height)

// Whether a position along `size` is by its end (true) or its start (false),
// null by neither. On a widget narrower than two bands, the nearer.
private fun nearEnd(position: Float, size: Float, band: Float): Boolean? = when {
    position < band && position <= size - position -> false
    position > size - band -> true
    else -> null
}

// The frame's button for the widget's own settings.
@SuppressLint("RtlHardcoded") // A side of the screen, whatever the language.
internal fun resizeSettingsButton(
    context: Context,
    look: WidgetResizeFrame.Look,
    label: String,
    open: () -> Unit
): View = ImageButton(context).apply {
    background = GradientDrawable().apply {
        setColor(look.accent)
        cornerRadius = BUTTON_CORNER_DP * resources.displayMetrics.density
    }
    setImageResource(R.drawable.ic_menu_edit)
    setColorFilter(look.onAccent)
    scaleType = ImageView.ScaleType.FIT_CENTER
    val pad = context.dp((BUTTON_DP - BUTTON_ICON_DP) / 2)
    setPadding(pad, pad, pad, pad)
    contentDescription = label
    setOnClickListener { open() }
    val size = context.dp(BUTTON_DP)
    layoutParams = FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.LEFT)
}

private const val BUTTON_DP = 36
private const val BUTTON_ICON_DP = 24
private const val BUTTON_CORNER_DP = 13f
