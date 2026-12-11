package com.supernova.launcher.data

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.get
import androidx.core.graphics.scale
import kotlin.math.abs
import kotlin.math.min

// Cheap dominant color: downsample to 8x8 and average the saturated pixels,
// falling back to every opaque pixel for grayscale icons. Dynamic badges and
// the Circle launch animation take their color from it.
object DominantColor {
    private const val SAMPLE = 8
    private const val OPAQUE_ALPHA = 128
    private const val MIN_SATURATION = 0.35f
    private const val MIN_VALUE = 0.15f
    private const val HSV = 3
    private const val VIVID_SAMPLE = 48
    private const val HUES = 360
    private const val HUE_SPREAD = 4

    fun of(bitmap: Bitmap?): Int? {
        bitmap ?: return null
        val sample = bitmap.scale(SAMPLE, SAMPLE)
        val all = Sum()
        val saturated = Sum()
        val hsv = FloatArray(HSV)
        for (y in 0 until SAMPLE) {
            for (x in 0 until SAMPLE) {
                val pixel = sample[x, y]
                if (Color.alpha(pixel) < OPAQUE_ALPHA) continue
                all.add(pixel)
                Color.colorToHSV(pixel, hsv)
                if (hsv[1] >= MIN_SATURATION && hsv[2] >= MIN_VALUE) saturated.add(pixel)
            }
        }
        sample.recycle()
        return saturated.average() ?: all.average()
    }

    // The Circle launch animation's color: the average of the saturated pixels
    // within a few degrees of the icon's dominant hue, hues weighted by their
    // saturation and value, so a blue mark on white gives its blue and not a
    // pale blend, and a tile shaded from one edge to the other its middle
    // shade. Null when nothing in the icon is saturated.
    fun vivid(bitmap: Bitmap?): Int? {
        val sample = bitmap?.scale(VIVID_SAMPLE, VIVID_SAMPLE, filter = false) ?: return null
        val hsv = FloatArray(HSV)
        val weights = FloatArray(HUES)
        val vivid = ArrayList<Pair<Int, Int>>()
        for (y in 0 until VIVID_SAMPLE) {
            for (x in 0 until VIVID_SAMPLE) {
                val pixel = sample[x, y]
                Color.colorToHSV(pixel, hsv)
                if (Color.alpha(pixel) >= OPAQUE_ALPHA && hsv[1] >= MIN_SATURATION && hsv[2] >= MIN_VALUE) {
                    val hue = hsv[0].toInt() % HUES
                    weights[hue] += hsv[1] * hsv[2]
                    vivid += hue to (pixel or OPAQUE_MASK)
                }
            }
        }
        sample.recycle()
        val dominant = weights.indices.maxByOrNull { weights[it] } ?: 0
        val near = Sum()
        vivid.filter { (hue, _) -> abs(hue - dominant).let { min(it, HUES - it) } <= HUE_SPREAD }
            .forEach { (_, pixel) -> near.add(pixel) }
        return near.average()
    }

    private const val OPAQUE_MASK = 0xFF000000.toInt()

    private class Sum {
        var r = 0L
        var g = 0L
        var b = 0L
        var count = 0

        fun add(pixel: Int) {
            r += Color.red(pixel)
            g += Color.green(pixel)
            b += Color.blue(pixel)
            count++
        }

        fun average(): Int? =
            if (count == 0) null else Color.rgb((r / count).toInt(), (g / count).toInt(), (b / count).toInt())
    }
}
