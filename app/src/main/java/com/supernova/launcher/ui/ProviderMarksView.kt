package com.supernova.launcher.ui

import android.content.Context
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout

// The "Search with" row: the providers' marks at a fixed distance from each
// other, scrolling when they are more than the row holds.
class ProviderMarksView(context: Context) : HorizontalScrollView(context) {

    private val row = LinearLayout(context)

    init {
        isHorizontalScrollBarEnabled = false
        clipToPadding = false
        val side = context.dp(SIDE_DP)
        setPadding(side, 0, side, 0)
        addView(row)
    }

    fun bind(marks: List<FrequentAppsRowView.Entry>) {
        row.removeAllViews()
        val slot = context.dp(SLOT_DP)
        val pad = (slot - context.dp(SearchMarks.MARK_DP)) / 2
        marks.forEach { mark ->
            val button = ImageView(context).apply {
                setPadding(pad, pad, pad, pad)
                setImageDrawable(mark.icon)
                contentDescription = mark.label
                background = PressScale.borderlessRipple(context)
                PressScale.attach(this)
                setOnClickListener { mark.onTap(it) }
            }
            row.addView(button, LinearLayout.LayoutParams(slot, slot))
        }
    }

    private companion object {
        const val SIDE_DP = 8
        const val SLOT_DP = 56
    }
}
