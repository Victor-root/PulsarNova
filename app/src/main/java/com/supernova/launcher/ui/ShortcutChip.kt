package com.supernova.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils

// An app or a shortcut to open, as a chip: its icon and its name. The
// drawer's row, the feed's rows and a card's actions are made of them.
class ShortcutChip(val label: String, val icon: Drawable?, val onTap: (View) -> Unit) {

    companion object {
        // Between two chips.
        const val GAP_DP = 12

        private const val HEIGHT_DP = 36
        private const val ICON_DP = 22
        private const val ICON_START_DP = 7
        private const val TEXT_START_DP = 9
        private const val TEXT_END_DP = 8
        private const val TEXT_SP = 16f
        private const val FILL_MIX = 0.15f
        private const val RIPPLE_ALPHA = 0x33
        private const val OPAQUE = 255

        // The accent mixed into the colour the chip lies on.
        fun fill(surface: Int, accent: Int): Int = ColorUtils.blendARGB(surface, accent, FILL_MIX)

        // The same over a colour that is not known: the wallpaper.
        fun veil(accent: Int): Int = ColorUtils.setAlphaComponent(accent, (FILL_MIX * OPAQUE).toInt())

        fun view(context: Context, entry: ShortcutChip, fill: Int, text: Int): View = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(ICON_START_DP), 0, context.dp(TEXT_END_DP), 0)
            val plate = GradientDrawable().apply {
                cornerRadius = context.dp(HEIGHT_DP).toFloat()
                setColor(fill)
            }
            background = RippleDrawable(
                ColorStateList.valueOf(ColorUtils.setAlphaComponent(text, RIPPLE_ALPHA)), plate, plate
            )
            contentDescription = entry.label
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, context.dp(HEIGHT_DP))
            setOnClickListener { entry.onTap(it) }
            addView(
                ImageView(context).apply {
                    val icon = entry.icon
                    setImageDrawable(icon?.constantState?.newDrawable(resources)?.mutate() ?: icon)
                },
                LinearLayout.LayoutParams(context.dp(ICON_DP), context.dp(ICON_DP))
            )
            addView(
                TextView(context).apply {
                    this.text = entry.label
                    setTextColor(text)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                },
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = context.dp(TEXT_START_DP) }
            )
        }
    }
}
