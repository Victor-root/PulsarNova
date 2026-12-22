package com.supernova.launcher.data

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import kotlin.math.roundToInt

// An app's adaptive icon with its two layers kept apart, cut to the icon
// shape: carried in a drag, its foreground slides over its background
// (DragLayer). `mask` is the shape at `maskSize` px.
class AdaptiveLayers(
    private val icon: AdaptiveIconDrawable,
    private val mask: Path,
    private val maskSize: Int,
    private val bleed: Float
) : Drawable() {

    private val clip = Path()

    // Where the foreground stands, in px off its place.
    private var shiftX = 0f
    private var shiftY = 0f

    fun shiftForeground(x: Float, y: Float) {
        if (x == shiftX && y == shiftY) return
        shiftX = x
        shiftY = y
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        val scale = bounds.width().toFloat() / maskSize
        mask.transform(
            Matrix().apply {
                setScale(scale, scale)
                postTranslate(bounds.left.toFloat(), bounds.top.toFloat())
            },
            clip
        )
        val room = (bounds.width() * bleed).roundToInt()
        val layer = Rect(bounds).apply { inset(-room, -room) }
        icon.background?.bounds = layer
        icon.foreground?.bounds = layer
    }

    override fun draw(canvas: Canvas) {
        val saved = canvas.save()
        canvas.clipPath(clip)
        icon.background?.draw(canvas)
        canvas.translate(shiftX, shiftY)
        icon.foreground?.draw(canvas)
        canvas.restoreToCount(saved)
    }

    // The picture is only ever faded or tinted as a whole, by its view.
    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
