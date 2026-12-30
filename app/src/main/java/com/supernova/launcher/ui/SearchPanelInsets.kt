package com.supernova.launcher.ui

import android.view.View
import android.view.ViewGroup
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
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
            ui.searchResults.maxHeight = listCap(ui, view, top, imeHeight)
            // The card ends with its last row.
            ui.searchResults.setPadding(0, 0, 0, 0)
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

    // What the window's list may take between the field, or the tabs, and the
    // keyboard or the card's own bottom gap.
    private fun listCap(ui: ViewSearchOverlayBinding, view: View, top: Int, imeHeight: Int): Int {
        val metrics = view.resources.displayMetrics
        val pill = (SearchHeaderStyle.WINDOW_BAR_DP * metrics.density).toInt()
        val screen = (view.parent as? View)?.height?.takeIf { it > 0 } ?: metrics.heightPixels
        // A screen on its side is too low to leave as much under the card.
        val foot = if (screen < metrics.widthPixels) WINDOW_BOTTOM_LOW_DP else WINDOW_BOTTOM_DP
        val reserve = maxOf((foot * metrics.density).toInt(), imeHeight + (WINDOW_IME_GAP_DP * metrics.density).toInt())
        return (screen - top - pill - tabsPx(ui) - reserve).coerceAtLeast(0)
    }

    private fun tabsPx(ui: ViewSearchOverlayBinding): Int {
        val room = ui.searchTabs.layoutParams as ViewGroup.MarginLayoutParams
        return if (ui.searchTabs.isVisible) room.height + room.topMargin else 0
    }

    private const val WINDOW_BOTTOM_DP = 160f
    private const val WINDOW_BOTTOM_LOW_DP = 32f
    private const val WINDOW_IME_GAP_DP = 8f
    private const val WINDOW_TOP_GAP_DP = 9f
    private const val RESULTS_FOOT_DP = 24f
}
