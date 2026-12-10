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

// The dock's background: a plate whose corners each have a radius, a share of
// the plate's height, and a style. With squareBottom, as when the dock runs
// to the screen's edges, the bottom corners are square.
class DockBackgroundDrawable(
    private var spec: CustomShapeSpec,
    color: Int,
    private val squareBottom: Boolean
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
        path.set(shape(spec, RectF(bounds), squareBottom))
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

        fun of(prefs: LauncherPrefs, color: Int, squareBottom: Boolean) =
            DockBackgroundDrawable(spec(prefs), color, squareBottom)

        // Where a Squircle corner pulls its curve's handles.
        private const val SQUIRCLE_HANDLE = 0.8f

        fun shape(spec: CustomShapeSpec, bounds: RectF, squareBottom: Boolean = false): Path {
            val radii = FloatArray(CustomShapeSpec.CORNERS) {
                if (squareBottom && it >= CornerPath.BR) 0f else spec.radiusAt(it) / PERCENT * bounds.height()
            }
            val cuts = List(CustomShapeSpec.CORNERS, spec::cutAt)
            return Path().also { CornerPath.add(it, bounds, radii, cuts, SQUIRCLE_HANDLE) }
        }

        private const val PERCENT = 100f
    }
}
