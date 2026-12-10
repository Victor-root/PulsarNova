package com.supernova.launcher.ui

import android.view.View
import androidx.viewpager2.widget.ViewPager2
import com.supernova.launcher.data.SettingEnumSerializer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

@kotlinx.serialization.Serializable(with = ScrollEffect.Names::class)
enum class ScrollEffect {
    NONE,
    SIMPLE,
    ZOOM,
    ACCORDION,
    FLIP,
    DEPTH,
    CUBE,
    CARD_STACK,
    TABLET,
    REVOLVING_DOOR,
    FLIP_VERTICAL,
    IN_AND_OUT,
    GLASS,
    WIPE,
    ZOOM_FADE,
    THROW;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<ScrollEffect>("ScrollEffect", entries, NONE)

    // A plain slide: the pages are not transformed.
    val isPlain get() = this == NONE || this == SIMPLE

    companion object {
        fun fromName(name: String): ScrollEffect = Names.parse(name)

        // The reference writes two names without their underscore.
        fun fromImport(raw: String?): ScrollEffect? = when (raw) {
            "CARDSTACK" -> CARD_STACK
            "ZOOMFADE" -> ZOOM_FADE
            else -> entries.firstOrNull { it.name == raw }
        }
    }
}

object PageTransformers {

    fun forEffect(effect: ScrollEffect): ViewPager2.PageTransformer? {
        val transform: (View, Float) -> Unit = when (effect) {
            ScrollEffect.NONE, ScrollEffect.SIMPLE -> return null
            ScrollEffect.ZOOM -> ::zoom
            ScrollEffect.ACCORDION -> ::accordion
            ScrollEffect.FLIP -> ::flip
            ScrollEffect.DEPTH -> ::depth
            ScrollEffect.CUBE -> ::cube
            ScrollEffect.CARD_STACK -> ::cardStack
            ScrollEffect.TABLET -> ::tablet
            ScrollEffect.REVOLVING_DOOR -> ::revolvingDoor
            ScrollEffect.FLIP_VERTICAL -> ::flipVertical
            ScrollEffect.IN_AND_OUT -> ::inAndOut
            ScrollEffect.GLASS -> ::glass
            ScrollEffect.WIPE -> ::wipe
            ScrollEffect.ZOOM_FADE -> ::zoomFade
            ScrollEffect.THROW -> ::throwAway
        }
        return ViewPager2.PageTransformer { page, position ->
            // A page a whole page or more away is out of view in a plain
            // slide, and no effect may bring it back. Home pages are see-
            // through, so one held or turned into view shows: at rest Card
            // stack kept the previous page under the one in view, and mid-
            // swipe Cube swung the page two away past edge-on, mirrored, into
            // the screen. Each effect fades or turns its pages out by then.
            //
            // And put back where a plain slide has it: at rest a neighbour is
            // last called here at exactly one page away, so it kept the
            // transform of the swipe's final frame. Under Glass that is the
            // next page held 98% over the one in view, a level above it -
            // invisible, yet taking every touch: a long-press there opened
            // edit mode, or the menu of an icon on the hidden page, whose
            // Remove took that unseen icon while the one in view stayed.
            if (abs(position) >= 1f) {
                resetTransforms(page)
                page.alpha = 0f
            } else {
                resetTransforms(page)
                transform(page, position)
            }
        }
    }

    // Transformers only restore what they themselves mutate; call this on the
    // live pages when the effect pref changes so nothing stale survives the
    // switch (a FLIP rotationX would otherwise stick under CUBE).
    fun resetTransforms(page: View) {
        page.translationX = 0f
        page.translationY = 0f
        page.translationZ = 0f
        page.scaleX = 1f
        page.scaleY = 1f
        page.rotation = 0f
        page.rotationX = 0f
        page.rotationY = 0f
        page.alpha = 1f
        // Back to the automatic centre, which follows the page's size. Set
        // by hand, a page bound before its first layout (width 0) kept its
        // pivot at the corner, and the scaling effects shrank pages into
        // their top-left.
        page.resetPivot()
        page.clipBounds = null
    }

    private fun zoom(page: View, position: Float) {
        val scale = max(MIN_SCALE, 1 - abs(position))
        page.scaleX = scale
        page.scaleY = scale
        page.alpha = max(MIN_ALPHA, 1 - abs(position))
    }

