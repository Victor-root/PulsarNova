package com.supernova.launcher.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale

// What the background takes from the selected app: two colours from its
// banner (or icon) and a soft, blurred copy of it. Blurred by hand, small,
// as Android 11 TVs have no blur effect.
// [image] carries a transparent margin of [margin] of its content's size on
// every side, which the blur fades the edges into.
@Immutable
internal class TvArt(val light: Color, val deep: Color, val image: ImageBitmap?, val round: Boolean) {
    val marginX get() = TvArtMaker.MARGIN.toFloat() / if (round) TvArtMaker.ICON_SIZE else TvArtMaker.BANNER_W
    val marginY get() = TvArtMaker.MARGIN.toFloat() / if (round) TvArtMaker.ICON_SIZE else TvArtMaker.BANNER_H
}

internal object TvArtMaker {

    private const val SAMPLE = 24
    private const val HUES = 24
    private const val FULL_TURN = 360f
    private const val LIGHT_VALUE = 0.78f
    private const val DEEP_VALUE = 0.28f
    private const val MIN_SATURATION = 0.18f
    private const val MIN_VALUE = 0.15f
    const val BANNER_W = 96
    const val BANNER_H = 54
    const val ICON_SIZE = 64
    const val MARGIN = 8
    private const val RADIUS = 3
    private const val PASSES = 3
    private const val CHANNEL = 0xFF
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8
    private const val ALPHA_SHIFT = 24

    // The logo's colours, for the screens that are not about one app.
    val brand = TvArt(TvTheme.logoStart, TvTheme.logoEnd, null, false)
    private val neutral = TvArt(Color(0xFF6B5F63), Color(0xFF231C1E), null, false)

    fun of(app: TvApp): TvArt {
        val source = (app.banner ?: app.icon).asAndroidBitmap()
        val (light, deep) = colours(source) ?: (neutral.light to neutral.deep)
        val round = app.banner == null
        return TvArt(light, deep, blurred(source, round).asImageBitmap(), round)
    }

    // The hue most of the colourful pixels share, at two brightnesses.
    private fun colours(source: Bitmap): Pair<Color, Color>? {
        val small = source.scale(SAMPLE, SAMPLE)
        val weights = FloatArray(HUES)
        val saturation = FloatArray(HUES)
        val hsv = FloatArray(3)
        for (y in 0 until SAMPLE) for (x in 0 until SAMPLE) {
            val pixel = small.getPixel(x, y)
            if ((pixel ushr ALPHA_SHIFT) < CHANNEL / 2) continue
            android.graphics.Color.colorToHSV(pixel, hsv)
            if (hsv[1] < MIN_SATURATION || hsv[2] < MIN_VALUE) continue
            val bucket = (hsv[0] / FULL_TURN * HUES).toInt().coerceIn(0, HUES - 1)
            val weight = hsv[1] * hsv[2]
            weights[bucket] += weight
            saturation[bucket] += hsv[1] * weight
        }
        if (small !== source) small.recycle()
        val best = weights.indices.maxBy { weights[it] }
        if (weights[best] == 0f) return null
        val hue = (best + 0.5f) * FULL_TURN / HUES
        val sat = saturation[best] / weights[best]
        return hsv(hue, sat, LIGHT_VALUE) to hsv(hue, sat, DEEP_VALUE)
    }

    private fun hsv(h: Float, s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))

    private fun blurred(source: Bitmap, round: Boolean): Bitmap {
        val cw = if (round) ICON_SIZE else BANNER_W
        val ch = if (round) ICON_SIZE else BANNER_H
        val w = cw + 2 * MARGIN
        val h = ch + 2 * MARGIN
        val small = createBitmap(w, h)
        val canvas = Canvas(small)
        canvas.translate(MARGIN.toFloat(), MARGIN.toFloat())
        if (round) {
            canvas.clipPath(Path().apply { addCircle(cw / 2f, ch / 2f, cw / 2f, Path.Direction.CW) })
        }
        canvas.drawBitmap(source, null, android.graphics.Rect(0, 0, cw, ch), Paint(Paint.FILTER_BITMAP_FLAG))
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        repeat(PASSES) { boxBlur(pixels, w, h) }
        small.setPixels(pixels, 0, w, 0, 0, w, h)
        return small
    }

    // One horizontal and one vertical running-average pass.
    private fun boxBlur(pixels: IntArray, w: Int, h: Int) {
        val out = IntArray(pixels.size)
        pass(pixels, out, w, h, horizontal = true)
        pass(out, pixels, w, h, horizontal = false)
    }

    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val length = if (horizontal) w else h
        val span = 2 * RADIUS + 1
        for (line in 0 until lines) {
            val sums = IntArray(4)
            fun at(i: Int): Int {
                val c = i.coerceIn(0, length - 1)
                return if (horizontal) src[line * w + c] else src[c * w + line]
            }
            fun add(pixel: Int, sign: Int) {
                sums[0] += sign * (pixel ushr ALPHA_SHIFT and CHANNEL)
                sums[1] += sign * (pixel ushr RED_SHIFT and CHANNEL)
                sums[2] += sign * (pixel ushr GREEN_SHIFT and CHANNEL)
                sums[3] += sign * (pixel and CHANNEL)
            }
            for (i in -RADIUS..RADIUS) add(at(i), 1)
            for (i in 0 until length) {
                val value = (sums[0] / span shl ALPHA_SHIFT) or (sums[1] / span shl RED_SHIFT) or
                    (sums[2] / span shl GREEN_SHIFT) or (sums[3] / span)
                if (horizontal) dst[line * w + i] = value else dst[i * w + line] = value
                add(at(i + RADIUS + 1), 1)
                add(at(i - RADIUS), -1)
            }
        }
    }
}
