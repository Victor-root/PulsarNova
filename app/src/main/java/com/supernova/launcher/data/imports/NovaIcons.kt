package com.supernova.launcher.data.imports

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import java.io.ByteArrayOutputStream

// The pictures a .novabackup keeps for its folders and shortcuts are that
// launcher's own drawings: the icon with a margin and a drop shadow round it.
// Here such art reads as not filling its frame and goes on a plate; cut to the
// icon itself, it is drawn in the icons' shape as it was there.
internal object NovaIcons {

    // Opaque enough to be the icon, not its shadow.
    private const val BODY_ALPHA = 128
    private const val ALPHA_SHIFT = 24
    private const val PNG_QUALITY = 100

    // An adaptive icon shows 72 of its 108 dp.
    private const val SHOWN_PART = 72f / 108

    // The picture cut square round its icon; as it was where that can't be done.
    fun trimmed(png: ByteArray?): ByteArray? = png?.let { runCatching { trim(it) }.getOrNull() ?: it }

    // A picked icon's picture: an adaptive one's two layers, laid over each
    // other and cut to the part a launcher shows.
    fun whole(icon: NovaIcon): ByteArray? {
        val back = icon.picture ?: return null
        return icon.foreground?.let { front -> runCatching { layered(back, front) }.getOrNull() } ?: back
    }

    private fun layered(back: ByteArray, front: ByteArray): ByteArray {
        val top = BitmapFactory.decodeByteArray(front, 0, front.size)
        val under = BitmapFactory.decodeByteArray(back, 0, back.size)
        val shown = (top.width * SHOWN_PART).toInt()
        val bleed = (top.width - shown) / 2
        val out = createBitmap(shown, shown)
        val layer = Rect(-bleed, -bleed, shown + bleed, shown + bleed)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        Canvas(out).apply {
            drawBitmap(under, null, layer, paint)
            drawBitmap(top, null, layer, paint)
        }
        return encoded(out)
    }

    private fun encoded(bitmap: Bitmap): ByteArray = ByteArrayOutputStream()
        .also { bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }.toByteArray()

    private fun trim(png: ByteArray): ByteArray? {
        val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size)
        val body = bitmap?.let(::bodyOf)?.takeIf { it.side < minOf(bitmap.width, bitmap.height) } ?: return null
        return encoded(Bitmap.createBitmap(bitmap, body.x, body.y, body.side, body.side))
    }

    private class Square(val x: Int, val y: Int, val side: Int)

    // The smallest square round the icon's opaque body, kept inside the picture.
    private fun bodyOf(bitmap: Bitmap): Square? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        var left = w
        var top = h
        var right = -1
        var bottom = -1
        for (y in 0 until h) for (x in 0 until w) {
            if (pixels[y * w + x] ushr ALPHA_SHIFT >= BODY_ALPHA) {
                left = minOf(left, x)
                right = maxOf(right, x)
                top = minOf(top, y)
                bottom = maxOf(bottom, y)
            }
        }
        if (right < 0) return null
        val side = minOf(maxOf(right - left, bottom - top) + 1, w, h)
        val x = ((left + right + 1 - side) / 2).coerceIn(0, w - side)
        val y = ((top + bottom + 1 - side) / 2).coerceIn(0, h - side)
        return Square(x, y, side)
    }
}
