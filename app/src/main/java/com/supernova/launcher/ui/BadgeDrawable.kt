package com.supernova.launcher.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import com.supernova.launcher.data.SettingEnumSerializer
import kotlin.math.min

// How a badge renders, in three styles: Dots (Android 8 style, the
// app icon's color unless a color is set), Numeric dots (the count), and
// Dynamic badges (the notification's own picture, the default). The empty
// pref legacy-derives from badgeCounts.
enum class BadgeStyle {
    DOTS,
    NUMERIC,
    DYNAMIC;

    companion object {
        fun fromName(name: String): BadgeStyle? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }

        // Single resolution point for the badgeStyle/badgeCounts compat rule.
        fun effective(prefs: com.supernova.launcher.data.LauncherPrefs): BadgeStyle =
            fromName(prefs.badgeStyle) ?: if (prefs.badgeCounts) NUMERIC else DYNAMIC
    }
}

@kotlinx.serialization.Serializable(with = BadgePosition.Names::class)
enum class BadgePosition {
    TOP_RIGHT,
    TOP_LEFT,
    BOTTOM_RIGHT,
    BOTTOM_LEFT;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<BadgePosition>("BadgePosition", entries, TOP_RIGHT)

    companion object {
        fun fromName(name: String): BadgePosition = Names.parse(name)
    }
}

// How a badge looks, read out of prefs by BadgeLook.
data class BadgeSpec(
    val style: BadgeStyle,
    val color: Int = BadgeDrawable.DEFAULT_BADGE_COLOR,
    val position: BadgePosition = BadgePosition.TOP_RIGHT,
    val scale: Float = 1f,
    val textColor: Int = BadgeDrawable.DEFAULT_TEXT_COLOR,
    // NUMERIC only: 0 = square corners, 1 = fully round.
    val cornerFraction: Float = 1f,
    val outline: Boolean = true,
    // Centred near the icon's corner, half outside it (#250), instead of
    // flush inside the corner.
    val onCorner: Boolean = false
)

