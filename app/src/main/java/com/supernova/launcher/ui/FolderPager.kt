package com.supernova.launcher.ui

import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

// Moves a folder's grid by whole pages: a fling goes to the next one, a drag
// let go settles on the nearer.
//
// smooth: false with animations off, when a page lands at once.
internal class FolderPager(
    private val grid: RecyclerView,
    private val pages: PagedGridLayoutManager,
    private val smooth: Boolean
) {

    fun attach() {
        grid.onFlingListener = object : RecyclerView.OnFlingListener() {
            override fun onFling(velocityX: Int, velocityY: Int): Boolean {
                val velocity = if (pages.vertical) velocityY else velocityX
                val from = if (pages.pitch > 0) pages.offset / pages.pitch else 0
                scrollTo(if (velocity > 0) from + 1 else from)
                return true
            }
        }
        grid.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) scrollTo(pages.nearestPage())
            }
        })
    }

    private fun scrollTo(page: Int) {
        val distance = pages.distanceTo(page)
        if (abs(distance) > 0) grid.scrollPages(pages, distance, smooth)
    }
}

// By a distance along the way its pages go.
internal fun RecyclerView.scrollPages(pages: PagedGridLayoutManager, distance: Int, smooth: Boolean) {
    val dx = if (pages.vertical) 0 else distance
    val dy = if (pages.vertical) distance else 0
    if (smooth) smoothScrollBy(dx, dy) else scrollBy(dx, dy)
}
