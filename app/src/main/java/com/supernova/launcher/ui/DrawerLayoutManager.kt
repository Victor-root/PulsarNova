package com.supernova.launcher.ui

import android.content.Context
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

// The drawer list's layout: a grid, one column wide for the list style,
// whose scrollbar adds up real rows. RecyclerView's own estimate takes the
// average height per item on screen and multiplies it out, so the frequent
// row - one item, two rows tall - and a short last row each shifted it as
// they came and went, and the fast scrollbar's thumb jumped. Here each row
// is measured as it is laid out and remembered (ScrollRows), and the scroll
// position is the rows above the top one plus how far that one has gone.
// The ends come out exact whatever a row never seen is guessed at: at the
// top nothing is above, and at the bottom the same guess is in the total.
class DrawerLayoutManager(
    context: Context,
    spanCount: Int,
    private val onLaidOut: () -> Unit = {}
) : GridLayoutManager(context, spanCount) {

    // How far the head over the list goes up with it (DrawerHead): a list too
    // short to scroll that far gets the room to, as a longer one has it.
    var collapse = 0
    private var room = 0

    override fun getPaddingBottom(): Int = super.getPaddingBottom() + room

    // The list from its first item, `offset` up its top.
    fun startAt(offset: Int) {
        room = height
        scrollToPositionWithOffset(0, -offset)
    }

    override fun onLayoutChildren(recycler: RecyclerView.Recycler, state: RecyclerView.State) {
        super.onLayoutChildren(recycler, state)
        if (state.isPreLayout || (collapse == 0 && room == 0)) return
        regroup = true
        syncRows()
        val content = paddingTop + rows.total + super.getPaddingBottom()
        val wanted = if (collapse == 0) 0 else (height + collapse - content).coerceAtLeast(0)
        if (wanted == room) return
        room = wanted
        super.onLayoutChildren(recycler, state)
    }

    private val rows = ScrollRows()
    // Every change to the items or the columns ends in a layout pass, and
    // the children on screen match the rows grouped after it; in between,
    // they still match the old ones.
    private var regroup = true
    private var rowsWidth = 0

    override fun onLayoutCompleted(state: RecyclerView.State?) {
        super.onLayoutCompleted(state)
        regroup = true
        onLaidOut()
    }

    override fun computeVerticalScrollRange(state: RecyclerView.State): Int {
        if (syncRows() == null) return 0
        return paddingTop + rows.total + super.getPaddingBottom()
    }

    override fun computeVerticalScrollExtent(state: RecyclerView.State): Int =
        if (childCount == 0) 0 else height

    override fun computeVerticalScrollOffset(state: RecyclerView.State): Int {
        val top = syncRows() ?: return 0
        val params = top.layoutParams as RecyclerView.LayoutParams
        val row = rows.rowOf(params.viewLayoutPosition)
        return (rows.top(row) + paddingTop - (getDecoratedTop(top) - params.topMargin)).coerceAtLeast(0)
    }

    // Puts the list `offset` down from its top by the same rows the
    // scrollbar reads, so a thumb dragged there lands the list where the
    // thumb is. Takes effect on the next layout pass.
    fun scrollToOffset(offset: Int) {
        syncRows()
        if (rows.rowCount == 0) return
        val row = rows.rowAt(offset)
        scrollToPositionWithOffset(rows.firstPosition(row), rows.top(row) - offset)
    }

    // How far down the list the row holding `position` starts.
    fun offsetOf(position: Int): Int {
        syncRows()
        if (rows.rowCount == 0) return 0
        return rows.top(rows.rowOf(position))
    }

    // Brings the rows up to date with the items and measures the ones laid
    // out; returns the topmost child, null when there is none.
    private fun syncRows(): View? {
        if (regroup) {
            regroup = false
            rows.group(itemCount, spanCount) { spanSizeLookup.getSpanSize(it) }
        }
        if (width != rowsWidth) {
            rowsWidth = width
            rows.forgetHeights()
        }
        var top: View? = null
        var topPosition = Int.MAX_VALUE
        for (index in 0 until childCount) {
            val child = getChildAt(index) ?: continue
            val params = child.layoutParams as RecyclerView.LayoutParams
            val position = params.viewLayoutPosition
            if (!params.isItemRemoved && position in 0 until rows.itemCount) {
                val height = getDecoratedMeasuredHeight(child) + params.topMargin + params.bottomMargin
                rows.record(rows.rowOf(position), height)
                if (position < topPosition) {
                    topPosition = position
                    top = child
                }
            }
        }
        return top
    }
}
