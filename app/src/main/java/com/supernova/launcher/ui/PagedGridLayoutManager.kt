package com.supernova.launcher.ui

import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.max

// The opened folder's grid: pages of `columns` x `rows`, side by side or one
// under another, each filled row by row, as the folder's preview reads its
// members. Cells are the page's width over `columns` and its height over
// `rows`; a tile centres across its cell and sits at its top, so icons line
// up whatever their labels. Only the pages in view are laid out.
//
// gap: what separates a page from the next, in pixels.
@Suppress("TooManyFunctions") // what a LayoutManager has to answer
class PagedGridLayoutManager(
    private val columns: Int,
    private val rows: Int,
    val vertical: Boolean = false,
    private val gap: Int = 0
) : RecyclerView.LayoutManager() {

    // How far the grid is scrolled; a reorder or a removal leaves it be, so
    // the page in view stays in view.
    var offset = 0
        private set

    private val perPage: Int get() = columns * rows
    private val pageWidth: Int get() = width - paddingLeft - paddingRight
    private val pageHeight: Int get() = height - paddingTop - paddingBottom
    private val cellWidth: Int get() = pageWidth / columns
    private val cellHeight: Int get() = pageHeight / rows

    // From one page's start to the next one's.
    val pitch: Int get() = (if (vertical) pageHeight else pageWidth) + gap

    override fun generateDefaultLayoutParams(): RecyclerView.LayoutParams =
        RecyclerView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    override fun canScrollHorizontally(): Boolean = !vertical

    override fun canScrollVertically(): Boolean = vertical

    override fun onLayoutChildren(recycler: RecyclerView.Recycler, state: RecyclerView.State) {
        if (state.itemCount == 0 || pageWidth <= 0 || pageHeight <= 0) {
            removeAndRecycleAllViews(recycler)
            offset = 0
            return
        }
        offset = offset.coerceIn(0, maxOffset(state.itemCount))
        fill(recycler, state.itemCount)
    }

    override fun scrollHorizontallyBy(dx: Int, recycler: RecyclerView.Recycler, state: RecyclerView.State): Int =
        scrollPagesBy(dx, recycler, state)

    override fun scrollVerticallyBy(dy: Int, recycler: RecyclerView.Recycler, state: RecyclerView.State): Int =
        scrollPagesBy(dy, recycler, state)

    private fun scrollPagesBy(distance: Int, recycler: RecyclerView.Recycler, state: RecyclerView.State): Int {
        val next = if (pitch > 0) (offset + distance).coerceIn(0, maxOffset(state.itemCount)) else offset
        val moved = next - offset
        if (moved != 0) {
            offset = next
            fill(recycler, state.itemCount)
            // Tiles scrolled out of view go back to the pool; after a layout
            // RecyclerView does this itself, animating the ones that leave.
            recycler.scrapList.toList().forEach { holder -> recycler.recycleView(holder.itemView) }
        }
        return moved
    }

    override fun computeHorizontalScrollOffset(state: RecyclerView.State): Int = offset

    override fun computeHorizontalScrollExtent(state: RecyclerView.State): Int = pitch

    override fun computeHorizontalScrollRange(state: RecyclerView.State): Int = range(state)

    override fun computeVerticalScrollOffset(state: RecyclerView.State): Int = offset

    override fun computeVerticalScrollExtent(state: RecyclerView.State): Int = pitch

    override fun computeVerticalScrollRange(state: RecyclerView.State): Int = range(state)

    private fun range(state: RecyclerView.State): Int =
        if (state.itemCount == 0) 0 else maxOffset(state.itemCount) + pitch

    // The page the grid is nearest to, and how far to scroll for another.
    fun nearestPage(): Int = if (pitch <= 0) 0 else (offset + pitch / 2) / pitch

    fun distanceTo(page: Int): Int = page.coerceIn(0, lastPage(itemCount)) * pitch - offset

    private fun lastPage(itemCount: Int): Int = if (perPage == 0) 0 else max(0, itemCount - 1) / perPage

    private fun maxOffset(itemCount: Int): Int = lastPage(itemCount) * pitch

    // Every tile on a page that shows any part of the viewport, its padding
    // included, at its cell.
    private fun fill(recycler: RecyclerView.Recycler, itemCount: Int) {
        detachAndScrapAttachedViews(recycler)
        val lead = if (vertical) paddingTop else paddingLeft
        val extent = if (vertical) height else width
        val firstPage = max(0, offset - lead) / pitch
        val lastPage = (offset - lead + extent - 1) / pitch
        val last = ((lastPage + 1) * perPage).coerceAtMost(itemCount) - 1
        for (position in firstPage * perPage..last) {
            val view = recycler.getViewForPosition(position)
            addView(view)
            place(view, position)
        }
    }

    private fun place(view: View, position: Int) {
        val along = position / perPage * pitch - offset
        val inPage = position % perPage
        val cellLeft = paddingLeft + (inPage % columns) * cellWidth + if (vertical) 0 else along
        val cellTop = paddingTop + (inPage / columns) * cellHeight + if (vertical) along else 0
        measureChildWithMargins(view, 0, 0)
        val w = getDecoratedMeasuredWidth(view)
        val left = cellLeft + (cellWidth - w) / 2
        layoutDecoratedWithMargins(view, left, cellTop, left + w, cellTop + getDecoratedMeasuredHeight(view))
    }
}
