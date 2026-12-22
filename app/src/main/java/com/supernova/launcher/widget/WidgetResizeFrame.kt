package com.supernova.launcher.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import com.supernova.launcher.data.WidgetResize
import com.supernova.launcher.ui.WorkspaceCanvas
import com.supernova.launcher.ui.cellSize
import com.supernova.launcher.ui.screenScale
import kotlin.math.abs
import kotlin.math.roundToInt

// An outline on a widget's edges with a handle on each. Any widget resizes both
// ways, whatever its provider declares, down to one step. A drag from anywhere
// along an edge, either side of it, moves that edge, a corner both of its
// edges: the outline follows the finger, and the widget takes the next cells
// once the edge is most of the way there, what is in the way stepping aside.
// Let go, the outline settles on the widget.
//
// It covers the page's canvas and draws in its pixels. The activity hands a
// drag over from dispatchTouchEvent (WidgetController), so nothing else reads
// it. It stays up through the rebind a resize brings, for the next drag: the
// page keeps it, and the activity anchors it to the widget's new view and
// cells until it is dismissed.
class WidgetResizeFrame(
    context: Context,
    // The widget it frames; a rebind finds the widget's new view by it.
    val itemId: String,
    // Steps per cell: 2 with subgrid positioning, which resizes in half cells.
    private val units: Int,
    private val look: Look,
    private val host: Host
) : FrameLayout(context) {

    class Look(val accent: Int, val onAccent: Int, val glideMs: Long)

    interface Host {
        // The page makes room for this size, or has none and this is false.
        fun canTake(canvas: ViewGroup, resize: WidgetResize): Boolean
        fun commit(resize: WidgetResize)

        // The resize is off: what stepped aside comes back.
        fun dismiss()
    }

    enum class Press { FRAME, WIDGET, OUTSIDE }

    // Only its width changes: the search bar keeps its height.
    var sidesOnly = false

    // One drag: the edges it moves, where the finger and the widget were at its
    // start, and the way the last step went.
    private class Drag(
        val edges: List<ResizeEdge>,
        val x: Float,
        val y: Float,
        val scale: Float,
        val steps: ResizeSteps,
        val outline: RectF
    ) {
        var push = 0 to 0
    }

    private var steps = ResizeSteps(0, 0, 1, 1, units)
    private var widgetView: View? = null
    private var drag: Drag? = null

    // The button for the widget's own settings, in the frame's bottom right.
    var settings: View? = null
        set(value) {
            field = value
            value?.let(::addView)
        }

    // Where the outline is while it is not on the widget: under a drag, and
    // gliding back after one.
    private var loose: RectF? = null
    private var glide: ValueAnimator? = null
    private var restingAlpha = 1f

    private val density = resources.displayMetrics.density
    private val handleRadius = HANDLE_RADIUS_DP * density
    private val screenLocation = IntArray(2)
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = STROKE_DP * density
        color = look.accent
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.accent }

    init {
        setWillNotDraw(false)
        clipChildren = false
    }

    private val cells get() = widgetView?.layoutParams as? WorkspaceCanvas.WidgetParams

    // The outline on the widget.
    private val resting get() = cells?.let { steps.onCanvas(it, width, height) } ?: RectF()

    // Puts the frame around the widget's host view: when the frame opens, and
    // after every rebind of its page, which gives the widget new params from
    // the model (a committed resize does) or a new view. A drag in progress
    // keeps its own size - that rebind is catching up with an earlier lift -
    // and hands it to the new params.
    // False if the view isn't a widget laid out in cells.
    fun anchor(widgetView: View): Boolean {
        val params = widgetView.layoutParams as? WorkspaceCanvas.WidgetParams ?: return false
        this.widgetView = widgetView
        if (drag != null) {
            steps.putOn(params)
        } else {
            steps = ResizeSteps.of(params, units)
        }
        refresh()
        return true
    }

    // What a press at this screen point is on, starting the drag if that is an
    // edge's band. Not shown also covers a frame left on a page the pager has
    // let go. Measured in the canvas's own pixels: edit mode scales the page
    // down, and the band stays the same size on screen.
    fun press(rawX: Float, rawY: Float): Press {
        if (!isShown) return Press.OUTSIDE
        glide?.end()
        getLocationOnScreen(screenLocation)
        val scale = screenScale().x
        val x = (rawX - screenLocation[0]) / scale
        val y = (rawY - screenLocation[1]) / scale
        val outline = resting
        val onButton = settings?.placedBounds()?.grown(BUTTON_REACH_DP * density)?.contains(x, y) == true
        settings?.isPressed = onButton
        val edges = outline.edgesAt(x, y, GRAB_BAND_DP * density / scale)
            .filter { !onButton && (it.sideways || !sidesOnly) }
        if (edges.isNotEmpty()) {
            drag = Drag(edges, rawX, rawY, scale, steps, outline)
            loose = RectF(outline)
            restingAlpha = 0f
            refresh()
        }
        return when {
            edges.isNotEmpty() || onButton -> Press.FRAME
            outline.contains(x, y) -> Press.WIDGET
            else -> Press.OUTSIDE
        }
    }

    fun dragTo(rawX: Float, rawY: Float) {
        val drag = drag ?: return
        val params = cells ?: return
        val dx = (rawX - drag.x) / drag.scale
        val dy = (rawY - drag.y) / drag.scale
        val outline = RectF(drag.outline)
        for (edge in drag.edges) {
            val travel = if (edge.sideways) dx else dy
            val count = if (edge.sideways) params.cols else params.rows
            val cell = cellSize(if (edge.sideways) width else height, count)
            val limit = if (edge.atEnd) cell * count - params.inset else params.inset
            outline.stretch(edge, travel, limit.toFloat(), handleRadius * 2)
            step(drag, edge, travel * units / cell, steps.range(edge, count * units))
        }
        loose = outline
        refresh()
    }

    // The widget's edge, `travel` steps from where the drag found it: to the
    // step it is nearest, or as near that as the page can make room for.
    private fun step(drag: Drag, edge: ResizeEdge, travel: Float, range: IntRange) {
        val canvas = parent as? ViewGroup ?: return
        val now = steps.of(edge)
        val ahead = travel - (now - drag.steps.of(edge))
        val wanted = if (abs(ahead) > STEP_THRESHOLD) (now + ahead.roundToInt()).coerceIn(range) else now
        val way = if (wanted > now) 1 else -1
        val push = if (edge.sideways) way to 0 else 0 to way
        generateSequence(wanted) { it - way }.takeWhile { it != now }.map { steps.with(edge, it) }
            .firstOrNull { host.canTake(canvas, it.resize(itemId, push)) }
            ?.let { taken ->
                steps = taken
                drag.push = push
                cells?.let(taken::putOn)
                widgetView?.requestLayout()
            }
    }

    // The press is over, by the finger's lift or cut short.
    fun endPress(lifted: Boolean) {
        val button = settings
        if (button?.isPressed == true) {
            button.isPressed = false
            if (lifted) button.performClick()
        }
        val ended = drag ?: return
        drag = null
        settle()
        host.commit(steps.resize(itemId, ended.push))
    }

    // The outline back on the widget and its other handles back.
    private fun settle() {
        val from = loose ?: return
        glide = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = look.glideMs
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                val to = resting
                fun between(a: Float, b: Float) = a + (b - a) * t
                loose = RectF(
                    between(from.left, to.left), between(from.top, to.top),
                    between(from.right, to.right), between(from.bottom, to.bottom)
                ).takeIf { t < 1f }
                restingAlpha = t
                refresh()
            }
            start()
        }
    }

    private fun refresh() {
        val outline = loose ?: resting
        settings?.let {
            val margin = BUTTON_MARGIN_DP * density
            it.translationX = outline.right - margin - it.layoutParams.width
            it.translationY = outline.bottom - margin - it.layoutParams.height
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        refresh()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        glide?.cancel()
        if (drag != null) host.dismiss()
        drag = null
        loose = null
        restingAlpha = 1f
    }

    override fun onDraw(canvas: Canvas) {
        val outline = loose ?: resting
        val corner = CORNER_DP * density
        canvas.drawRoundRect(outline, corner, corner, outlinePaint)
        for (edge in ResizeEdge.entries) {
            if (sidesOnly && !edge.sideways) continue
            val alpha = if (drag?.edges?.contains(edge) == true) 1f else restingAlpha
            handlePaint.alpha = (alpha * OPAQUE).roundToInt()
            val end = if (edge.sideways) outline.right else outline.bottom
            val start = if (edge.sideways) outline.left else outline.top
            val at = if (edge.atEnd) end else start
            canvas.drawCircle(
                if (edge.sideways) at else outline.centerX(), if (edge.sideways) outline.centerY() else at,
                handleRadius, handlePaint
            )
        }
    }

    private companion object {
        const val STROKE_DP = 2f
        const val CORNER_DP = 8f
        const val HANDLE_RADIUS_DP = 8f

        // How far either side of an edge a press still takes it.
        const val GRAB_BAND_DP = 24f

        // How far towards the next step, in steps, before the widget takes it.
        const val STEP_THRESHOLD = 0.66f
        const val OPAQUE = 255

        const val BUTTON_MARGIN_DP = 14f
        const val BUTTON_REACH_DP = 6f
    }
}
