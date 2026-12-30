package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.graphics.Paint
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.widget.TextView
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import kotlin.math.roundToInt

// Tile labels as the reference launcher draws them, measured beside it on two
// phones: a name that does not fit its line has its letters set closer to fit
// it, by no more than CLOSEST, and wraps if it still does not fit; a label
// keeps SIDE_DP clear on both sides, but in the dock, where one of a single
// line runs the whole width of its slot; what is left over ends in an
// ellipsis, not a fade.
// Letters sit on subpixels, so a tightened name is exactly as narrow as asked.
// A label sits GAP_DP further from its icon. FadingTextView calls fit before
// it measures.
object LabelFit {

    // Between two letters, in ems.
    private const val CLOSEST = -0.05f
    private const val SIDE_DP = 3.7f
    // Kept between a tightened name and its room, so it never wraps by a rounding.
    private const val SLACK_PX = 1.5f
    private const val GAP_DP = 2f
    private const val LINE_DP_PER_SP = 1.345f

    // The label's paint at full width, to measure with: its own carries the
    // spacing it was last given.
    private val measure = TextPaint()

    // A plain number, built in: older Android knows the value too.
    @SuppressLint("InlinedApi")
    fun style(view: TextView) {
        if (on(view)) return
        view.setTag(R.id.tag_label_fit, true)
        view.paintFlags = view.paintFlags or Paint.SUBPIXEL_TEXT_FLAG
        view.ellipsize = TextUtils.TruncateAt.END
        view.breakStrategy = LineBreaker.BREAK_STRATEGY_SIMPLE
    }

    fun on(view: TextView): Boolean = view.getTag(R.id.tag_label_fit) == true

    // A label whose room is its tile's but for its own padding, whatever its
    // lines (the folders').
    fun uncap(view: TextView) = view.setTag(R.id.tag_label_uncapped, true)

    // One whose single line runs its slot's whole width (the dock's).
    fun widen(view: TextView) = view.setTag(R.id.tag_label_wide, true)

    // The room the dock keeps for its labels' lines, in dp; 0 with them off.
    fun dockLinesDp(prefs: LauncherPrefs, fontScale: Float): Float {
        if (!prefs.dockLabels) return 0f
        val lines = if (LabelStyler.singleLineFor(LabelContext.DOCK, prefs)) 1 else 2
        return lines * LabelStyler.sizeFor(LabelContext.DOCK, prefs) * LINE_DP_PER_SP * fontScale
    }

    // The label's own padding, from before any room was taken from it.
    private class Padding(val left: Int, val top: Int, val right: Int, val bottom: Int)

    // Before the label is measured at `widthSpec`: its room and its spacing.
    fun fit(view: TextView, widthSpec: Int) {
        if (!on(view)) return
        val own = view.getTag(R.id.tag_label_padding) as? Padding
            ?: Padding(view.paddingLeft, view.paddingTop, view.paddingRight, view.paddingBottom)
                .also { view.setTag(R.id.tag_label_padding, it) }
        val width = View.MeasureSpec.getSize(widthSpec)
        val density = view.resources.displayMetrics.density
        val top = own.top + (GAP_DP * density).roundToInt()
        val (left, right) = when {
            view.maxLines <= 1 && view.getTag(R.id.tag_label_wide) == true -> 0 to 0
            view.getTag(R.id.tag_label_uncapped) == true -> own.left to own.right
            else -> (SIDE_DP * density).toInt().let { it to it }
        }
        if (view.paddingLeft != left || view.paddingTop != top || view.paddingRight != right) {
            view.setPadding(left, top, right, own.bottom)
        }
        val room = width - view.paddingLeft - view.paddingRight
        measure.set(view.paint)
        val spacing = if (width > 0) spacing(view.text, room) else 0f
        if (view.letterSpacing != spacing) view.letterSpacing = spacing
    }

    // What fits the text to `room`: letters as they are, just close enough,
    // or CLOSEST where that is not enough or the glyphs do not add up.
    private fun spacing(text: CharSequence, room: Int): Float {
        val over = widthAt(text, 0f) + SLACK_PX - room
        val enough = -over / (text.length * measure.textSize)
        return when {
            over <= SLACK_PX -> 0f
            enough > CLOSEST && widthAt(text, enough) < room -> enough
            else -> CLOSEST
        }
    }

    private fun widthAt(text: CharSequence, spacing: Float): Float {
        measure.letterSpacing = spacing
        return Layout.getDesiredWidth(text, measure)
    }
}
