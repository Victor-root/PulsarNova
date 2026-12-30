package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import com.supernova.launcher.databinding.ActivityLauncherBinding

// Edit mode's Wallpapers, Themes and Settings: in a row between the page and
// the Widgets sheet or, on a phone on its side, in a column beside the page.
internal object EditChips {

    // Over the sheet, which starts at `sheetTop`. Returns where the page has to
    // end.
    @SuppressLint("RtlHardcoded") // A side of the screen, whatever the language.
    fun place(binding: ActivityLauncherBinding, chips: LinearLayout, sheetTop: Int, leftInset: Int): Int {
        val context = chips.context
        val upright = binding.dockBar.orientation == LinearLayout.VERTICAL
        chips.orientation = if (upright) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        val pad = context.dp(if (upright) PAD_UPRIGHT_DP else PAD_DP)
        chips.children.forEach { it.setPadding(pad, pad, pad, pad) }
        chips.measure(
            View.MeasureSpec.makeMeasureSpec(binding.root.width, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val room = sheetTop - binding.workspacePager.top - chips.measuredHeight
        val gap = if (upright) (room / 2).coerceAtLeast(0) else context.dp(GAP_DP)
        chips.updateLayoutParams<FrameLayout.LayoutParams> {
            bottomMargin = binding.root.height - sheetTop + gap
            // Half clear of a camera there: the page starts further in.
            leftMargin = if (upright) leftInset / 2 else 0
            gravity = Gravity.BOTTOM or if (upright) Gravity.LEFT else Gravity.CENTER_HORIZONTAL
        }
        return if (upright) sheetTop else sheetTop - gap - chips.measuredHeight
    }

    // The page before this one would run under a column of chips: the pager,
    // drawn at `scale`, is cut where they end.
    fun pagerClip(pager: View, chips: LinearLayout, scale: Float): Rect? {
        if (chips.orientation == LinearLayout.HORIZONTAL) return null
        val end = (chips.layoutParams as FrameLayout.LayoutParams).leftMargin + chips.measuredWidth
        val start = pager.pivotX + (end - pager.left - pager.pivotX) / scale
        return Rect(start.toInt(), 0, pager.width * 2, pager.height)
    }

    // The chips' room above the sheet.
    private const val GAP_DP = 32
    private const val PAD_DP = 8
    private const val PAD_UPRIGHT_DP = 3
}
