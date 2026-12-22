package com.supernova.launcher.data

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@kotlinx.serialization.Serializable(with = IconShape.Names::class)
enum class IconShape {
    SYSTEM,
    CIRCLE,
    SQUIRCLE,
    ROUNDED_SQUARE,
    SQUARE,
    TEARDROP,
    HEXAGON,
    PEBBLE,
    VESSEL,
    PENTAGON,

    // The hexagon standing on a corner; the name is the stored one.
    HEXAGON_ROUNDED,
    HEPTAGON,
    OCTAGON,
    CROP,
    FLOWER,
    PLATFORM,
    CUSTOM;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<IconShape>("IconShape", entries, SYSTEM)

    companion object {
        fun fromName(name: String): IconShape = Names.parse(name)

        // The platform is a folder's: an app's icon would be cut to it.
        val forApps: List<IconShape> = entries - PLATFORM

        // The handle of a custom shape's squircle corner, as a share of the
        // way from a curve's end to the corner it rounds. 0.55 is a circle's;
        // at 0.92 the outline reaches about 1.19 of the radius on the
        // diagonal, where a circle reaches 1.0 and a square 1.41.
        private const val SQUIRCLE_HANDLE = 0.92f

        private const val PLATFORM_INSET = 0.131f
        private const val PLATFORM_TOP = 0.464f
        private const val PLATFORM_BOTTOM = 0.95f

        private const val PENTAGON_SIDES = 5
        private const val HEXAGON_SIDES = 6
        private const val HEPTAGON_SIDES = 7
        private const val OCTAGON_SIDES = 8
        private const val CROP_CUT = 0.2f

        private const val STOCK_SIZE = 100f
        private val STOCK_SHAPES = mapOf(
            SQUIRCLE to
                "M50,0 C10,0 0,10 0,50 0,90 10,100 50,100 90,100 100,90 100,50 100,10 90,0 50,0 Z",
            ROUNDED_SQUARE to
                "M50,0L70,0 A30,30,0,0 1 100,30 L100,70 A30,30,0,0 1 70,100 L30,100 A30,30,0,0 1 0,70 " +
                "L0,30 A30,30,0,0 1 30,0 Z",
            TEARDROP to
                "M50,0A50,50,0,0 1 100 50 L100,85 A15,15,0,0 1 85 100 L50,100 A50,50,0,0 1 50,0z",
            PEBBLE to
                "M55,0 C25,0 0,25 0,50 0,78 28,100 55,100 85,100 100,85 100,58 100,30 86,0 55,0 Z",
            VESSEL to
                "M12.97,0 C8.41,0 4.14,2.55 2.21,6.68 -1.03,13.61 -0.71,21.78 3.16,28.46 4.89,31.46 " +
                "4.89,35.2 3.16,38.2 -1.05,45.48 -1.05,54.52 3.16,61.8 4.89,64.8 4.89,68.54 " +
                "3.16,71.54 -0.71,78.22 -1.03,86.39 2.21,93.32 4.14,97.45 8.41,100 12.97,100 " +
                "21.38,100 78.62,100 87.03,100 91.59,100 95.85,97.45 97.79,93.32 101.02,86.39 " +
                "100.71,78.22 96.84,71.54 95.1,68.54 95.1,64.8 96.84,61.8 101.05,54.52 101.05,45.48 " +
                "96.84,38.2 95.1,35.2 95.1,31.46 96.84,28.46 100.71,21.78 101.02,13.61 97.79,6.68 " +
                "95.85,2.55 91.59,0 87.03,0 78.62,0 21.38,0 12.97,0 Z",
            FLOWER to
                "M50,0 C60.6,0 69.9,5.3 75.6,13.5 78.5,17.8 82.3,21.5 86.6,24.5 94.7,30.1 100,39.4 " +
                "100,50 100,60.6 94.7,69.9 86.5,75.6 82.2,78.5 78.5,82.3 75.5,86.6 69.9,94.7 60.6,100 " +
                "50,100 39.4,100 30.1,94.7 24.4,86.5 21.5,82.2 17.7,78.5 13.4,75.5 5.3,69.9 0,60.6 " +
                "0,50 0,39.4 5.3,30.1 13.5,24.4 17.8,21.5 21.5,17.7 24.5,13.4 30.1,5.3 39.4,0 50,0 Z"
        )
    }

