package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.updateLayoutParams
import com.supernova.launcher.databinding.ActivityLauncherBinding
import kotlin.math.roundToInt

// The home screen of a phone on its side: the dock is a column along the edge
// the phone's bottom is at, the search bar a column beside it (or along the
// other edge, for a top one), and the grid has the window's height to itself.
// Distances are from the dock's edge ("near") or the one facing it ("far"), in
// pixels, as measured on the reference.
@SuppressLint("RtlHardcoded") // A side of the screen, whatever the language.
internal object SideChrome {

    class Spec(
        val density: Float,
        val nearInset: Int,
        val farInset: Int,
        // Null with no dock: its band in portrait, over the navigation bar.
        val dockBand: Int?,
        val dockOverlay: Boolean,
        val slot: BottomChrome.BarSlot?
    ) {
        // A bar outside the dock's column, or alone at that edge.
        val under get() = slot == BottomChrome.BarSlot.BELOW_DOCK || slot == BottomChrome.BarSlot.BOTTOM
        val topBar get() = slot == BottomChrome.BarSlot.TOP
    }

    class Result(
        val dockNear: Int,
        val dockWidth: Int,
        // The dock's background, under a bar beside it too.
        val plateWidth: Int,
        // On the far side for a top bar.
        val barMargin: Int,
        val gridNear: Int,
        val gridFar: Int
    )

    fun layout(s: Spec): Result {
        fun dp(value: Float) = (value * s.density).roundToInt()
        val floor = maxOf(s.nearInset, dp(NAV_DP))
        val dockWidth = s.dockBand?.let { floor + it + dp(DOCK_EXTRA_DP) } ?: 0
        val barBand = dp(BottomChrome.BAR_BAND_DP.toFloat())
        val centred = (barBand - dp(BottomChrome.SEARCH_BAR_HEIGHT_DP.toFloat())) / 2
        val reserves = s.dockBand != null && !s.dockOverlay
        val bars = if (s.slot == null || s.topBar) 0 else barBand
        return Result(
            dockNear = if (s.under) barBand else 0,
            dockWidth = dockWidth,
            plateWidth = dockWidth + bars,
            barMargin = centred + when {
                s.topBar -> s.farInset
                s.under -> dp(BAR_UNDER_DP)
                else -> dockWidth
            },
            gridNear = (if (reserves) dockWidth else floor) + bars,
            gridFar = s.farInset + dp((if (reserves) NAV_DP else 0f) + if (s.topBar) TOP_BAR_DP else 0f)
        )
    }

    class Placement(val chrome: Result, val insets: Rect, val dockAtRight: Boolean, val topBar: Boolean)

    // Gives the home screen's views the column layout; leave() takes it back.
    fun place(binding: ActivityLauncherBinding, at: Placement) {
        val density = binding.root.resources.displayMetrics.density
        fun dp(value: Float) = (value * density).roundToInt()
        val chrome = at.chrome
        val near = if (at.dockAtRight) Gravity.RIGHT else Gravity.LEFT
        binding.dockBar.run {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            // Its icons stand a little further in than the column's middle.
            val shift = dp(DOCK_SHIFT_DP) * 2
            setPadding(if (at.dockAtRight) 0 else shift, 0, if (at.dockAtRight) shift else 0, 0)
        }
        column(binding.dockBar, near, chrome.dockWidth, chrome.dockNear, at.insets)
        column(binding.dockPlate, near, chrome.plateWidth, 0, Rect())
        val barGravity = if (at.topBar) Gravity.LEFT + Gravity.RIGHT - near else near
        val barInsets = Rect(0, at.insets.top + dp(BAR_END_DP), 0, at.insets.bottom + dp(BAR_END_DP))
        for (bar in listOf(binding.desktopSearchBar, binding.desktopSearchWidget)) {
            column(bar, barGravity, dp(BottomChrome.SEARCH_BAR_HEIGHT_DP.toFloat()), chrome.barMargin, barInsets)
        }
        binding.workspacePager.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = at.insets.top
            bottomMargin = at.insets.bottom
            leftMargin = if (at.dockAtRight) chrome.gridFar else chrome.gridNear
            rightMargin = if (at.dockAtRight) chrome.gridNear else chrome.gridFar
        }
        binding.pageIndicator.visibility = View.GONE
        binding.dockSwipeIndicator.visibility = View.GONE
    }

    fun leave(binding: ActivityLauncherBinding) {
        binding.dockBar.orientation = LinearLayout.HORIZONTAL
        binding.dockBar.gravity = Gravity.CENTER_VERTICAL
        binding.desktopSearchBar.updateLayoutParams {
            height = (BottomChrome.SEARCH_BAR_HEIGHT_DP * binding.root.resources.displayMetrics.density).toInt()
        }
        binding.pageIndicator.visibility = View.VISIBLE
    }

    private fun column(view: View, side: Int, columnWidth: Int, margin: Int, insets: Rect) {
        view.updateLayoutParams<CoordinatorLayout.LayoutParams> {
            width = columnWidth
            height = ViewGroup.LayoutParams.MATCH_PARENT
            gravity = Gravity.TOP or side
            setMargins(
                if (side == Gravity.LEFT) margin else 0, insets.top,
                if (side == Gravity.RIGHT) margin else 0, insets.bottom
            )
        }
    }

    // The navigation bar's room, kept at both ends of the long side.
    private const val NAV_DP = 24f

    // What the dock's column has over its band in portrait.
    private const val DOCK_EXTRA_DP = 17f
    private const val DOCK_SHIFT_DP = 4.2f
    private const val BAR_UNDER_DP = 16f
    private const val BAR_END_DP = 1.7f

    // What a top bar takes from the grid.
    private const val TOP_BAR_DP = 56f
}
