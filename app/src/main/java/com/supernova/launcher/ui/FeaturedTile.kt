package com.supernova.launcher.ui

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.content.res.AppCompatResources
import com.supernova.launcher.R

// What a card features, large. An app: its icon, then its name. A shortcut:
// its name, then its icon at the other end.
object FeaturedTile {

    fun view(context: Context, entry: ShortcutChip, iconFirst: Boolean, textColor: Int): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            foreground = AppCompatResources.getDrawable(context, R.drawable.focus_icon)
            // The icon's shadow falls below it, past the tile.
            clipChildren = false
            contentDescription = entry.label
            setOnClickListener { entry.onTap(it) }
            val side = context.dp(SIDE_DP)
            setPadding(side, 0, side, 0)
            val art = ImageView(context).apply {
                PressScale.attach(this)
                setImageDrawable(entry.icon)
                val inset = if (iconFirst) context.dp(INSET_DP) else 0
                setPadding(inset, inset, inset, inset)
            }
            val label = FadingTextView(context).apply {
                text = entry.label
                setTextColor(textColor)
                textSize = TEXT_SP
                maxLines = 1
            }
            val size = context.dp(BOX_DP)
            val artParams = LinearLayout.LayoutParams(size, size)
            val labelParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            if (iconFirst) {
                addView(art, artParams)
                addView(label, labelParams.apply { marginStart = side })
            } else {
                addView(label, labelParams.apply { marginEnd = side })
                addView(art, artParams)
            }
        }

    // As measured on the reference.
    private const val SIDE_DP = 16
    private const val BOX_DP = 72
    private const val INSET_DP = 3
    private const val TEXT_SP = 24f
}
