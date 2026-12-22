package com.supernova.launcher.themes

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// A theme's wallpaper, drawn rather than shipped: a sky from top to bottom,
// a few soft lights in it, and a motif over them. Everything is a share of
// the size drawn at, so a card and the screen show the same picture.
internal class ThemeWallpaper(
    private val sky: List<Int>,
    private val lights: List<Light>,
    private val motif: Motif
) {
    // A round glow: its centre and its reach, as shares of the width (the
    // centre's y, of the height).
    class Light(val x: Float, val y: Float, val reach: Float, val color: Int)

    sealed interface Motif {
        // Rings spreading from a point, fading as they go.
        class Rings(val x: Float, val y: Float, val count: Int, val color: Int) : Motif

        // Hills one before the other, the farthest first.
        class Ridges(val colors: List<Int>, val top: Float, val seed: Int) : Motif

        // Curtains of light hanging across the sky.
        class Curtains(val colors: List<Int>) : Motif
    }

    fun draw(width: Int, height: Int): Bitmap {
        val picture = createBitmap(width, height)
        val canvas = Canvas(picture)
        val w = width.toFloat()
        val h = height.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, h, sky.toIntArray(), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        lights.forEach { canvas.glow(it, w, h) }
        when (motif) {
            is Motif.Rings -> canvas.rings(motif, w, h)
            is Motif.Ridges -> canvas.ridges(motif, w, h)
            is Motif.Curtains -> canvas.curtains(motif, w, h)
        }
        canvas.grain(w, h)
        return picture
    }

    private fun Canvas.glow(light: Light, w: Float, h: Float) {
        val paint = Paint(Paint.DITHER_FLAG)
        val half = ColorUtils.setAlphaComponent(light.color, Color.alpha(light.color) / GLOW_SHOULDER)
        paint.shader = RadialGradient(
            light.x * w, light.y * h, light.reach * w,
            intArrayOf(light.color, half, light.color and RGB), floatArrayOf(0f, GLOW_WAIST, 1f), Shader.TileMode.CLAMP
        )
        drawRect(0f, 0f, w, h, paint)
    }

    private fun Canvas.rings(motif: Motif.Rings, w: Float, h: Float) {
        val x = motif.x * w
        val y = motif.y * h
        val farthest = maxOf(hypot(x, y), hypot(w - x, y), hypot(x, h - y), hypot(w - x, h - y))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        for (index in 0 until motif.count) {
            val far = (index + 1f) / motif.count
            val radius = farthest * far * far.coerceAtLeast(RING_NEAREST)
            paint.strokeWidth = w * (RING_THICK - (RING_THICK - RING_THIN) * far)
            paint.color = ColorUtils.setAlphaComponent(motif.color, (Color.alpha(motif.color) * (1f - far)).toInt())
            drawCircle(x, y, radius, paint)
        }
    }

    private fun Canvas.ridges(motif: Motif.Ridges, w: Float, h: Float) {
        val random = Random(motif.seed)
        val step = (1f - motif.top) / motif.colors.size
        motif.colors.forEachIndexed { index, color ->
            val base = h * (motif.top + step * index)
            val swing = h * RIDGE_SWING * (1f + index * RIDGE_GROWTH)
            val long = random.nextFloat() * TURN
            val short = random.nextFloat() * TURN
            val ridge = Path()
            ridge.moveTo(0f, h)
            for (i in 0..RIDGE_POINTS) {
                val t = i / RIDGE_POINTS.toFloat()
                val rise = sin(t * TURN * RIDGE_LONG + long) + RIDGE_DETAIL * sin(t * TURN * RIDGE_SHORT + short)
                ridge.lineTo(t * w, base + swing * rise)
            }
            ridge.lineTo(w, h)
            ridge.close()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            val lit = brighter(color)
            paint.shader = LinearGradient(
                0f, base - swing, 0f, base + h * RIDGE_FADE, lit, color, Shader.TileMode.CLAMP
            )
            drawPath(ridge, paint)
        }
    }

    // A ridge's crest: its colour with more light, the same hue.
    private fun brighter(color: Int): Int {
        fun lit(channel: Int) = (channel * RIDGE_LIT).toInt().coerceAtMost(OPAQUE)
        return Color.rgb(lit(Color.red(color)), lit(Color.green(color)), lit(Color.blue(color)))
    }

    // Each curtain is drawn as thin upright strips whose foot follows a wave,
    // bright at the foot and gone at the top.
    private fun Canvas.curtains(motif: Motif.Curtains, w: Float, h: Float) {
        val strip = (w / CURTAIN_STRIPS).coerceAtLeast(1f)
        val paint = Paint(Paint.DITHER_FLAG)
        motif.colors.forEachIndexed { index, color ->
            val clear = color and RGB
            val shader = LinearGradient(
                0f, 0f, 0f, 1f,
                intArrayOf(clear, ColorUtils.setAlphaComponent(color, Color.alpha(color) / 2), color, clear),
                floatArrayOf(0f, CURTAIN_BODY, CURTAIN_FOOT, 1f), Shader.TileMode.CLAMP
            )
            paint.shader = shader
            val place = Matrix()
            var x = 0f
            while (x < w) {
                val t = x / w
                val phase = index * CURTAIN_PHASE
                val wave = CURTAIN_WAVE * sin(t * TURN * CURTAIN_TURNS + phase)
                val foot = h * (CURTAIN_LOW + index * CURTAIN_STEP + wave)
                val tall = h * (CURTAIN_TALL + CURTAIN_WAVE * sin(t * TURN * 2 + phase * 2))
                place.setScale(1f, tall)
                place.postTranslate(0f, foot - tall)
                shader.setLocalMatrix(place)
                val fold = (1f + sin(t * TURN * CURTAIN_FOLDS + phase)) / 2
                paint.alpha = (OPAQUE * (CURTAIN_DIM + (1f - CURTAIN_DIM) * fold)).toInt()
                drawRect(x, foot - tall, x + strip, foot, paint)
                x += strip
            }
        }
    }

    // A barely visible grain, which keeps the long gradients from showing
    // steps.
    private fun Canvas.grain(w: Float, h: Float) {
        val random = Random(GRAIN_SEED)
        val noise = IntArray(GRAIN_PX * GRAIN_PX) {
            val shade = if (random.nextBoolean()) RGB else 0
            (random.nextInt(GRAIN_ALPHA) shl ALPHA_SHIFT) or shade
        }
        val tile = Bitmap.createBitmap(noise, GRAIN_PX, GRAIN_PX, Bitmap.Config.ARGB_8888)
        val paint = Paint()
        paint.shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        drawRect(0f, 0f, w, h, paint)
    }

    private companion object {
        const val RGB = 0xFFFFFF
        const val OPAQUE = 255
        const val ALPHA_SHIFT = 24
        const val TURN = (2 * PI).toFloat()
        const val GLOW_WAIST = 0.45f
        const val GLOW_SHOULDER = 3
        const val RING_NEAREST = 0.12f
        const val RING_THICK = 0.012f
        const val RING_THIN = 0.002f
        const val RIDGE_POINTS = 160
        const val RIDGE_SWING = 0.022f
        const val RIDGE_GROWTH = 0.25f
        const val RIDGE_LONG = 0.8f
        const val RIDGE_SHORT = 1.9f
        const val RIDGE_DETAIL = 0.35f
        const val RIDGE_LIT = 1.3f
        const val RIDGE_FADE = 0.16f
        const val CURTAIN_STRIPS = 540f
        const val CURTAIN_BODY = 0.45f
        const val CURTAIN_FOOT = 0.88f
        const val CURTAIN_LOW = 0.48f
        const val CURTAIN_STEP = 0.11f
        const val CURTAIN_WAVE = 0.05f
        const val CURTAIN_TALL = 0.42f
        const val CURTAIN_TURNS = 0.9f
        const val CURTAIN_FOLDS = 5f
        const val CURTAIN_PHASE = 1.7f
        const val CURTAIN_DIM = 0.45f
        const val GRAIN_PX = 128
        const val GRAIN_ALPHA = 9
        const val GRAIN_SEED = 7
    }
}
