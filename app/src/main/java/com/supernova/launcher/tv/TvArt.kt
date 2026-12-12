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
import androidx.core.graphics.get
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
    private const val NEUTRAL_LIGHT = 0xFF6B5F63
    private const val NEUTRAL_DEEP = 0xFF231C1E
    private val neutral = TvArt(Color(NEUTRAL_LIGHT), Color(NEUTRAL_DEEP), null, false)
    // Pixels at least half opaque count; a hue is read at its bucket's middle.
    private const val OPAQUE_ENOUGH = 0x80
    private const val BUCKET_MIDDLE = 0.5f
    private const val HSV_SIZE = 3

    fun of(app: TvApp): TvArt = of(app.banner ?: app.icon, round = app.banner == null)

    // A program's poster, cut to the banner's shape.
    fun of(image: ImageBitmap, round: Boolean = false): TvArt {
        val source = image.asAndroidBitmap()
        val (light, deep) = colours(source) ?: (neutral.light to neutral.deep)
        return TvArt(light, deep, blurred(source, round).asImageBitmap(), round)
    }

    // The hue most of the colourful pixels share, at two brightnesses.
    private fun colours(source: Bitmap): Pair<Color, Color>? {
        val small = source.scale(SAMPLE, SAMPLE)
        val weights = FloatArray(HUES)
        val saturation = FloatArray(HUES)
        val hsv = FloatArray(HSV_SIZE)
        for (y in 0 until SAMPLE) for (x in 0 until SAMPLE) {
            if (!colourful(small[x, y], hsv)) continue
            val bucket = (hsv[0] / FULL_TURN * HUES).toInt().coerceIn(0, HUES - 1)
            val weight = hsv[1] * hsv[2]
            weights[bucket] += weight
            saturation[bucket] += hsv[1] * weight
        }
        if (small !== source) small.recycle()
        val best = weights.indices.maxBy { weights[it] }
        if (weights[best] == 0f) return null
        val hue = (best + BUCKET_MIDDLE) * FULL_TURN / HUES
        val sat = saturation[best] / weights[best]
        return hsv(hue, sat, LIGHT_VALUE) to hsv(hue, sat, DEEP_VALUE)
    }

    // Opaque enough, not grey and not black; its HSV left in [hsv].
    private fun colourful(pixel: Int, hsv: FloatArray): Boolean {
        if ((pixel ushr ALPHA_SHIFT) < OPAQUE_ENOUGH) return false
        android.graphics.Color.colorToHSV(pixel, hsv)
        return hsv[1] >= MIN_SATURATION && hsv[2] >= MIN_VALUE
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
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, centreCrop(source, cw, ch), android.graphics.Rect(0, 0, cw, ch), paint)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        repeat(PASSES) { boxBlur(pixels, w, h) }
        small.setPixels(pixels, 0, w, 0, 0, w, h)
        return small
    }

    // The middle of [source] with the shape of [w] x [h].
    private fun centreCrop(source: Bitmap, w: Int, h: Int): android.graphics.Rect {
        val sw = source.width
        val sh = source.height
        return if (sw * h > sh * w) {
            val cut = sh * w / h
            android.graphics.Rect((sw - cut) / 2, 0, (sw + cut) / 2, sh)
        } else {
            val cut = sw * h / w
            android.graphics.Rect(0, (sh - cut) / 2, sw, (sh + cut) / 2)
        }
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
            var alpha = 0
            var red = 0
            var green = 0
            var blue = 0
            fun at(i: Int): Int {
                val c = i.coerceIn(0, length - 1)
                return if (horizontal) src[line * w + c] else src[c * w + line]
            }
            fun add(pixel: Int, sign: Int) {
                alpha += sign * (pixel ushr ALPHA_SHIFT and CHANNEL)
                red += sign * (pixel ushr RED_SHIFT and CHANNEL)
                green += sign * (pixel ushr GREEN_SHIFT and CHANNEL)
                blue += sign * (pixel and CHANNEL)
            }
            for (i in -RADIUS..RADIUS) add(at(i), 1)
            for (i in 0 until length) {
                val value = (alpha / span shl ALPHA_SHIFT) or (red / span shl RED_SHIFT) or
                    (green / span shl GREEN_SHIFT) or (blue / span)
                if (horizontal) dst[line * w + i] = value else dst[i * w + line] = value
                add(at(i + RADIUS + 1), 1)
                add(at(i - RADIUS), -1)
            }
        }
    }
}
