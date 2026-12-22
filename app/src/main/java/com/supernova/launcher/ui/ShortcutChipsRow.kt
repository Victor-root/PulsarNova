package com.supernova.launcher.ui

import android.content.Context
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.supernova.launcher.R

// The drawer's row of the shortcuts used most: a chip each, an app's icon and
// the shortcut's name, scrolling sideways past the screen's width.
class ShortcutChipsRow(context: Context) : HorizontalScrollView(context) {

    private val chips = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(SIDE_DP), 0, dp(SIDE_DP), 0)
    }

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        clipToPadding = false
        setPadding(0, 0, 0, resources.getDimensionPixelSize(R.dimen.drawer_chips_gap))
        addView(chips)
    }

    // The fill is the drawer's accent mixed into its own colour; text and
    // icon plates follow the drawer's text.
    fun bind(entries: List<ShortcutChip>, surface: Int, accent: Int, text: Int) {
        chips.removeAllViews()
        val fill = ShortcutChip.fill(surface, accent)
        entries.forEachIndexed { index, entry ->
            val chip = ShortcutChip.view(context, entry, fill, text)
            if (index > 0) (chip.layoutParams as LinearLayout.LayoutParams).marginStart = dp(ShortcutChip.GAP_DP)
            chips.addView(chip)
        }
    }

    private companion object {
        const val SIDE_DP = 8
    }
}
