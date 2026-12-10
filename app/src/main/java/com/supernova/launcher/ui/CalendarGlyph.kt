package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import com.supernova.launcher.AppFormat

// The Date button as a calendar page showing today's day of the month: a red
// band over a white page, or, in one colour, the page filled with the day cut
// out of it.
class CalendarGlyph(private val context: Context, private val single: Int?) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val page = RectF()

    override fun draw(canvas: Canvas) {
        val day = AppFormat.date(context, System.currentTimeMillis(), DAY_SKELETON)
        val box = bounds
        val side = minOf(box.width(), box.height()).toFloat()
        page.set(
            box.exactCenterX() - side / 2, box.exactCenterY() - side / 2,
            box.exactCenterX() + side / 2, box.exactCenterY() + side / 2
        )
        val radius = side * CORNER
        text.textSize = side * TEXT
        val baseline = page.bottom - side * BASELINE
        if (single != null) {
            val layer = canvas.saveLayer(page, null)
            paint.color = single
            canvas.drawRoundRect(page, radius, radius, paint)
            text.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            canvas.drawText(day, page.centerX(), baseline, text)
            text.xfermode = null
            canvas.restoreToCount(layer)
        } else {
            paint.color = PAGE
            canvas.drawRoundRect(page, radius, radius, paint)
            paint.color = BAND
            canvas.save()
            canvas.clipRect(page.left, page.top, page.right, page.top + side * BAND_HEIGHT)
            canvas.drawRoundRect(page, radius, radius, paint)
            canvas.restore()
            text.color = DIGITS
            canvas.drawText(day, page.centerX(), baseline, text)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val DAY_SKELETON = "d"
        const val CORNER = 0.14f
        const val TEXT = 0.5f
        const val BASELINE = 0.14f
        const val BAND_HEIGHT = 0.28f
        val PAGE = Color.parseColor("#F1F3F4")
        val BAND = Color.parseColor("#EA4335")
        val DIGITS = Color.parseColor("#3C4043")
    }
}
