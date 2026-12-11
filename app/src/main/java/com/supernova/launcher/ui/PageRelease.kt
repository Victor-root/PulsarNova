package com.supernova.launcher.ui

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SnapHelper
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

// The page a release of the home pager ends on, as the reference decides it: a
// flick faster than a set speed goes one page on in its direction, whatever
// the distance; a slower release goes on only once the pages have been moved
// some 0.35 of a page, and stays otherwise. Positions are in pages along the
// list; a velocity is positive towards higher ones.
internal object PageRelease {
    private const val MIN_FLING_VELOCITY_DP = 500f
    private const val TURN_SHARE = 0.35f

    fun minFling(recycler: RecyclerView): Float = MIN_FLING_VELOCITY_DP * recycler.resources.displayMetrics.density

    fun target(start: Int, position: Float, velocity: Float, minFling: Float, count: Int): Int {
        val target = if (abs(velocity) >= minFling) {
            if (velocity > 0) floor(position).toInt() + 1 else ceil(position).toInt() - 1
        } else {
            val travelled = position - start
            start + sign(travelled).toInt() * floor(abs(travelled) + 1f - TURN_SHARE).toInt()
        }
        return target.coerceIn(0, (count - 1).coerceAtLeast(0))
    }

    // The target for the pager as it stands, null while it cannot be told.
    fun target(recycler: RecyclerView, snap: SnapHelper, startPosition: Int, velocity: Float): Int? {
        val position = fractionalPosition(recycler, snap)
        val count = recycler.adapter?.itemCount
        val start = if (startPosition == RecyclerView.NO_POSITION) position?.roundToInt() else startPosition
        return if (position == null || count == null || start == null) {
            null
        } else {
            target(start, position, velocity, minFling(recycler), count)
        }
    }

    fun nearestPosition(recycler: RecyclerView, snap: SnapHelper): Int {
        val layout = recycler.layoutManager
        val view = layout?.let { snap.findSnapView(it) }
        return if (layout == null || view == null) RecyclerView.NO_POSITION else layout.getPosition(view)
    }

    fun alongList(recycler: RecyclerView, velocityX: Int, velocityY: Int): Float =
        (if (recycler.layoutManager?.canScrollHorizontally() == true) velocityX else velocityY).toFloat()

    // Where the pages are: the position of the page nearest the middle, less
    // how far it has moved off its resting place.
    private fun fractionalPosition(recycler: RecyclerView, snap: SnapHelper): Float? {
        val layout = recycler.layoutManager
        val view = layout?.let { snap.findSnapView(it) }
        val horizontal = layout?.canScrollHorizontally() == true
        val size = if (horizontal) recycler.width else recycler.height
        return if (layout == null || view == null || size <= 0) {
            null
        } else {
            val moved = (if (horizontal) view.left else view.top).toFloat() / size
            val reversed = horizontal && recycler.layoutDirection == View.LAYOUT_DIRECTION_RTL
            layout.getPosition(view) + if (reversed) moved else -moved
        }
    }
}
