package com.supernova.launcher.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

// The drawer sheet's background. Full screen it is a plain fill. As a panel
// on a tablet it starts [top] px down, with rounded top corners and the small
// handle of a bottom sheet; the part above stays clear, so the home shows
// through. The sheet itself still spans the screen, which keeps the bottom
// sheet's own behaviour (drag, settle, hide) exact.
internal class DrawerSheetBackground : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grip = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private var top = 0
    private var radius = 0f
    private var gripWidth = 0f
    private var gripHeight = 0f
    private var gripTop = 0f

    fun setColors(surface: Int, handle: Int) {
        fill.color = surface
        grip.color = handle
        invalidateSelf()
    }

    // [gripWidth] and [gripHeight] of 0 draw no handle.
    fun setPanel(top: Int, radius: Float, gripWidth: Float, gripHeight: Float, gripTop: Float) {
        this.top = top
        this.radius = radius
        this.gripWidth = gripWidth
        this.gripHeight = gripHeight
        this.gripTop = gripTop
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (top <= 0) {
            canvas.drawRect(b, fill)
            return
        }
        rect.set(b.left.toFloat(), (b.top + top).toFloat(), b.right.toFloat(), b.bottom + radius)
        path.rewind()
        path.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipRect(b)
        canvas.drawPath(path, fill)
        canvas.restore()
        if (gripWidth > 0f) {
            val left = b.exactCenterX() - gripWidth / 2
            val y = b.top + top + gripTop
            rect.set(left, y, left + gripWidth, y + gripHeight)
            canvas.drawRoundRect(rect, gripHeight / 2, gripHeight / 2, grip)
        }
    }

    override fun getOutline(outline: Outline) {
        val b = bounds
        if (top <= 0) {
            outline.setRect(b)
        } else {
            outline.setRoundRect(b.left, b.top + top, b.right, b.bottom + radius.toInt(), radius)
        }
    }

    override fun setAlpha(alpha: Int) {
        fill.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fill.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
