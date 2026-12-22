package com.supernova.launcher.ui

import android.animation.StateListAnimator
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatImageButton
import androidx.core.content.withStyledAttributes
import androidx.core.graphics.ColorUtils
import com.google.android.material.theme.MaterialComponentsViewInflater
import com.supernova.launcher.appGraph

// A press pushes a button in a little, on top of its ripple, and swells an
// app's icon on the pages and in the lists; dock icons, folders and their
// members stay as they are. It hangs off the view's pressed state, so
// whatever ends the press - a tap, a scroll, a drag taking the gesture -
// lets it back.
//
// An icon's is on its image, not its tile: the press reaches the image from
// the tile, whose place and scale belong to the grid, drags and drops.
object PressScale {

    const val PRESSED = 0.97f

    const val ICON_PRESSED = 1.1f
    private const val BUTTON_IN_MS = 100L
    private const val BUTTON_OUT_MS = 150L
    private const val ICON_MS = 200L
    private val BUTTON = Feel(PRESSED, BUTTON_IN_MS, BUTTON_OUT_MS, Motion.OUT, Motion.OUT)
    private val ICON = Feel(ICON_PRESSED, ICON_MS, ICON_MS, AccelerateInterpolator(), DecelerateInterpolator())
    private const val RIPPLE_ALPHA = 0x33
    private const val ALPHA_SHIFT = 24
    private const val RGB = 0xFFFFFF
    private const val LIGHT_FILL = 0.4

    fun attach(view: View) = attach(view, BUTTON)

    // For an app's icon image (see above).
    fun attachIcon(view: View) = attach(view, ICON)

    // How far a press takes the view, and how it goes there and back.
    private class Feel(
        val scale: Float,
        val inMs: Long,
        val outMs: Long,
        val inCurve: TimeInterpolator,
        val outCurve: TimeInterpolator
    )

    private fun attach(view: View, feel: Feel) {
        val press = Press(view, feel)
        view.stateListAnimator = StateListAnimator().apply {
            addState(intArrayOf(android.R.attr.state_pressed, android.R.attr.state_enabled), press.Step(inward = true))
            addState(intArrayOf(), press.Step(inward = false))
        }
    }

    // Ends a press at once, on the view and all in it, for whatever is
    // about to measure it.
    fun release(view: View) {
        view.isPressed = false
        view.jumpDrawablesToCurrentState()
    }

    // The ripple for a tappable view that draws its own background, kept
    // to its corners. The scale alone would leave it with no feedback at all
    // once animations are off. color: what reads on the view; its alpha is
    // the ripple's own.
    fun ripple(color: Int, cornerRadius: Float): Drawable = RippleDrawable(
        ColorStateList.valueOf((RIPPLE_ALPHA shl ALPHA_SHIFT) or (color and RGB)),
        null,
        GradientDrawable().apply {
            this.cornerRadius = cornerRadius
            setColor(Color.WHITE)
        }
    )

    // Black or white, whichever shows on a fill of this colour.
    fun contrast(fill: Int): Int =
        if (ColorUtils.calculateLuminance(fill or Color.BLACK) > LIGHT_FILL) Color.BLACK else Color.WHITE

    fun borderlessRipple(context: Context): Drawable? {
        var ripple: Drawable? = null
        context.withStyledAttributes(attrs = intArrayOf(android.R.attr.selectableItemBackgroundBorderless)) {
            ripple = getDrawable(0)
        }
        return ripple
    }

    private class Press(private val view: View, private val feel: Feel) {

        // Taken there by a step here, so a step out has something to undo.
        private var pushed = false

        // One way of the press. The settings are read as it starts: views
        // outlive a change to them. A StateListAnimator starts the way out on
        // a view's first state, and ends its current step on every jump,
        // started or not: a step with nothing to do mustn't touch the view.
        inner class Step(private val inward: Boolean) : ValueAnimator() {
            init {
                interpolator = if (inward) feel.inCurve else feel.outCurve
                addUpdateListener { scale(it.animatedValue as Float) }
            }

            override fun start() {
                if (!inward && !pushed) return
                val prefs = view.context.appGraph.preferences.latest
                val ms = if (prefs == null) 0L else Animations.duration(prefs, if (inward) feel.inMs else feel.outMs)
                pushed = inward && ms > 0L
                if (ms > 0L) {
                    setFloatValues(view.scaleX, if (inward) feel.scale else 1f)
                    duration = ms
                    super.start()
                } else if (!inward) {
                    // Animations went off with the press still in.
                    scale(1f)
                }
            }

            override fun end() {
                if (isStarted) super.end()
            }
        }

        private fun scale(value: Float) {
            view.scaleX = value
            view.scaleY = value
        }
    }
}

// Gives every <Button> and <ImageButton> in a layout its press scale. Named
// by the themes' viewInflaterClass, so it keeps its name (proguard-rules.pro).
class PressViewInflater : MaterialComponentsViewInflater() {

    override fun createButton(context: Context, attrs: AttributeSet): AppCompatButton =
        super.createButton(context, attrs).also(PressScale::attach)

    override fun createImageButton(context: Context, attrs: AttributeSet): AppCompatImageButton =
        super.createImageButton(context, attrs).also(PressScale::attach)
}
