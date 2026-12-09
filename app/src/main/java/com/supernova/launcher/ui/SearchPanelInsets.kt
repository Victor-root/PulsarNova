package com.supernova.launcher.ui

import android.view.View
import android.view.ViewGroup
import androidx.core.view.WindowInsetsCompat
import com.supernova.launcher.databinding.ViewSearchOverlayBinding

// The search overlay's room: the window is adjustNothing and edge-to-edge, so
// the panel pads itself out of the system bars. The keyboard overlaps the
// panel, but the results pad past it: a list that nearly fits can't be
// dragged, so the drag that drops the keyboard never came and its last rows
// stayed under it (#284). The window card hangs a little under the status
// bar and is sized by its list: the list is capped where the keyboard (or the
// card's own bottom gap) begins, so a short list leaves a short card (#456).
object SearchPanelInsets {

    fun apply(ui: ViewSearchOverlayBinding, view: View, insets: WindowInsetsCompat, windowMode: Boolean) {
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        // The panel keeps its surface out to the window edges; the field
        // and the results sit in a centred column on a wide screen.
        val gutter = WideScreen.gutterPx(
            view.context, view.resources.displayMetrics.widthPixels - bars.left - bars.right
        )
        val density = view.resources.displayMetrics.density
        val imeHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
        if (windowMode) {
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top + (WINDOW_TOP_GAP_DP * density).toInt()
            (view.layoutParams as? ViewGroup.MarginLayoutParams)?.takeIf { it.topMargin != top }?.let {
                it.topMargin = top
                view.layoutParams = it
            }
            view.setPadding(bars.left + gutter, 0, bars.right + gutter, 0)
            val reserve = maxOf(
                (WINDOW_BOTTOM_DP * density).toInt(),
                imeHeight + (WINDOW_IME_GAP_DP * density).toInt()
            )
            val pill = (SearchHeaderStyle.WINDOW_BAR_DP * density).toInt()
            val screen = (view.parent as? View)?.height?.takeIf { it > 0 }
                ?: view.resources.displayMetrics.heightPixels
            ui.searchResults.maxHeight = (screen - top - pill - reserve).coerceAtLeast(0)
            // The last row's own spacing already sits under it; the card
            // ends a step below, near its side margins.
            ui.searchResults.setPadding(0, 0, 0, (WINDOW_FOOT_DP * density).toInt())
            return
        }
        // Navigation buttons (tappableElement; 0 for a gesture handle)
        // get a strip of the panel to themselves, so results never
        // scroll behind them (#324); a handle has the results run under it.
        val nav = bars.bottom
        val buttons = insets.getInsets(WindowInsetsCompat.Type.tappableElement()).bottom.coerceIn(0, nav)
        view.setPadding(bars.left + gutter, bars.top, bars.right + gutter, buttons)
        val covered = (maxOf(nav, imeHeight) - buttons).coerceAtLeast(0)
        ui.searchResults.maxHeight = BoundedRecyclerView.NO_CAP
        ui.searchResults.setPadding(0, 0, 0, (RESULTS_FOOT_DP * density).toInt() + covered)
    }

    private const val WINDOW_BOTTOM_DP = 160f
    private const val WINDOW_IME_GAP_DP = 8f
    private const val WINDOW_FOOT_DP = 8f
    private const val WINDOW_TOP_GAP_DP = 9f
    private const val RESULTS_FOOT_DP = 24f
}
