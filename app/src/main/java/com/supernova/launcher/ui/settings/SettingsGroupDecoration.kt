package com.supernova.launcher.ui.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.R
import com.supernova.launcher.ui.dp

// The cards of a settings page: each run of rows between Headers sits on
// one rounded card, the settings gutter in from the sides, with a 4dp inset above its first
// row and below its last and a hairline between rows from the text line
// (72dp in on a tiled page, past the icon tiles; 16dp on a section page) to
// the edge. 24dp separates a card from the next group's label, or from the
// card an Accordion heads; the label sits 8dp over its card (its own
// padding); the Cards page's entries stand 12dp apart, and from the
// card beside them. An open switch or accordion and its rows sit on a tinted
// panel inside the card, 4dp in from it, with no hairlines. Each row draws its
// own slice of the card, so a card scrolled half off screen still draws
// right.
class SettingsGroupDecoration(context: Context, private val adapter: SettingsAdapter) :
    RecyclerView.ItemDecoration() {

    var cardColor: Int
        get() = cardPaint.color
        set(value) {
            cardPaint.color = value
        }

    var dividerColor: Int
        get() = dividerPaint.color
        set(value) {
            dividerPaint.color = value
        }

    // The card's colour washed with the accent: an open switch or accordion
    // with its rows.
    var panelColor: Int
        get() = panelPaint.color
        set(value) {
            panelPaint.color = value
        }

    private val gutter = context.resources.getDimensionPixelSize(R.dimen.settings_gutter)
    private val inset = context.dp(INSET_DP)
    private val groupGap = context.dp(GROUP_GAP_DP)
    // On a tiled page the search bar's own 8dp bottom padding makes up the
    // rest of the 24dp between it and the first card; a section page's list
    // starts under its toolbar or its preview card.
    private val tiledFirstGap = context.dp(GROUP_GAP_DP - SEARCH_PADDING_DP)
    private val radius = context.dp(CORNER_DP).toFloat()
    private val panelRadius = radius - inset
    private val tiledDividerStart = context.dp(TILED_DIVIDER_START_DP)
    private val dividerStart = context.dp(DIVIDER_START_DP)
    private val dividerHeight = context.dp(DIVIDER_DP).coerceAtLeast(1)
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dividerPaint = Paint()
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val slice = RectF()
    private val path = Path()
    private val radii = FloatArray(RADII_SIZE)

    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        val position = parent.getChildAdapterPosition(view)
        if (position == RecyclerView.NO_POSITION) return
        outRect.left = gutter
        outRect.right = gutter
        val firstGap = if (adapter.tiled) tiledFirstGap else groupGap
        if (adapter.isGroupCard(position)) {
            val gap = if (adapter.startsCard(position)) gapAbove(position, firstGap) else 0
            outRect.top = gap + insetAbove(position)
            outRect.bottom = insetBelow(position)
        } else {
            outRect.top = if (position == 0) firstGap else groupGap
        }
    }

    // The room a row keeps over and under it, inside its card: at the card's
    // own ends, and around a panel.
    private fun insetAbove(position: Int): Int =
        if (adapter.startsCard(position) || adapter.startsPanel(position)) inset else 0

    private fun insetBelow(position: Int): Int =
        if (adapter.endsCard(position) || adapter.endsPanel(position)) inset else 0

    // A card under its label sits 8dp under it (the label's padding); one
    // that follows another card stands clear of it.
    private fun gapAbove(position: Int, firstGap: Int): Int = when {
        position == 0 -> firstGap
        adapter.isLabel(position - 1) -> 0
        !adapter.isGroupCard(position - 1) -> groupGap
        else -> groupGap
    }

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val dividerStart = if (adapter.tiled) tiledDividerStart else dividerStart
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION || !adapter.isGroupCard(position)) continue
            val last = adapter.endsCard(position)
            val top = child.top + child.translationY
            val bottom = child.bottom + child.translationY
            slice.set(
                child.left.toFloat(), top - insetAbove(position),
                child.right.toFloat(), bottom + insetBelow(position)
            )
            drawSlice(canvas, if (adapter.startsCard(position)) radius else 0f, if (last) radius else 0f, cardPaint)
            if (adapter.inPanel(position)) {
                slice.set(child.left.toFloat() + inset, top, child.right.toFloat() - inset, bottom)
                val upper = if (adapter.startsPanel(position)) panelRadius else 0f
                drawSlice(canvas, upper, if (adapter.endsPanel(position)) panelRadius else 0f, panelPaint)
            } else if (!last && !adapter.startsPanel(position + 1)) {
                drawDivider(canvas, child, dividerStart)
            }
        }
    }

    private fun drawSlice(canvas: Canvas, upper: Float, lower: Float, paint: Paint) {
        // Corner pairs (x, y) clockwise from top left: the top two, then the
        // bottom two.
        radii.fill(upper, 0, RADII_TOP_END)
        radii.fill(lower, RADII_TOP_END, RADII_SIZE)
        path.reset()
        path.addRoundRect(slice, radii, Path.Direction.CW)
        canvas.drawPath(path, paint)
    }

    private fun drawDivider(canvas: Canvas, child: View, start: Int) {
        val bottom = child.bottom + child.translationY
        canvas.drawRect(
            child.left.toFloat() + start, bottom - dividerHeight, child.right.toFloat(), bottom, dividerPaint
        )
    }

    private companion object {
        const val INSET_DP = 4
        const val GROUP_GAP_DP = 24
        const val SEARCH_PADDING_DP = 8
        const val CORNER_DP = 20
        const val TILED_DIVIDER_START_DP = 72
        const val DIVIDER_START_DP = 16
        const val DIVIDER_DP = 1
        const val RADII_TOP_END = 4
        const val RADII_SIZE = 8
    }
}
