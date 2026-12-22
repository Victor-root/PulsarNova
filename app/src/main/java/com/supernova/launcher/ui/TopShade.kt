package com.supernova.launcher.ui

import android.graphics.drawable.GradientDrawable
import androidx.core.graphics.ColorUtils
import kotlin.math.pow
import kotlin.math.roundToInt

// The shade behind the status bar, as measured on the reference: a dark grey
// from the screen's top edge, fading faster at first than at its end.
object TopShade {
    const val HEIGHT_DP = 100

    private const val COLOR = 0xFF202020.toInt()
    private const val STRENGTH = 0.387f
    private const val EASE = 1.8f
    private const val STEPS = 10
    private const val OPAQUE = 255

    fun drawable() = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        IntArray(STEPS + 1) { step ->
            val left = 1f - step / STEPS.toFloat()
            ColorUtils.setAlphaComponent(COLOR, (STRENGTH * left.pow(EASE) * OPAQUE).roundToInt())
        }
    )
}
