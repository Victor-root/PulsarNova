package com.supernova.launcher.ui

import android.animation.ValueAnimator
import android.graphics.PointF
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.WorkspaceGeometry
import kotlin.math.hypot

// A page's items stepped aside for what is about to land, before it does: the
// ones in the way slide to their new cells and rock there, leaning back
// towards where they came from, until the drop or until the hover moves on.
//
// Only the translation moves; the model stays untouched until the drop.
internal class ReorderPreview(private val prefs: () -> LauncherPrefs) {

    private var canvas: ViewGroup? = null
    private val motions = HashMap<View, ValueAnimator>()

    // On this page, the items these moves shift (by cells) aside, and any
    // other back in its place.
    fun show(canvas: ViewGroup, moves: List<WorkspaceGeometry.ReorderMove>) {
        if (this.canvas !== canvas) clear(animate = true)
        this.canvas = canvas
        val current = prefs()
        val cellW = cellSize(canvas.width, current.gridCols)
        val cellH = cellSize(canvas.height, current.gridRows)
        shift(canvas, moves.associate { it.itemId to PointF(it.dCellX * cellW.toFloat(), it.dCellY * cellH.toFloat()) })
    }

    fun clear(animate: Boolean) {
        canvas?.let { shift(it, emptyMap(), animate) }
        canvas = null
    }

    // Set where the preview put them, until the page is bound again: what is
    // saved has them there.
    fun hold() {
        motions.toMap().forEach { (child, motion) ->
            motion.cancel()
            (child.getTag(R.id.tag_preview_target) as? PointF)?.let {
                child.translationX = it.x
                child.translationY = it.y
            }
        }
        motions.clear()
        canvas = null
    }

    // Deltas are applied RELATIVE to each child's resting translation, the
    // base captured the first time the preview moves it. The canvas lays
    // icons out on their point and widgets on their cells, so that rest is
    // zero after a bind - but the base, not zero, is what a revert returns to.
    private fun shift(canvas: ViewGroup, offsets: Map<String, PointF>, animate: Boolean = true) {
        for (i in 0 until canvas.childCount) {
            val child = canvas.getChildAt(i)
            val delta = offsets[child.getTag(R.id.tag_item_id) as? String]
            val storedBase = child.getTag(R.id.tag_preview_base) as? PointF
            // Never touched by the preview and not shifting now: leave it
            // alone rather than trusting translation zero to be its home.
            if (delta == null && storedBase == null) continue
            val base = storedBase
                ?: PointF(child.translationX, child.translationY).also { child.setTag(R.id.tag_preview_base, it) }
            val target = PointF(base.x + (delta?.x ?: 0f), base.y + (delta?.y ?: 0f))
            move(child, base, target, animate && Animations.enabled(prefs()))
        }
    }

    private fun move(child: View, base: PointF, target: PointF, animate: Boolean) {
        val held = child.getTag(R.id.tag_preview_target)
        if (held == target && animate) return
        child.setTag(R.id.tag_preview_target, target)
        motions.remove(child)?.cancel()
        if (!animate) {
            child.translationX = target.x
            child.translationY = target.y
            return
        }
        val from = PointF(child.translationX, child.translationY)
        run(child, Animations.duration(prefs(), SLIDE_MS), from, target).addListener(
            object : android.animation.AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (!cancelled && target != base) rock(child, base, target) else motions.remove(child, animation)
                }
            }
        )
    }

    private fun rock(child: View, base: PointF, target: PointF) {
        val distance = hypot(base.x - target.x, base.y - target.y)
        val lean = child.resources.displayMetrics.density * LEAN_DP / distance.coerceAtLeast(1f)
        val leaning = PointF(target.x + (base.x - target.x) * lean, target.y + (base.y - target.y) * lean)
        run(child, Animations.duration(prefs(), ROCK_MS), target, leaning).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
    }

    private fun run(child: View, durationMs: Long, from: PointF, to: PointF): ValueAnimator =
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = AccelerateDecelerateInterpolator()
            val held = child.getTag(R.id.tag_preview_target)
            addUpdateListener {
                // Bound again since: the page has placed it itself.
                if (child.getTag(R.id.tag_preview_target) !== held) return@addUpdateListener cancel()
                val t = it.animatedValue as Float
                child.translationX = from.x + (to.x - from.x) * t
                child.translationY = from.y + (to.y - from.y) * t
            }
            motions[child] = this
            start()
        }

    private companion object {
        const val SLIDE_MS = 150L
        const val ROCK_MS = 300L
        const val LEAN_DP = 7.3f
    }
}
