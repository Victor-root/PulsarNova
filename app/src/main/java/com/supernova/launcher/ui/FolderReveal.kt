package com.supernova.launcher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import androidx.core.animation.doOnStart
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import android.view.animation.PathInterpolator
import com.supernova.launcher.R
import kotlin.math.min

// A folder's card coming out of its icon, and going back into it, as measured
// on the reference's own folder.
//
// The card is laid out as it ends up and grows from the icon's size with its
// content, which is there from the first frame; its background comes in from
// half clear. Going back, the content is gone from the first frame: the
// folder's icon alone stays in the card, which shrinks into the icon fading.
//
// card: laid out, and where it rests. content: what goes at once when it
// closes (the grid, the name).
class FolderReveal(private val card: ViewGroup, anchor: View, private val content: List<View>) {

    private val restX = card.translationX
    private var restY = card.translationY

    // The icon's centre, in the card's parent, and its size.
    private val iconX: Float
    private val iconY: Float
    private val iconPx: Float

    // The folder's icon, which the card holds alone while it closes.
    private val iconView: View?
    private var iconPicture: Drawable? = null

    // 0 in the icon, 1 the open card.
    private var progress = 0f
    private var closing = false
    private var running: ValueAnimator? = null

    // The card moves on its own until it is open.
    val isRunning: Boolean get() = running != null

    init {
        // The icon alone, not its label or the rest of its cell. A folder
        // opened from somewhere else (a search result) comes out of the
        // middle of it, at an icon's size.
        val icon: View? = anchor.findViewById(R.id.icon) ?: anchor.findViewById(R.id.appIcon)
        val from = icon ?: anchor
        val at = IntArray(2).also(from::getLocationOnScreen)
        // Where the icon is when it isn't pushed in: its press is about its
        // centre.
        val fromX = at[0] + from.width * from.scaleX / 2f
        val fromY = at[1] + from.height * from.scaleY / 2f
        iconView = icon
        val fallback = card.resources.displayMetrics.density * FALLBACK_ICON_DP
        iconPx = icon?.let { min(it.width, it.height).toFloat() }?.takeIf { it > 0f } ?: fallback
        val parentAt = IntArray(2).also((card.parent as View)::getLocationOnScreen)
        iconX = fromX - parentAt[0]
        iconY = fromY - parentAt[1]
    }

    // In the icon, for the frames before open().
    fun prepare() = apply(0f)

    fun open(durationMs: Long, onOpen: () -> Unit) {
        run(1f, durationMs, CURVE, onOpen).start()
    }

    // Back into the icon, from wherever the card is: still opening, or
    // lifted clear of the keyboard. Not started.
    fun close(durationMs: Long): Animator {
        running?.cancel()
        // Only an open card is ever lifted.
        if (progress >= 1f) restY = card.translationY
        return run(0f, durationMs, CURVE) {}.apply {
            // With its first frame, not before: the card is still whole till then.
            doOnStart {
                closing = true
                content.forEach { it.visibility = View.INVISIBLE }
                iconPicture = snapshotOfIcon()?.also { card.overlay.add(it) }
            }
        }
    }

    private fun snapshotOfIcon(): Drawable? = iconView?.takeIf { it.width > 0 && it.height > 0 }?.let { view ->
        val picture = createBitmap(view.width, view.height)
        view.draw(Canvas(picture))
        picture.toDrawable(card.resources)
    }

    private fun run(to: Float, durationMs: Long, curve: TimeInterpolator, onEnd: () -> Unit): ValueAnimator =
        ValueAnimator.ofFloat(progress, to).apply {
            duration = durationMs
            interpolator = curve
            addUpdateListener { apply(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (running === animation) running = null
                    if (!cancelled) onEnd()
                }
            })
            running = this
        }

    private fun apply(value: Float) {
        progress = value
        val side = min(card.width, card.height).coerceAtLeast(1)
        val scale = mix(min(iconPx / side, 1f), 1f, value)
        card.pivotX = card.width / 2f
        card.pivotY = card.height / 2f
        card.scaleX = scale
        card.scaleY = scale
        // From where the card rests at its size now: it resizes as apps are
        // taken out of it.
        card.translationX = mix(iconX - card.left - card.width / 2f, restX, value)
        card.translationY = mix(iconY - card.top - card.height / 2f, restY, value)
        // Half clear coming out; clear going back, after the content is.
        card.background?.alpha = ((if (closing) value else mix(HALF, 1f, value)) * FULL_ALPHA).toInt()
        iconPicture?.takeIf { closing }?.let { picture ->
            // The icon keeps its own size on the screen while the card shrinks.
            val half = (iconPx / scale / 2f).toInt()
            val centerX = card.width / 2
            val centerY = card.height / 2
            picture.setBounds(centerX - half, centerY - half, centerX + half, centerY + half)
        }
    }

    companion object {
        const val OPEN_MS = 170L
        const val CLOSE_MS = 100L

        private const val FALLBACK_ICON_DP = 48

        private const val HALF = 0.5f
        private const val FULL_ALPHA = 255

        private fun mix(from: Float, to: Float, at: Float) = from + (to - from) * at

        // Away at once and eased into place, both ways, as measured on the
        // reference's own folder: halfway in about a fifth of the time.
        private const val CURVE_X1 = 0.2f
        private val CURVE = PathInterpolator(CURVE_X1, 0f, 0f, 1f)
    }
}
