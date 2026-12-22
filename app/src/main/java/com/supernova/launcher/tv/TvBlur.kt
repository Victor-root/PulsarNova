package com.supernova.launcher.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.createBitmap

// Blurs a small copy of a picture by hand, as Android 11 TVs have no blur
// effect.
internal object TvBlur {

    private const val RADIUS = 3
    private const val PASSES = 3
    private const val CHANNEL = 0xFF
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8
    private const val ALPHA_SHIFT = 24

    // [cw] x [ch] pixels of [source]'s middle, round or not, in a transparent
    // margin the blur spreads into.
    fun of(source: Bitmap, cw: Int, ch: Int, margin: Int, round: Boolean): Bitmap {
        val w = cw + 2 * margin
        val h = ch + 2 * margin
        val small = createBitmap(w, h)
        val canvas = Canvas(small)
        canvas.translate(margin.toFloat(), margin.toFloat())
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
