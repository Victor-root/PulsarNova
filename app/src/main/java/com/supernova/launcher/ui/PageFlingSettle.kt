package com.supernova.launcher.ui

import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.Interpolator
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SnapHelper
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

// Home page flings settle in a time that shrinks with the fling's speed, as
// the classic launcher pager does (#188). ViewPager2's PagerSnapHelper settles
// every fling in about 300ms however fast it was, so a quick flick sat ~100ms
// behind; a slow release keeps that 300ms ceiling. A page let go of without a
// fling takes its own, longer time to come to rest. Both follow the curve
// measured on the reference launcher, a deceleration that ends gently. The page
// a release ends on follows the reference's rule too (PageRelease); the snap
// helper only tells where the pages are and how far each is.
internal object PageFlingSettle {
    fun attach(recycler: RecyclerView) {
        val snap = recycler.onFlingListener as? SnapHelper ?: return
        val settler = Settler(recycler, snap)
        recycler.onFlingListener = settler
        recycler.addOnScrollListener(settler.releaseListener)
    }

    private class Settler(
        private val recycler: RecyclerView,
        private val snap: SnapHelper
    ) : RecyclerView.OnFlingListener() {
        private var dragged = false
        private var handled = false
        private var startPosition = RecyclerView.NO_POSITION

        override fun onFling(velocityX: Int, velocityY: Int): Boolean {
            // Set first: the settle's own state change is reported from inside.
            handled = true
            handled = release(recycler, snap, startPosition, velocityX, velocityY)
            return handled
        }

        // The snap helper starts its own settle the moment a drag is let go of
        // without a fling, in the same callbacks; it is run again here over the
        // release's time, towards the page the release rule picks.
        val releaseListener = object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                when (newState) {
                    RecyclerView.SCROLL_STATE_DRAGGING -> {
                        dragged = true
                        handled = false
                        startPosition = PageRelease.nearestPosition(recyclerView, snap)
                    }
                    RecyclerView.SCROLL_STATE_SETTLING -> {
                        if (dragged && !handled) retime(recyclerView, snap, startPosition)
                        dragged = false
                    }
                    else -> if (dragged) recyclerView.post { dragged = false }
                }
            }
        }
    }

    // The target is read now, before the snap helper's own settle moves the
    // pages; the settle is run again once that has been set up.
    private fun retime(recycler: RecyclerView, snap: SnapHelper, startPosition: Int) {
        val target = PageRelease.target(recycler, snap, startPosition, 0f)
        if (target != null) {
            recycler.post {
                if (recycler.scrollState == RecyclerView.SCROLL_STATE_SETTLING) {
                    scrollTo(recycler, snap, target) { RELEASE_SETTLE_MS }
                }
            }
        }
    }

    // RecyclerView only calls this past its own minimum fling speed, well
    // under the speed a flick needs here to turn the page.
    private fun release(
        recycler: RecyclerView,
        snap: SnapHelper,
        startPosition: Int,
        velocityX: Int,
        velocityY: Int
    ): Boolean {
        val velocity = PageRelease.alongList(recycler, velocityX, velocityY)
        val target = PageRelease.target(recycler, snap, startPosition, velocity)
        val pageSize = if (recycler.layoutManager?.canScrollHorizontally() == true) recycler.width else recycler.height
        val density = recycler.resources.displayMetrics.density
        val flung = abs(velocity) >= PageRelease.minFling(recycler)
        return target != null && scrollTo(recycler, snap, target) {
            if (flung) durationMs(it, pageSize, abs(velocity), density) else RELEASE_SETTLE_MS
        }
    }

    private fun scrollTo(recycler: RecyclerView, snap: SnapHelper, target: Int, duration: (Int) -> Int): Boolean {
        val layout = recycler.layoutManager
        val distance = layout?.findViewByPosition(target)?.let { snap.calculateDistanceToFinalSnap(layout, it) }
        val left = distance?.let { if (layout.canScrollHorizontally()) it[0] else it[1] } ?: 0
        val ms = duration(abs(left))
        val moves = left != 0 && ms > 0
        distance?.takeIf { moves }?.let { recycler.smoothScrollBy(it[0], it[1], SettleOut, ms) }
        return distance != null && moves
    }

    // The classic pager's snap time: the remaining distance, weighted toward
    // half a page, over the fling's speed (never under a floor), times four;
    // capped at PagerSnapHelper's own ~300ms so no settle gets slower.
    fun durationMs(distancePx: Int, pageSizePx: Int, velocityPxPerS: Float, density: Float): Int {
        if (distancePx <= 0 || pageSizePx <= 0) return 0
        val half = pageSizePx / 2f
        val ratio = (distancePx / (2f * half)).coerceAtMost(1f)
        val weighted = half + half * distanceInfluence(ratio)
        val speed = velocityPxPerS.coerceAtLeast(MIN_SNAP_VELOCITY_DP * density)
        return (SNAP_FACTOR * (MS_PER_S * weighted / speed).roundToInt()).coerceAtMost(MAX_SETTLE_MS)
    }

    private fun distanceInfluence(ratio: Float): Float =
        sin((ratio - HALF) * INFLUENCE * Math.PI.toFloat() / 2f)

    // What the reference's pages come to rest by: the distance left falls as
    // (1 - t) to the power 3.
    private val SettleOut = DecelerateInterpolator(SETTLE_DECELERATION)

    val QuinticOut = Interpolator { t ->
        val u = t - 1f
        u * u * u * u * u + 1f
    }

    private const val MS_PER_S = 1000f
    private const val SNAP_FACTOR = 4
    private const val MIN_SNAP_VELOCITY_DP = 1500f
    private const val MAX_SETTLE_MS = 300
    private const val RELEASE_SETTLE_MS = 520
    private const val SETTLE_DECELERATION = 1.5f
    private const val HALF = 0.5f
    private const val INFLUENCE = 0.3f
}