    // Pages whose slide is cancelled stay where they are; the pager's own
    // offset is position * width.
    private fun hold(page: View, position: Float) {
        page.translationX = -position * page.width
    }

    private fun accordion(page: View, position: Float) {
        page.pivotX = if (position < 0) page.width.toFloat() else 0f
        page.scaleX = 1 - abs(position)
    }

    private fun flip(page: View, position: Float) {
        page.cameraDistance = FLIP_CAMERA_DISTANCE * page.resources.displayMetrics.density
        page.pivotX = page.width / 2f
        page.pivotY = page.height / 2f
        page.rotationY = 90f * position
        page.alpha = if (abs(position) > 0.5f) 0f else 1f
    }

    private fun depth(page: View, position: Float) {
        if (position <= 0f) {
            // Outgoing page slides out normally; the incoming one rises from
            // behind it.
            page.translationX = 0f
            page.translationZ = 0f
            page.scaleX = 1f
            page.scaleY = 1f
            page.alpha = 1f
        } else {
            page.translationX = -page.width * position
            // Under the outgoing page, which the drawing order alone would
            // put it over.
            page.translationZ = -1f
            val scale = MIN_SCALE + (1 - MIN_SCALE) * (1 - abs(position))
            page.scaleX = scale
            page.scaleY = scale
            // Gone by the time it is fully behind. Held at MIN_ALPHA, the
            // next page sat over the one in view at rest, its icons a
            // faded, shrunken ghost on top.
            page.alpha = (1 - position).coerceIn(0f, 1f)
        }
    }

    // Each page turns about a point of its own that slides from the middle
    // towards the edge nearer the seam as it turns, seen from a camera a page
    // and a half off. Measured on the reference, page by page, from the page
    // resting (distance 0) to the page a whole page away (1).
    private fun cube(page: View, position: Float) {
        val distance = abs(position)
        val dpi = page.resources.displayMetrics.densityDpi
        page.cameraDistance = page.width * CUBE_CAMERA_PAGES * dpi / CAMERA_UNITS_PER_INCH
        val pivot = PageCurve.CUBE_PIVOT.at(distance)
        page.pivotX = page.width * if (position < 0) pivot else 1f - pivot
        page.pivotY = page.height / 2f
        page.rotationY = PageCurve.CUBE_ANGLE.at(distance) * if (position < 0) -1f else 1f
    }

    // The page waiting on the right of the one in view: held, shrinking and
    // fading as it moves away, under the page that slides over it.
    private fun stackBeneath(page: View, position: Float) {
        hold(page, position)
        val z = (1f - STACK_FOCUS / (STACK_FOCUS + position)) / (1f - STACK_FOCUS / (STACK_FOCUS + 1f))
        val scale = 1f - STACK_SHRINK * z
        page.scaleX = scale
        page.scaleY = scale
        page.alpha = (1f - position).pow(STACK_ALPHA_POWER)
        page.translationZ = -1f
    }

    private fun cardStack(page: View, position: Float) {
        if (position <= 0f) {
            page.translationZ = 0f
        } else {
            stackBeneath(page, position)
        }
    }

    private fun tablet(page: View, position: Float) {
        // Close enough for the tilt to read as depth: at the flips' far
        // camera a 20 degree turn only narrowed the page a little, and
        // Tablet looked like None. Measured in page widths (the camera
        // works in 72 units an inch), so a preview's small pages tilt as
        // deep as the home screen's.
        val dpi = page.resources.displayMetrics.densityDpi
        page.cameraDistance = page.width * TABLET_CAMERA_PAGES * dpi / CAMERA_UNITS_PER_INCH
        page.pivotX = page.width / 2f
        page.pivotY = page.height / 2f
        page.rotationY = -TABLET_ANGLE * position
        page.alpha = 1f
    }

    private fun revolvingDoor(page: View, position: Float) {
        // Cube's seam-edge pivot, but pages swing through the viewer's plane.
        page.cameraDistance = FLIP_CAMERA_DISTANCE * page.resources.displayMetrics.density
        page.pivotX = if (position < 0) page.width.toFloat() else 0f
        page.pivotY = page.height / 2f
        page.rotationY = -90f * position
    }

