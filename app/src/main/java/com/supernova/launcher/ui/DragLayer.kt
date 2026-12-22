package com.supernova.launcher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.graphics.createBitmap
import com.supernova.launcher.data.AdaptiveLayers
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

// What the drag layer carries: `drawable` drawn `width` x `height`, and the
// screen rect it is lifted from, or null for one that starts at the finger. It
// is carried at `scale`.
internal class DragPicture(
    val drawable: Drawable,
    val width: Int,
    val height: Int,
    val source: Rect?,
    val scale: Float
) {

    constructor(bitmap: Bitmap, source: Rect?, scale: Float) :
        this(OutsetPicture(bitmap, 0), bitmap.width, bitmap.height, source, scale)

    // The same, lifted from somewhere else.
    fun over(source: Rect) = DragPicture(drawable, width, height, source, scale)

    companion object {
        // An icon's, with what it draws outside itself: see iconPictureWithRoom.
        fun ofIcon(icon: Drawable, width: Int, height: Int, source: Rect?, scale: Float): DragPicture {
            val (bitmap, outset) = iconPictureWithRoom(icon, width, height)
            return DragPicture(OutsetPicture(bitmap, outset), width, height, source, scale)
        }
    }
}

// An icon's picture, `width` x `height`, with room all round for what it
// draws outside itself: a launcher icon's shadow falls past its bounds
// (ShadowedIconDrawable), and toBitmap() at the icon's own size cut it off at
// the bottom. The room is the second value.
internal fun iconPictureWithRoom(drawable: Drawable, width: Int, height: Int): Pair<Bitmap, Int> {
    val outset = (max(width, height) * ICON_PICTURE_ROOM_FRACTION).roundToInt()
    val bitmap = createBitmap(width + 2 * outset, height + 2 * outset)
    // A copy: the drawable on screen keeps its bounds.
    val copy = drawable.constantState?.newDrawable()?.mutate() ?: drawable
    val bounds = Rect(copy.bounds)
    copy.setBounds(outset, outset, outset + width, outset + height)
    copy.draw(Canvas(bitmap))
    if (copy === drawable) copy.bounds = bounds
    return bitmap to outset
}

// A tenth a side: a shadow is about 3dp past a 48dp icon.
internal const val ICON_PICTURE_ROOM_FRACTION = 0.1f

