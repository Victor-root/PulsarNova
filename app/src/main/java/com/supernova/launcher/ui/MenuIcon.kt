package com.supernova.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.DrawableRes

// The icon that starts a menu row, in the long-press menus
// (SupernovaPopupMenu) and the action menus (ChoiceMenu.showActions) alike:
// every row centres its icon on one line and starts its label on another,
// whatever the icon's size.
sealed interface MenuIcon {

    // Where the icon's middle is, from the menu's edge.
    val centerDp: Int

    // One of the launcher's own, outlined, in the menu's text colour and
    // quieter than the label it stands by (ALPHA), unless it is solid.
    class Glyph(@DrawableRes val res: Int, val sizeDp: Int = GLYPH_DP, val solid: Boolean = false) : MenuIcon {
        override val centerDp = CENTER_DP
    }

    // An app's or a shortcut's own icon, as the app draws it.
    class Art(val drawable: Drawable) : MenuIcon {
        override val centerDp = ART_CENTER_DP
    }

    companion object {
        private const val ALPHA = 0.5f

        const val GLYPH_DP = 24
        private const val ART_DP = 32
        private const val ART_CENTER_DP = 26

        // From the menu's edge. The end padding matches the space before
        // a glyph, so a row is as clear on both sides.
        private const val CENTER_DP = 28
        private const val LABEL_START_DP = 52
        const val ROW_END_DP = CENTER_DP - GLYPH_DP / 2

        fun view(context: Context, icon: MenuIcon, tint: Int): ImageView = ImageView(context).apply {
            val size = when (icon) {
                is Glyph -> {
                    setImageResource(icon.res)
                    imageTintList = ColorStateList.valueOf(tint)
                    alpha = if (icon.solid) 1f else ALPHA
                    context.dp(icon.sizeDp)
                }
                is Art -> {
                    setImageDrawable(icon.drawable)
                    context.dp(ART_DP)
                }
            }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = context.dp(LABEL_START_DP - icon.centerDp) - size / 2
            }
        }

        // A row's start padding, which puts its icon (from view) on the line.
        fun rowStart(icon: MenuIcon, view: ImageView): Int =
            view.context.dp(icon.centerDp) - view.layoutParams.width / 2
    }
}
