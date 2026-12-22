package com.supernova.launcher.ui

import android.view.View
import androidx.viewpager2.widget.ViewPager2
import com.supernova.launcher.data.SettingEnumSerializer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign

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

    // Edit mode's pages: a plain slide with a gap between them.
    fun spread(gapPx: Float) = ViewPager2.PageTransformer { page, position ->
        resetTransforms(page)
        page.translationX = position * gapPx
    }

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

    // The page is held and turns about its middle through half a turn, shrinking
    // as it goes, one face at a time: the page is out of sight once it is past
    // edge-on.
    private fun turnInPlace(page: View, position: Float, vertical: Boolean) {
        val distance = abs(position)
        hold(page, position)
        page.cameraDistance = cameraDistance(page, FLIP_CAMERA_PAGES)
        page.pivotX = page.width / 2f
        page.pivotY = page.height / 2f
        if (vertical) page.rotationX = FLIP_HALF_TURN * position else page.rotationY = FLIP_HALF_TURN * position
        page.scaleX = 1f - FLIP_SHRINK * distance
        page.scaleY = page.scaleX
        page.alpha = if (distance > 0.5f) 0f else 1f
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

    // Each page turns about its own middle, seen from a camera a page and a
    // half off, and slides a little towards the seam on top of the pager's
    // own slide. Measured on the reference, page by page, from the page resting
    // (distance 0) to the page a whole page away (1): both pages follow the
    // same curves.
    private fun cube(page: View, position: Float) {
        val distance = abs(position)
        val towardsSeam = if (position < 0) 1f else -1f
        page.cameraDistance = cameraDistance(page, CUBE_CAMERA_PAGES)
        page.pivotX = page.width / 2f
        page.pivotY = page.height / 2f
        page.rotationY = -towardsSeam * PageCurve.CUBE_ANGLE.at(distance)
        page.translationX = towardsSeam * PageCurve.CUBE_SHIFT.at(distance) * page.width
    }

    // The camera's distance in the units a view takes, from a number of page
    // widths (the camera works in 72 units an inch).
    private fun cameraDistance(page: View, pages: Float): Float =
        page.width * pages * page.resources.displayMetrics.densityDpi / CAMERA_UNITS_PER_INCH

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

    // Each page tilts about its middle and slides a little towards the seam,
    // from a camera a page off.
    private fun tablet(page: View, position: Float) {
        page.cameraDistance = cameraDistance(page, TABLET_CAMERA_PAGES)
        page.pivotX = page.width / 2f
        page.pivotY = page.height / 2f
        page.rotationY = -TABLET_ANGLE * position
        page.translationX = -TABLET_SHIFT * position * page.width
    }

    // Both pages are held and tilt a little as they cross-fade, the one leaving
    // and the one arriving alike.
    private fun revolvingDoor(page: View, position: Float) {
        val distance = abs(position)
        page.cameraDistance = cameraDistance(page, REVOLVING_CAMERA_PAGES)
        page.pivotX = page.width / 2f
        page.pivotY = page.height / 2f
        page.rotationY = REVOLVING_ANGLE * position
        page.translationX = -sign(position) * PageCurve.REVOLVING_SHIFT.at(distance) * page.width
        page.alpha = (1f - distance).pow(REVOLVING_ALPHA_POWER)
    }

    private fun flip(page: View, position: Float) = turnInPlace(page, position, vertical = false)

    private fun flipVertical(page: View, position: Float) = turnInPlace(page, position, vertical = true)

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

    private const val CUBE_CAMERA_PAGES = 1.6f
    private const val MIN_SCALE = 0.72f
    private const val MIN_ALPHA = 0.35f
    private const val FLIP_CAMERA_PAGES = 1f
    private const val FLIP_HALF_TURN = 180f
    private const val FLIP_SHRINK = 0.5f
    private const val TABLET_ANGLE = 12.2f
    private const val TABLET_SHIFT = 0.068f
    private const val TABLET_CAMERA_PAGES = 1f
    private const val REVOLVING_CAMERA_PAGES = 1f
    private const val REVOLVING_ANGLE = 19.8f
    private const val REVOLVING_ALPHA_POWER = 1.2f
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
        // angle it is turned by in degrees, and how far it has slid towards
        // the seam, as a share of its width.
        private val DISTANCES = floatArrayOf(
            0f, 0.05f, 0.1f, 0.15f, 0.2f, 0.25f, 0.3f, 0.35f, 0.4f, 0.45f, 0.5f, 0.6f, 0.7f, 0.8f, 0.9f, 1f
        )
        val CUBE_ANGLE = PageCurve(
            DISTANCES,
            floatArrayOf(0f, 8.4f, 19.8f, 28.5f, 35.2f, 41f, 45.9f, 50f, 53.4f, 56.6f, 60f, 70f, 79f, 85f, 88f, 90f)
        )
        // The revolving door's pages are held: the share of its width a page
        // is slid back by, a little under the whole slide.
        private val REVOLVING_DISTANCES = floatArrayOf(0f, 0.2f, 0.3f, 0.4f, 0.45f, 1f)
        val REVOLVING_SHIFT = PageCurve(
            REVOLVING_DISTANCES,
            floatArrayOf(0f, 0.2f, 0.296f, 0.375f, 0.404f, 0.7f)
        )
        val CUBE_SHIFT = PageCurve(
            DISTANCES,
            floatArrayOf(
                0f, 0f, 0.002f, 0.008f, 0.018f, 0.034f, 0.05f, 0.077f,
                0.098f, 0.122f, 0.142f, 0.25f, 0.35f, 0.41f, 0.46f, 0.5f
            )
        )
    }
}