// The launcher's own drag layer, the way Launcher3 does it: a
// full-window overlay that carries a picture of the picked-up item under the
// finger. The activity feeds it the touch stream (dispatchTouchEvent swallows
// the gesture once a drag is live), reads back where the picture sits for its
// cell maths, and tells it where to settle on release. It replaces
// View.startDragAndDrop, whose cross-window shadow could neither be animated
// on pickup and drop nor let the pager flip pages under it.
class DragLayer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private var dragView: ImageView? = null
    private var pictureWidth = 0
    private var pictureHeight = 0
    // The carried icon's foreground, sliding over its background as the
    // finger moves; null for a picture in one piece.
    private var parallax: Parallax? = null
    // Where the finger holds the picture, in picture pixels: the picture keeps
    // that point under the finger, so nothing jumps at pickup.
    private var grabX = 0f
    private var grabY = 0f
    private var settling = false
    // What the settle in flight runs once its picture has landed.
    private var onSettled: (() -> Unit)? = null
    private val origin = IntArray(2)

    // True from pickup until release; false while the picture settles.
    val isDragging: Boolean get() = dragView != null && !settling

    init {
        // Touches go through to whatever is underneath: the activity routes
        // the drag gesture here itself, and the layer draws only.
        isClickable = false
        isFocusable = false
        clipChildren = false
        clipToPadding = false
    }

    // Picks up `picture` at the finger. Its source is the screen rect it was
    // drawn from (the icon image, the widget frame), so it starts exactly over
    // it; null centres it on the finger. It takes its carried size at once, or
    // over `growMs` when it was lifted from something of another size: a
    // search pill's small icon, drawn at desktop size, starts at the source's
    // size, over it. So does one taken over from a folder's own drag.
    internal fun begin(picture: DragPicture, fingerRawX: Float, fingerRawY: Float, growMs: Long) {
        cancel()
        getLocationOnScreen(origin)
        pictureWidth = picture.width
        pictureHeight = picture.height
        val scale = picture.scale
        val source = picture.source?.takeIf { it.width() > 0 && it.height() > 0 }
        if (source != null) {
            // The picture may not be the source's size (a drawer row's icon is
            // drawn at workspace size); hold the same relative point.
            grabX = (fingerRawX - source.left) / source.width() * pictureWidth
            grabY = (fingerRawY - source.top) / source.height() * pictureHeight
        } else {
            grabX = pictureWidth / 2f
            grabY = pictureHeight / 2f
        }
        grabX = grabX.coerceIn(0f, pictureWidth.toFloat())
        grabY = grabY.coerceIn(0f, pictureHeight.toFloat())
        val grows = growMs > 0 && source != null && source.width() != pictureWidth
        val startScale = if (grows) source.width() / pictureWidth.toFloat() else scale

        val view = ImageView(context).apply {
            setImageDrawable(picture.drawable)
            scaleType = ImageView.ScaleType.FIT_XY
            // What it is held by stays under the finger at any scale, and a
            // picture that takes its size at once swells round its centre.
            pivotX = if (grows) grabX else pictureWidth / 2f
            pivotY = if (grows) grabY else pictureHeight / 2f
            x = fingerRawX - origin[0] - grabX
            y = fingerRawY - origin[1] - grabY
            scaleX = startScale
            scaleY = startScale
        }
        addView(view, LayoutParams(pictureWidth, pictureHeight))
        dragView = view
        parallax = (picture.drawable as? AdaptiveLayers)?.let { Parallax(it, view) }
        if (grows) {
            view.animate().scaleX(scale).scaleY(scale)
                .setDuration(growMs).setInterpolator(DecelerateInterpolator()).start()
        }
    }

    fun moveTo(fingerRawX: Float, fingerRawY: Float) {
        val view = dragView ?: return
        if (settling) return
        val x = fingerRawX - origin[0] - grabX
        val y = fingerRawY - origin[1] - grabY
        parallax?.moved(x - view.x, y - view.y)
        view.x = x
        view.y = y
    }

    // The picture's on-screen rect, scale included. Cell maths works from this
    // rather than from the finger, so an item lands where it is seen.
    fun visualRect(): RectF? {
        val view = dragView ?: return null
        val scale = view.scaleX
        val left = origin[0] + view.x + view.pivotX * (1f - scale)
        val top = origin[1] + view.y + view.pivotY * (1f - scale)
        return RectF(left, top, left + pictureWidth * scale, top + pictureHeight * scale)
    }

    // The same at the size it will land: what a widget's cells are read from.
    fun landingRect(): RectF? = visualRect()?.apply {
        inset((width() - pictureWidth) / 2f, (height() - pictureHeight) / 2f)
    }

    // Flies the picture to `target` (screen coordinates), then removes it. It
    // takes the longer the further it goes; `speed` scales that, 0 for at once.
    fun settle(target: RectF, speed: Float, onEnd: () -> Unit) {
        val view = dragView ?: return onEnd()
        settling = true
        onSettled = onEnd
        view.animate().cancel()
        parallax?.moved(0f, 0f)
        // Re-pivot at the corner so the target is a plain position + scale.
        val current = visualRect() ?: RectF()
        view.pivotX = 0f
        view.pivotY = 0f
        view.x = current.left - origin[0]
        view.y = current.top - origin[1]
        val distance = hypot(target.centerX() - current.centerX(), target.centerY() - current.centerY())
        val durationMs = (settleMs(distance / resources.displayMetrics.density) * speed).toLong()
        if (durationMs <= 0) return finish()
        view.animate()
            .x(target.left - origin[0]).y(target.top - origin[1])
            .scaleX(if (pictureWidth > 0) target.width() / pictureWidth else 1f)
            .scaleY(if (pictureHeight > 0) target.height() / pictureHeight else 1f)
            .setDuration(durationMs).setInterpolator(SETTLE_CURVE)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = finish()
            })
            .start()
    }

    // Shrinks the picture into a point (a drop zone's centre) and removes it.
    fun consume(centerX: Float, centerY: Float, durationMs: Long, onEnd: () -> Unit) {
        val view = dragView ?: return onEnd()
        settling = true
        onSettled = onEnd
        view.animate().cancel()
        if (durationMs <= 0) return finish()
        view.animate()
            .x(centerX - origin[0] - view.pivotX).y(centerY - origin[1] - view.pivotY)
            .scaleX(CONSUME_SCALE).scaleY(CONSUME_SCALE).alpha(0f)
            .setDuration(durationMs).setInterpolator(DecelerateInterpolator())
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = finish()
            })
            .start()
    }

    // Drops the picture at once. A settle in flight ends here as if it had
    // landed, its onEnd run once and before this returns: a pickup that
    // comes while the last drop is still settling has that drop finished
    // before it starts, rather than the drop's end landing on the new drag.
    fun cancel() {
        if (dragView == null) return
        finish()
    }

    private fun finish() {
        val onEnd = onSettled
        onSettled = null
        dragView?.let {
            it.animate().setListener(null)
            it.animate().cancel()
            removeView(it)
        }
        dragView = null
        parallax = null
        settling = false
        onEnd?.invoke()
    }

    private companion object {
        const val CONSUME_SCALE = 0.25f

        // A settle's time by its distance: the longest one, and the distance
        // it is reached at.
        const val SETTLE_MAX_MS = 500f
        const val SETTLE_FULL_DP = 180f
        val SETTLE_CURVE = DecelerateInterpolator(1.5f)

        fun settleMs(distanceDp: Float): Float =
            SETTLE_MAX_MS * SETTLE_CURVE.getInterpolation((distanceDp / SETTLE_FULL_DP).coerceAtMost(1f))
    }
}

