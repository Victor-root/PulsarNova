package com.supernova.launcher.ui

import android.graphics.Color
import androidx.core.graphics.ColorUtils

// The tones of a long-press menu made of bubbles, over what it opens on: a
// dark menu too close to it is a shade lighter, and the icon bar is a shade
// apart from the other bubbles.
object PopupTones {

    fun bubble(color: Int, behind: Int): Int {
        val under = ColorUtils.compositeColors(behind, Color.BLACK)
        val lost = ColorUtils.calculateLuminance(color) < DARK && contrast(color, under) < LEAST_CONTRAST
        return if (lost) tinted(color, Color.WHITE, LIFT_ALPHA) else color
    }

    fun bar(bubble: Int, behind: Int): Int {
        val tint = if (ColorUtils.calculateLuminance(bubble) < NEARLY_BLACK) Color.WHITE else Color.BLACK
        return bubble(tinted(bubble, tint, BAR_ALPHA), behind)
    }

    private fun tinted(color: Int, tint: Int, alpha: Int): Int {
        val opaque = ColorUtils.setAlphaComponent(color, OPAQUE)
        val mixed = ColorUtils.compositeColors(ColorUtils.setAlphaComponent(tint, alpha), opaque)
        return ColorUtils.setAlphaComponent(mixed, Color.alpha(color))
    }

    private fun contrast(one: Int, other: Int): Double {
        val (dark, light) = listOf(one, other).map(ColorUtils::calculateLuminance).sorted()
        return (light + FLARE) / (dark + FLARE)
    }

    private const val OPAQUE = 255
    private const val LIFT_ALPHA = 0x1F
    private const val BAR_ALPHA = 0x22

    // Relative luminances: a dark menu, and one whose bar is lighter than it.
    private const val DARK = 0.18
    private const val NEARLY_BLACK = 0.05
    private const val LEAST_CONTRAST = 1.35
    private const val FLARE = 0.05
}
