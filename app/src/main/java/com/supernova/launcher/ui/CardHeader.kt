package com.supernova.launcher.ui

import android.content.res.ColorStateList
import android.graphics.PointF
import androidx.annotation.DrawableRes
import com.supernova.launcher.databinding.ViewCardHeaderBinding

// The header every feed card has: a mark, a name, a menu button.
object CardHeader {

    // onMenu gets the middle of the button, in window coordinates.
    fun fill(
        header: ViewCardHeaderBinding,
        title: CharSequence,
        @DrawableRes mark: Int,
        color: Int,
        onMenu: (PointF) -> Unit
    ) {
        val tint = ColorStateList.valueOf(color)
        header.cardTitle.text = title
        header.cardTitle.setTextColor(color)
        header.cardMark.setImageResource(mark)
        header.cardMark.imageTintList = tint
        header.cardMenu.imageTintList = tint
        header.cardMenu.setOnClickListener { button ->
            val at = IntArray(2).also(button::getLocationInWindow)
            onMenu(PointF(at[0] + button.width / 2f, at[1] + button.height / 2f))
        }
    }
}