// An adaptive icon's foreground left a little behind the finger: each move
// pushes it the other way, by as much as the finger moved and no further than
// REACH_DP, and it glides there on a critically damped spring.
private class Parallax(private val layers: AdaptiveLayers, private val view: View) {

    private val reach = REACH_DP * view.resources.displayMetrics.density
    private val x = Spring()
    private val y = Spring()
    private var lastFrameMs = 0L

    private val frame = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            val seconds = (now - lastFrameMs) / MS_PER_SECOND
            lastFrameMs = now
            layers.shiftForeground(x.advance(seconds), y.advance(seconds))
            if (x.atRest && y.atRest) lastFrameMs = 0L else view.postOnAnimation(this)
        }
    }

    // The picture moved by this much.
    fun moved(dx: Float, dy: Float) {
        x.target = (-dx).coerceIn(-reach, reach)
        y.target = (-dy).coerceIn(-reach, reach)
        if (lastFrameMs != 0L || x.atRest && y.atRest) return
        lastFrameMs = SystemClock.uptimeMillis()
        view.postOnAnimation(frame)
    }

    private class Spring {
        var target = 0f
        private var value = 0f
        private var velocity = 0f

        val atRest: Boolean get() = abs(value - target) < REST_PX && abs(velocity) < REST_PX

        // The exact course of a critically damped spring, whatever the frame
        // rate.
        fun advance(seconds: Float): Float {
            val from = value - target
            val push = velocity + FREQUENCY * from
            val decay = exp(-FREQUENCY * seconds)
            value = target + (from + push * seconds) * decay
            velocity = (velocity - FREQUENCY * push * seconds) * decay
            return value
        }
    }

    private companion object {
        const val REACH_DP = 8f
        const val REST_PX = 0.5f
        const val MS_PER_SECOND = 1000f
        // The square root of the spring's stiffness, 4000.
        const val FREQUENCY = 63.2f
    }
}

// A picture with `outset` px of room round it in `bitmap` (iconPictureWithRoom):
// its size is the picture's, and it draws the room past its bounds, scaled
// with it. The drag layer doesn't clip its children, so a shadow there shows.
private class OutsetPicture(private val bitmap: Bitmap, private val outset: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val innerWidth = bitmap.width - 2 * outset
    private val innerHeight = bitmap.height - 2 * outset
    private val target = RectF()

    override fun getIntrinsicWidth(): Int = innerWidth

    override fun getIntrinsicHeight(): Int = innerHeight

    override fun draw(canvas: Canvas) {
        val scaleX = bounds.width().toFloat() / innerWidth
        val scaleY = bounds.height().toFloat() / innerHeight
        target.set(
            bounds.left - outset * scaleX, bounds.top - outset * scaleY,
            bounds.right + outset * scaleX, bounds.bottom + outset * scaleY
        )
        canvas.drawBitmap(bitmap, null, target, paint)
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
}
