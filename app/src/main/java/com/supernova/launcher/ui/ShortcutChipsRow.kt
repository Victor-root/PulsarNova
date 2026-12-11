package com.supernova.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.supernova.launcher.R

// The drawer's row of the shortcuts used most: a chip each, an app's icon and
// the shortcut's name, scrolling sideways past the screen's width.
class ShortcutChipsRow(context: Context) : HorizontalScrollView(context) {

    class Chip(val label: String, val icon: Drawable?, val onTap: (View) -> Unit)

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
    fun bind(entries: List<Chip>, surface: Int, accent: Int, text: Int) {
        chips.removeAllViews()
        val fill = ColorUtils.blendARGB(surface, accent, FILL_MIX)
        entries.forEachIndexed { index, entry ->
            chips.addView(chip(entry, fill, text), LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(HEIGHT_DP)
            ).apply { if (index > 0) marginStart = dp(GAP_DP) })
        }
    }

    private fun chip(entry: Chip, fill: Int, text: Int): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(ICON_START_DP), 0, dp(TEXT_END_DP), 0)
        val plate = GradientDrawable().apply {
            cornerRadius = dp(HEIGHT_DP).toFloat()
            setColor(fill)
        }
        background = RippleDrawable(
            ColorStateList.valueOf(ColorUtils.setAlphaComponent(text, RIPPLE_ALPHA)), plate, plate
        )
        contentDescription = entry.label
        setOnClickListener { entry.onTap(it) }
        addView(
            ImageView(context).apply {
                val icon = entry.icon
                setImageDrawable(icon?.constantState?.newDrawable(resources)?.mutate() ?: icon)
            },
            LinearLayout.LayoutParams(dp(ICON_DP), dp(ICON_DP))
        )
        addView(
            TextView(context).apply {
                this.text = entry.label
                setTextColor(text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
                maxLines = 1
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(TEXT_START_DP) }
        )
    }

    private companion object {
        const val HEIGHT_DP = 36
        const val SIDE_DP = 8
        const val GAP_DP = 12
        const val ICON_DP = 22
        const val ICON_START_DP = 7
        const val TEXT_START_DP = 9
        const val TEXT_END_DP = 8
        const val TEXT_SP = 16f
        const val FILL_MIX = 0.15f
        const val RIPPLE_ALPHA = 0x33
    }
}