    // Path describing the mask for a size x size icon, or null for SYSTEM
    // (adaptive icons keep the platform mask, legacy icons stay unmasked).
    // CUSTOM reads its per-corner config from `custom` (default 25% ROUND).
    fun pathFor(size: Float, custom: CustomShapeSpec? = null): Path? {
        if (this == SYSTEM) return null
        val path = Path()
        val rect = RectF(0f, 0f, size, size)
        when (this) {
            CIRCLE -> path.addOval(rect, Path.Direction.CW)
            SQUIRCLE, ROUNDED_SQUARE, TEARDROP, PEBBLE, VESSEL, FLOWER ->
                path.addPath(stockShape(), Matrix().apply { setScale(size / STOCK_SIZE, size / STOCK_SIZE) })
            SQUARE -> path.addRect(rect, Path.Direction.CW)
            PENTAGON -> addPolygon(path, size, PENTAGON_SIDES)
            HEXAGON -> addPolygon(path, size, HEXAGON_SIDES, flatTop = true)
            HEXAGON_ROUNDED -> addPolygon(path, size, HEXAGON_SIDES)
            HEPTAGON -> addPolygon(path, size, HEPTAGON_SIDES)
            OCTAGON -> addPolygon(path, size, OCTAGON_SIDES, flatTop = true)
            CROP -> addCrop(path, size)
            PLATFORM -> addPlatform(path, size)
            CUSTOM -> addCustom(path, size, custom ?: CustomShapeSpec())
            SYSTEM -> return null
        }
        return path
    }

    // Android's own mask of that name, drawn in a box of 100.
    private fun stockShape(): Path = PathParser.createPathFromPathData(STOCK_SHAPES.getValue(this))

    // A regular polygon, a corner at the top or a side, as wide or as tall as
    // the icon and centred in it.
    private fun addPolygon(path: Path, size: Float, sides: Int, flatTop: Boolean = false) {
        val turn = 2 * PI / sides
        val start = -PI / 2 + if (flatTop) turn / 2 else 0.0
        val xs = FloatArray(sides) { cos(start + it * turn).toFloat() }
        val ys = FloatArray(sides) { sin(start + it * turn).toFloat() }
        val width = xs.max() - xs.min()
        val height = ys.max() - ys.min()
        val scale = size / maxOf(width, height)
        val left = (size - width * scale) / 2f
        val top = (size - height * scale) / 2f
        for (i in 0 until sides) {
            val x = left + (xs[i] - xs.min()) * scale
            val y = top + (ys[i] - ys.min()) * scale
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    // A square with its four corners cut straight.
    private fun addCrop(path: Path, size: Float) {
        val cut = size * CROP_CUT
        CornerPath.add(
            path, RectF(0f, 0f, size, size),
            FloatArray(CustomShapeSpec.CORNERS) { cut },
            List(CustomShapeSpec.CORNERS) { CornerCut.CUT },
            SQUIRCLE_HANDLE
        )
    }

    // A shelf a folder's apps stand on: a flat trapezoid in the lower half.
    private fun addPlatform(path: Path, size: Float) {
        path.moveTo(size * PLATFORM_INSET, size * PLATFORM_TOP)
        path.lineTo(size * (1f - PLATFORM_INSET), size * PLATFORM_TOP)
        path.lineTo(size, size * PLATFORM_BOTTOM)
        path.lineTo(0f, size * PLATFORM_BOTTOM)
        path.close()
    }

    // The CUSTOM shape: each corner applies its own radius (percent of the
    // half-size) and curve style (CornerPath).
    private fun addCustom(path: Path, size: Float, spec: CustomShapeSpec) {
        val half = size * 0.5f
        CornerPath.add(
            path, RectF(0f, 0f, size, size),
            FloatArray(CustomShapeSpec.CORNERS) { spec.radiusAt(it) / 100f * half },
            List(CustomShapeSpec.CORNERS, spec::cutAt),
            SQUIRCLE_HANDLE
        )
    }
}
