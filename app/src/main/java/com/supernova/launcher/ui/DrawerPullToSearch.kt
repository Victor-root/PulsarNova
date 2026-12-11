package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ImageView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

// Pull to search, as the reference does it: with the list at its top, a drag
// that starts in the lower third of the screen and goes down opens the search
// window when it is let go after a pull of 107dp. A round mark comes down from
// the top of the screen with the pull, slowing as it goes.
class DrawerPullToSearch(
    private val host: ViewGroup,
    private val enabled: () -> Boolean,
    private val mark: () -> Drawable,
    private val onFire: () -> Unit
) {
    private val context: Context get() = host.context
    private val density = context.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    private val bubble: ImageView by lazy {
        ImageView(context).apply {
            val size = (BUBBLE_DP * density).toInt()
            val pad = (BUBBLE_PAD_DP * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(BUBBLE_COLOR)
            }
            elevation = BUBBLE_ELEVATION_DP * density
            visibility = View.GONE
            host.addView(
                this,
                CoordinatorLayout.LayoutParams(size, size).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }
            )
        }
    }

    // Built per list: the paged style's pages are their own RecyclerViews.
    fun newListener(): RecyclerView.OnItemTouchListener = object : RecyclerView.OnItemTouchListener {
        private var downX = 0f
        private var downY = 0f
        private var inZone = false
        private var pulling = false

        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    inZone = e.rawY >= rv.rootView.height * ZONE_TOP
                    pulling = false
                }
                MotionEvent.ACTION_MOVE -> if (!pulling && ready(rv)) {
                    val dy = e.rawY - downY
                    if (dy > slop && dy > abs(e.rawX - downX)) {
                        pulling = true
                        rv.parent?.requestDisallowInterceptTouchEvent(true)
                        show(rv, dy)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> finish(e.rawY - downY, e.actionMasked)
            }
            return pulling
        }

        override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> show(rv, e.rawY - downY)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> finish(e.rawY - downY, e.actionMasked)
            }
        }

        override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) = Unit

        private fun ready(rv: RecyclerView) = enabled() && inZone && !rv.canScrollVertically(-1)

        private fun finish(pull: Float, action: Int) {
            val fire = pulling && action == MotionEvent.ACTION_UP && pull > FIRE_DP * density
            pulling = false
            bubble.visibility = View.GONE
            if (fire) onFire()
        }
    }

    private fun show(rv: RecyclerView, pull: Float) {
        bubble.setImageDrawable(mark())
        val center = centerDp(pull / density) * density
        bubble.translationY = center - bubble.layoutParams.height / 2f
        bubble.visibility = View.VISIBLE
        rv.parent?.requestDisallowInterceptTouchEvent(true)
    }

    // Where the mark's centre is for a pull, as measured: out of sight above
    // the screen at first, then coming down and slowing.
    private fun centerDp(pullDp: Float): Float {
        val last = PULL_DP.lastIndex
        if (pullDp >= PULL_DP[last]) return CENTER_DP[last]
        val i = PULL_DP.indexOfLast { it <= pullDp }.coerceAtLeast(0)
        val t = ((pullDp - PULL_DP[i]) / (PULL_DP[i + 1] - PULL_DP[i])).coerceIn(0f, 1f)
        return CENTER_DP[i] + (CENTER_DP[i + 1] - CENTER_DP[i]) * t
    }

    private companion object {
        const val ZONE_TOP = 2f / 3f
        const val FIRE_DP = 107f
        const val BUBBLE_DP = 48f
        const val BUBBLE_PAD_DP = 7f
        const val BUBBLE_ELEVATION_DP = 24f
        val BUBBLE_COLOR = Color.rgb(0x27, 0x27, 0x27)
        val PULL_DP = floatArrayOf(33f, 67f, 110f, 200f)
        val CENTER_DP = floatArrayOf(-26f, 81f, 124f, 169f)
    }
}