// Wraps an icon and stamps a notification badge on a corner, the way
// launchers render unread badges:
// - DOTS: a plain dot;
// - NUMERIC: the count, on a pill whose corners run from square to round;
// - DYNAMIC: the notification's own picture (see BadgeFace) in a circle,
//   or a dot when there is no picture yet.
class BadgeDrawable(
    private val icon: Drawable,
    private val count: Int,
    private val spec: BadgeSpec,
    private val density: Float,
    // DYNAMIC only: the square picture to show in the circle.
    face: Bitmap? = null
) : Drawable() {

    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = spec.color }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = OUTLINE_COLOR }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SHADOW_COLOR
        setShadowLayer(SHADOW_RADIUS_DP * density, 0f, 0f, SHADOW_COLOR)
    }
    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    private val shape = RectF()
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = spec.textColor
        textAlign = Paint.Align.CENTER
    }
    private val face: Bitmap? = face.takeIf { spec.style == BadgeStyle.DYNAMIC }
    private val faceMatrix = Matrix()
    private val faceShader: BitmapShader? = this.face?.let {
        BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = faceShader }

    // draw() runs per frame; the label and metrics holder never change.
    private val label = min(count, MAX_COUNT).toString()
    private val metrics = Paint.FontMetrics()
    private val pill = RectF()
    private val inner = RectF()

    private val onRight = spec.position == BadgePosition.TOP_RIGHT || spec.position == BadgePosition.BOTTOM_RIGHT
    private val onTop = spec.position == BadgePosition.TOP_RIGHT || spec.position == BadgePosition.TOP_LEFT

    override fun draw(canvas: Canvas) {
        icon.bounds = bounds
        icon.draw(canvas)
        if (count <= 0) return
        val size = min(bounds.width(), bounds.height()).toFloat()
        // Every style sits on the icon's corner, centred a set way in from
        // it, and grows from there with the size; the dot is two thirds of
        // the others.
        val cx: Float
        val cy: Float
        if (spec.onCorner) {
            val insetX = bounds.width() * CORNER_INSET
            val insetY = bounds.height() * CORNER_INSET
            cx = if (onRight) bounds.right - insetX else bounds.left + insetX
            cy = if (onTop) bounds.top + insetY else bounds.bottom - insetY
        } else {
            cx = bounds.exactCenterX() + (if (onRight) 1 else -1) * size * CENTRE_OFFSET
            cy = bounds.exactCenterY() + (if (onTop) -1 else 1) * size * CENTRE_OFFSET
        }
        val total = size * TOTAL_RATIO * spec.scale
        when {
            spec.style == BadgeStyle.NUMERIC -> drawCount(canvas, cx, cy, total)
            spec.style == BadgeStyle.DYNAMIC && face != null -> drawCircle(canvas, cx, cy, total / 2f)
            else -> drawCircle(canvas, cx, cy, total / 2f * DOT_SHARE)
        }
    }

    // The soft shadow round a badge, outside its shape only.
    private fun castShadow(canvas: Canvas, rect: RectF, corner: Float) {
        val reach = SHADOW_RADIUS_DP * density
        val layer = canvas.saveLayer(
            rect.left - reach, rect.top - reach, rect.right + reach, rect.bottom + reach, null
        )
        canvas.drawRoundRect(rect, corner, corner, shadowPaint)
        canvas.drawRoundRect(rect, corner, corner, clearPaint)
        canvas.restoreToCount(layer)
    }

    // A dot, or the notification's picture cut to a circle.
    private fun drawCircle(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        shape.set(cx - radius, cy - radius, cx + radius, cy + radius)
        castShadow(canvas, shape, radius)
        val picture = face
        if (picture == null || faceShader == null) {
            canvas.drawCircle(cx, cy, radius, badgePaint)
            return
        }
        val diameter = radius * 2f
        faceMatrix.setScale(diameter / picture.width, diameter / picture.height)
        faceMatrix.postTranslate(cx - radius, cy - radius)
        faceShader.setLocalMatrix(faceMatrix)
        canvas.drawCircle(cx, cy, radius, facePaint)
    }

    // A pill as tall as the badge, widening with the digits, its corners from
    // square to round and its outline a ring inside its edge. It widens round
    // its centre, but stays within the room the icon's cell leaves it.
    private fun drawCount(canvas: Canvas, cx: Float, cy: Float, height: Float) {
        textPaint.textSize = height * TEXT_SIZE_RATIO
        val width = maxOf(height, textPaint.measureText(label) + height * TEXT_PADDING)
        val reach = min(bounds.width(), bounds.height()) * CELL_REACH
        val room = bounds.exactCenterX() + reach
        val left = minOf(maxOf(cx - width / 2f, bounds.exactCenterX() - reach), room - width)
        pill.set(left, cy - height / 2f, left + width, cy + height / 2f)
        val corner = height / 2f * spec.cornerFraction.coerceIn(0f, 1f)
        val ring = if (spec.outline) OUTLINE_WIDTH_DP * density else 0f
        castShadow(canvas, pill, corner)
        if (ring > 0f) {
            canvas.drawRoundRect(pill, corner, corner, outlinePaint)
            inner.set(pill)
            inner.inset(ring, ring)
            val innerCorner = (corner - ring).coerceAtLeast(0f)
            canvas.drawRoundRect(inner, innerCorner, innerCorner, badgePaint)
        } else {
            canvas.drawRoundRect(pill, corner, corner, badgePaint)
        }
        textPaint.getFontMetrics(metrics)
        canvas.drawText(label, pill.centerX(), pill.centerY() - (metrics.ascent + metrics.descent) / 2f, textPaint)
    }

    override fun getIntrinsicWidth(): Int = icon.intrinsicWidth

    override fun getIntrinsicHeight(): Int = icon.intrinsicHeight

    override fun setAlpha(alpha: Int) {
        icon.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        icon.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun onBoundsChange(bounds: Rect) {
        icon.bounds = bounds
    }

    companion object {
        const val DEFAULT_BADGE_COLOR = 0xFFE53935.toInt()
        const val DEFAULT_NUMERIC_COLOR = 0xDCFFFFFF.toInt()
        const val DEFAULT_TEXT_COLOR = 0xFF535353.toInt()
        private const val OUTLINE_COLOR = 0xDCFFFFFF.toInt()
        // At the smallest size, as fractions of the icon: the badge's width
        // (a dot takes DOT_SHARE of it), and how far in from the icon's
        // corner its centre sits.
        private const val TOTAL_RATIO = 0.351f
        private const val DOT_SHARE = 2f / 3f
        private const val CENTRE_OFFSET = 0.354f
        // How far from the icon's centre, as a fraction of it, a pill may reach.
        private const val CELL_REACH = 0.576f
        private const val OUTLINE_WIDTH_DP = 5f / 3f
        private const val TEXT_SIZE_RATIO = 0.657f
        private const val TEXT_PADDING = 0.567f
        private const val MAX_COUNT = 999
        private const val CORNER_INSET = 0.06f
        private const val SHADOW_COLOR = 0x4D000000
        private const val SHADOW_RADIUS_DP = 0.9f
    }
}
