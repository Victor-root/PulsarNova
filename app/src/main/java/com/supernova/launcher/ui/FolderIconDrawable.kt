package com.supernova.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.withClip
import com.supernova.launcher.data.CustomShapeSpec
import com.supernova.launcher.data.GlassPainter
import com.supernova.launcher.data.IconGlass
import com.supernova.launcher.data.IconShape
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.SettingEnumSerializer
import kotlin.math.roundToInt

@kotlinx.serialization.Serializable(with = FolderPreviewStyle.Names::class)
enum class FolderPreviewStyle {
    GRID,
    STACK,
    FAN,
    LINE,
    RADIAL,
    RADIAL_DENSE,
    GRID_3X3;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<FolderPreviewStyle>("FolderPreviewStyle", entries, GRID)

    companion object {
        fun fromName(name: String): FolderPreviewStyle = Names.parse(name)
    }
}

// Folder preview: a plate with member icons arranged per the chosen style
// (FolderPreviewLayout). The plate takes `shape` when one is set (plateShape:
// the folder's own pick, else the icons'), and can carry an accent outline.
// It is a glass pane for iconGlass, and casts no shadow.
class FolderIconDrawable(
    private val members: List<Drawable>,
    private val sizePx: Int,
    private val style: FolderPreviewStyle = FolderPreviewStyle.GRID,
    plateColor: Int = DEFAULT_PLATE_COLOR,
    private val shape: IconShape? = null,
    private val customSpec: CustomShapeSpec? = null,
    outlineColor: Int = 0,
    private val outlineWidthPx: Float = 0f,
    // First member drawn large and centred, the next three small along the
    // bottom; overrides the arrangement of every style.
    private val prioritizeFirst: Boolean = false,
    // The plate as glass, the pane an icon with this colour's background
    // gets; OFF fills it with plateColor.
    private val glass: IconGlass = IconGlass.OFF
) : Drawable() {

    // The apps' size against their places' (IconShrink.inPreview).
    var memberScale: Float = 1f

    private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = plateColor
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = rimColor(plateColor)
        this.style = Paint.Style.STROKE
    }

    // The plate's pane takes the colour without its alpha; the glass sets
    // how much of it shows.
    private val paneColor = plateColor or OPAQUE_ALPHA

    // The plate, and the rim that goes over the icons, painted once per size
    // and drawn from here every frame: a pane is too slow for draw().
    private var plate: Bitmap? = null
    private var rim: Bitmap? = null
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val hasRim = glass != IconGlass.OFF || rimPaint.color != 0

    private val outlinePaint: Paint? = if (outlineColor != 0 && outlineWidthPx > 0f) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = outlineColor
            this.style = Paint.Style.STROKE
            strokeWidth = outlineWidthPx
        }
    } else {
        null
    }

    // draw() runs every frame; the places are worked out once.
    private val slots = FolderPreviewLayout.slots(style, members.size)

    // Plate path rebuilt only when bounds change, never in draw(). The apps
    // stop just inside its edge, which shows as a thin ring round them; on
    // the platform they stand clear of it.
    private var platePath = Path()
    private val clipPath = Path()

    override fun onBoundsChange(bounds: Rect) {
        val size = bounds.width().toFloat()
        val shaped = if (shape == IconShape.SYSTEM) systemMask(bounds.width()) else shape?.pathFor(size, customSpec)
        platePath = if (shaped != null) {
            shaped.apply { offset(bounds.left.toFloat(), bounds.top.toFloat()) }
        } else {
            Path().apply {
                val radius = size * 0.24f
                addRoundRect(
                    RectF(
                        bounds.left.toFloat(), bounds.top.toFloat(),
                        bounds.right.toFloat(), bounds.bottom.toFloat()
                    ),
                    radius, radius, Path.Direction.CW
                )
            }
        }
        clipPath.set(platePath)
        val inside = 1f - 2f * EDGE_INSET
        clipPath.transform(
            Matrix().apply { setScale(inside, inside, bounds.exactCenterX(), bounds.exactCenterY()) }
        )
        plate?.recycle()
        plate = null
        rim?.recycle()
        rim = null
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        val painted = plate ?: paintPlate().also { plate = it }
        canvas.drawBitmap(painted, bounds.left.toFloat(), bounds.top.toFloat(), bitmapPaint)

        if (members.isNotEmpty()) {
            if (shape == IconShape.PLATFORM) drawMembers(canvas) else canvas.withClip(clipPath) { drawMembers(this) }
        }
        if (hasRim) {
            val edge = rim ?: paintRim().also { rim = it }
            canvas.drawBitmap(edge, bounds.left.toFloat(), bounds.top.toFloat(), bitmapPaint)
        }

        outlinePaint?.let { canvas.drawPath(platePath, it) }
    }

    private fun drawMembers(canvas: Canvas) {
        if (prioritizeFirst) {
            drawPrioritized(canvas)
            return
        }
        val width = bounds.width()
        slots.forEach { slot ->
            val size = (width * slot.size * memberScale).roundToInt()
            val x = (bounds.exactCenterX() + width * slot.x - size / 2f).roundToInt()
            val y = (bounds.exactCenterY() + width * slot.y - size / 2f).roundToInt()
            members[slot.app].setBounds(x, y, x + size, y + size)
            members[slot.app].draw(canvas)
        }
    }

    // The plate: plateColor, or the glass pane.
    private fun paintPlate(): Bitmap {
        val local = localPlatePath()
        val bitmap = createBitmap(bounds.width(), bounds.height())
        val canvas = Canvas(bitmap)
        if (glass == IconGlass.OFF) {
            canvas.drawPath(local, platePaint)
        } else {
            canvas.withClip(local) { painter.drawPane(this, glass, paneColor, bounds.width(), bounds.height()) }
        }
        return bitmap
    }

    // The plate's edge, drawn over the icons: the thin ring of a plain plate,
    // or the glass pane's lit rim.
    private fun paintRim(): Bitmap {
        val size = bounds.width()
        val local = localPlatePath()
        val bitmap = createBitmap(size, bounds.height())
        val canvas = Canvas(bitmap)
        if (glass == IconGlass.OFF) {
            // Twice the width, clipped to the plate: the ring sits on its
            // outer edge and the plate is not inset.
            rimPaint.strokeWidth = 2f * size * RIM_WIDTH / BASE_SIZE
            canvas.withClip(local) { drawPath(local, rimPaint) }
        } else {
            painter.drawEdge(canvas, local, glass, size, bounds.height())
        }
        return bitmap
    }

    private fun localPlatePath() =
        Path(platePath).apply { offset(-bounds.left.toFloat(), -bounds.top.toFloat()) }

    // The System shape: the platform's own icon mask at this size.
    private fun systemMask(size: Int): Path {
        val icon = AdaptiveIconDrawable(Color.BLACK.toDrawable(), Color.BLACK.toDrawable())
        icon.setBounds(0, 0, size, size)
        return Path(icon.iconMask)
    }

    // folderPrioritizeFirst pref: the first member fills most of the plate,
    // the next three sit in a small row along the bottom edge.
    private fun drawPrioritized(canvas: Canvas) {
        val size = bounds.width().toFloat()
        val first = members.first()
        val mainSize = (size * 0.62f).toInt()
        val mainLeft = (bounds.left + (size - mainSize) / 2f).toInt()
        val mainTop = (bounds.top + size * 0.08f).toInt()
        first.setBounds(mainLeft, mainTop, mainLeft + mainSize, mainTop + mainSize)
        first.draw(canvas)

        val rest = members.drop(1).take(3)
        if (rest.isEmpty()) return
        val miniSize = (size * 0.20f).toInt()
        val gap = size * 0.04f
        val rowWidth = rest.size * miniSize + (rest.size - 1) * gap
        var x = bounds.left + (size - rowWidth) / 2f
        val y = (bounds.bottom - size * 0.08f - miniSize).toInt()
        rest.forEach { drawable ->
            drawable.setBounds(x.toInt(), y, x.toInt() + miniSize, y + miniSize)
            drawable.draw(canvas)
            x += miniSize + gap
        }
    }

    override fun getIntrinsicWidth(): Int = sizePx

    override fun getIntrinsicHeight(): Int = sizePx

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        const val DEFAULT_PLATE_COLOR = 0x59FFFFFF

        // How far inside the plate's edge its apps stop, a share of its width.
        private const val EDGE_INSET = 0.017f

        // The plate: the folder window's colour when matched, else the
        // picked one (Default = see-through white).
        fun plateColor(match: Boolean, picked: String, windowSurface: Int): Int =
            if (match) windowSurface else LabelStyler.parseColor(picked, DEFAULT_PLATE_COLOR)

        // What an item's icon is drawn from beyond its app: a folder's or a
        // launcher action's picked icon, a shortcut's picture and its Edit.
        fun customIconKey(folder: com.supernova.launcher.data.LauncherItem): String =
            "${folder.customIconPack}/${folder.customIconName}/${folder.iconBase64?.hashCode()}/${folder.iconRaw}" +
                "/${folder.shortcutEdit?.hashCode()}/${folder.appEdit?.hashCode()}"

        // The plate's shape: the folder's own pick, "" for the icons'.
        fun plateShape(folderIconShape: String, prefs: LauncherPrefs): IconShape =
            if (folderIconShape.isEmpty()) prefs.iconShape else IconShape.fromName(folderIconShape)

        fun glassFor(prefs: LauncherPrefs): IconGlass = prefs.iconGlass

        // The thin ring on the edge of a plate of pure grey: grey on a dark
        // one, white on a light one. A tinted plate has none (0).
        fun rimColor(plate: Int): Int {
            val grey = Color.red(plate)
            if (grey != Color.green(plate) || grey != Color.blue(plate)) return 0
            return if (grey < RIM_LIGHT_FROM) RIM_DARK else RIM_LIGHT
        }

        private const val OPAQUE_ALPHA = 0xFF000000.toInt()
        private const val BASE_SIZE = 48f

        // About 1 dp, at the 48 dp base size.
        private const val RIM_WIDTH = 1f
        private const val RIM_LIGHT_FROM = 0x80
        private const val RIM_DARK = 0xFF80868B.toInt()
        private const val RIM_LIGHT = Color.WHITE
        // Stateless apart from its grain tile, which every plate can share.
        private val painter = GlassPainter()
    }
}
