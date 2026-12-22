package com.supernova.launcher.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import com.supernova.launcher.data.CornerPath
import com.supernova.launcher.data.CustomShapeSpec
import com.supernova.launcher.data.LauncherPrefs
import kotlin.math.roundToInt

// The dock's background: a plate whose corners each have a radius, a share of
// the plate's height, and a style. The plate stands `inset` in from the view's
// edges. Running under the navigation bar (`underNav`, its height), it is
// worked out as if it stopped above it, and its bottom corners are square.
class DockBackgroundDrawable(
    private var spec: CustomShapeSpec,
    color: Int,
    private val inset: Int,
    private val underNav: Int
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val path = Path()

    fun setColor(color: Int) {
        paint.color = color
        invalidateSelf()
    }

    fun setSpec(spec: CustomShapeSpec) {
        this.spec = spec
        onBoundsChange(bounds)
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        path.set(shape(spec, RectF(bounds), inset, underNav))
    }

    override fun draw(canvas: Canvas) {
        canvas.drawPath(path, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        fun spec(prefs: LauncherPrefs): CustomShapeSpec =
            CustomShapeSpec.decode(prefs.dockBgCorners, CustomShapeSpec.SQUARE)

        fun of(prefs: LauncherPrefs, color: Int, density: Float, underNav: Int) =
            DockBackgroundDrawable(spec(prefs), color, insetPx(prefs, density), underNav)

        // "Padding" stands the plate in from the edges.
        private fun insetPx(prefs: LauncherPrefs, density: Float): Int =
            if (prefs.dockBgPadding) (INSET_DP * density).roundToInt() else 0

        // Where a Squircle corner pulls its curve's handles.
        private const val SQUIRCLE_HANDLE = 0.8f
        private val squircleHandles = FloatArray(CustomShapeSpec.CORNERS) { SQUIRCLE_HANDLE }

        fun shape(spec: CustomShapeSpec, bounds: RectF, inset: Int = 0, underNav: Int = 0): Path {
            val plate = RectF(bounds).apply {
                inset(inset.toFloat(), inset.toFloat())
                if (underNav > 0) bottom = bounds.bottom
            }
            val side = minOf(plate.width(), plate.height() - underNav)
            val radii = FloatArray(CustomShapeSpec.CORNERS) {
                if (underNav > 0 && it >= CornerPath.BR) 0f else spec.radiusAt(it) / PERCENT * side
            }
            val cuts = List(CustomShapeSpec.CORNERS, spec::cutAt)
            return Path().also { CornerPath.add(it, plate, radii, cuts, squircleHandles) }
        }

        private const val INSET_DP = 1

        private const val PERCENT = 100f
    }
}
