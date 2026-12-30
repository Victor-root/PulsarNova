package com.supernova.launcher.ui

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.TextViewCompat
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.theme.PaletteRole
import com.supernova.launcher.ui.theme.PaletteTone
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.ThemeEngine

// The button that pauses work apps, floating over the end of the Work tab's
// list.
internal class WorkPauseButton(private val view: TextView) {

    // What the list keeps under its last row for it.
    val roomPx: Int
        get() = if (view.isVisible) view.context.dp(HEIGHT_DP + 2 * MARGIN_DP) else 0

    // Shown or not; true when that changed.
    fun show(shown: Boolean): Boolean {
        val wanted = if (shown) View.VISIBLE else View.GONE
        if (view.visibility == wanted) return false
        view.visibility = wanted
        return true
    }

    fun place(listInset: Int) {
        view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = view.context.dp(MARGIN_DP) + listInset
        }
    }

    // Its colours, and those of `turnOn`, which stands in for the apps while
    // they are paused.
    fun style(prefs: LauncherPrefs, turnOn: TextView) {
        val context = view.context
        val night = ThemeEngine.isNight(context, prefs)
        val radius = context.dp(HEIGHT_DP) / 2f
        val plate = Styles.toned(context, prefs, if (night) NIGHT else DAY)
        val ink = Styles.toned(context, prefs, if (night) NIGHT_INK else DAY_INK)
        view.background = GradientDrawable().apply {
            cornerRadius = radius
            setColor(plate)
        }
        view.foreground = PressScale.ripple(ink, radius)
        view.setTextColor(ink)
        TextViewCompat.setCompoundDrawableTintList(view, ColorStateList.valueOf(ink))
        turnOn.backgroundTintList = ColorStateList.valueOf(plate)
        turnOn.setTextColor(ink)
    }

    private companion object {
        const val HEIGHT_DP = 56
        const val MARGIN_DP = 16
        val DAY = PaletteTone(PaletteRole.PRIMARY, tone = 90)
        val NIGHT = PaletteTone(PaletteRole.PRIMARY, tone = 30)
        val DAY_INK = PaletteTone(PaletteRole.NEUTRAL, tone = 30)
        val NIGHT_INK = PaletteTone(PaletteRole.PRIMARY, tone = 90)
    }
}