    private fun flipVertical(page: View, position: Float) {
        page.cameraDistance = FLIP_CAMERA_DISTANCE * page.resources.displayMetrics.density
        // Cancel the slide so the flip happens in place around the x axis.
        page.translationX = -position * page.width
        page.pivotX = page.width / 2f
        page.pivotY = page.height / 2f
        page.rotationX = -90f * position
        page.alpha = if (abs(position) > 0.5f) 0f else 1f
    }

    private fun inAndOut(page: View, position: Float) {
        accordion(page, position)
        page.pivotY = page.height / 2f
        page.scaleY = page.scaleX
    }

    private fun glass(page: View, position: Float) {
        val f = abs(position)
        page.translationX = -position * page.width * GLASS_LAG
        page.scaleX = 1f - GLASS_SHRINK * f
        page.scaleY = page.scaleX
        page.alpha = 1f - GLASS_FADE * f
    }

    private fun wipe(page: View, position: Float) {
        // Both pages hold still and the edge a plain slide would put between
        // them sweeps across: each shows only its own side of it. Left to
        // slide, the right-hand page pushed in over the old one going
        // forward, and pushed the old one away going back (#162). Home pages
        // are see-through, so each must be cut, not merely covered.
        page.translationX = -position * page.width
        page.translationZ = 0f
        page.alpha = 1f
        // Both sides round the same edge, so no seam or overlap between them.
        val edge = ((if (position < 0f) 1f + position else position) * page.width)
            .roundToInt().coerceIn(0, page.width)
        page.clipBounds = if (position < 0f) {
            android.graphics.Rect(0, 0, edge, page.height)
        } else {
            android.graphics.Rect(edge, 0, page.width, page.height)
        }
    }

    private fun zoomFade(page: View, position: Float) {
        hold(page, position)
        page.alpha = 1f - abs(position)
    }

    private fun throwAway(page: View, position: Float) {
        if (position <= 0f) {
            // Outgoing turns about its centre as it slides, over the incoming
            // page, which waits beneath it.
            page.rotation = THROW_ROTATION * position
            page.translationZ = 1f
        } else {
            stackBeneath(page, position)
        }
    }

    private const val CUBE_CAMERA_PAGES = 1.4f
    private const val MIN_SCALE = 0.72f
    private const val MIN_ALPHA = 0.35f
    private const val FLIP_CAMERA_DISTANCE = 12000f
    private const val TABLET_ANGLE = 20f
    private const val TABLET_CAMERA_PAGES = 1.5f
    private const val CAMERA_UNITS_PER_INCH = 72f
    private const val GLASS_SHRINK = 0.33f
    private const val GLASS_LAG = 0.07f
    private const val GLASS_FADE = 0.2f
    private const val STACK_FOCUS = 0.5f
    private const val STACK_SHRINK = 0.26f
    private const val STACK_ALPHA_POWER = 1.8f
    private const val THROW_ROTATION = 172f
}

// A piecewise linear curve through measured points.
internal class PageCurve(private val xs: FloatArray, private val ys: FloatArray) {

    fun at(x: Float): Float {
        val i = xs.indexOfLast { it <= x }.coerceIn(0, xs.size - 2)
        return ys[i] + (ys[i + 1] - ys[i]) * ((x - xs[i]) / (xs[i + 1] - xs[i])).coerceIn(0f, 1f)
    }

    companion object {
        // The cube's page, from resting (0) to a whole page away (1): the
        // angle it is turned by in degrees, and where it turns, as a share of
        // its width from the edge away from the seam.
        private val DISTANCES = floatArrayOf(0f, 0.12f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f, 0.7f, 0.8f, 0.9f, 1f)
        val CUBE_ANGLE = PageCurve(
            DISTANCES,
            floatArrayOf(0f, 16.1f, 28.3f, 42.5f, 54.4f, 63.8f, 70.5f, 75f, 79.5f, 84f, 90f)
        )
        val CUBE_PIVOT = PageCurve(
            DISTANCES,
            floatArrayOf(0.4f, 0.434f, 0.483f, 0.543f, 0.605f, 0.66f, 0.78f, 0.867f, 0.937f, 0.99f, 1f)
        )
    }
}
