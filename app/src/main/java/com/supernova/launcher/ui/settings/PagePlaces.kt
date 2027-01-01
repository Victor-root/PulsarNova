package com.supernova.launcher.ui.settings

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.doOnPreDraw
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.AppBarLayout

// Where each settings page stood when another was opened from it: the list's
// first row and its offset, and how far the header was scrolled away. Back
// puts the page there again.
internal class PagePlaces(private val list: RecyclerView, private val bar: AppBarLayout) {

    // Kept across a recreation with the activity's own state.
    var saved = Bundle()

    private val rows: LinearLayoutManager? get() = list.layoutManager as? LinearLayoutManager

    private val barBehavior: AppBarLayout.Behavior?
        get() = (bar.layoutParams as? CoordinatorLayout.LayoutParams)?.behavior as? AppBarLayout.Behavior

    // Called with the page's rows still on screen. A list given other rows
    // since (a search just closed) has no place of the page's to keep.
    fun keep(page: String) {
        val first = list.getChildAt(0).takeUnless { list.hasPendingAdapterUpdates() }
        val position = first?.let(list::getChildAdapterPosition) ?: RecyclerView.NO_POSITION
        if (first == null || position == RecyclerView.NO_POSITION) {
            saved.remove(page)
        } else {
            saved.putIntArray(page, intArrayOf(position, offsetOf(first), barBehavior?.topAndBottomOffset ?: 0))
        }
    }

    // False when the page has no kept place. Called once its rows are in.
    fun restore(page: String): Boolean {
        val (position, offset, barOffset) = saved.getIntArray(page) ?: return false
        saved.remove(page)
        rows?.scrollToPositionWithOffset(position, offset)
        // The bar comes back open; once laid out, and before it is drawn, it
        // scrolls away as far as it was.
        bar.setExpanded(true, false)
        if (barOffset != 0) list.doOnPreDraw { scrollBarAway(-barOffset) }
        return true
    }

    private fun scrollBarAway(by: Int) {
        val page = bar.parent as? CoordinatorLayout ?: return
        barBehavior?.onNestedPreScroll(page, bar, list, 0, by, IntArray(2), ViewCompat.TYPE_NON_TOUCH)
    }

    private fun offsetOf(row: View): Int {
        val margin = (row.layoutParams as ViewGroup.MarginLayoutParams).topMargin
        return (rows?.getDecoratedTop(row) ?: 0) - margin - list.paddingTop
    }
}
