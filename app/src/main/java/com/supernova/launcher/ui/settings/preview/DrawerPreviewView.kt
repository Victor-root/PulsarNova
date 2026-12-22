package com.supernova.launcher.ui.settings.preview

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.DrawerInPlaceCurve
import com.supernova.launcher.ui.DrawerOpenCurve
import com.supernova.launcher.ui.DrawerTransition
import com.supernova.launcher.ui.Motion
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.SurfaceId

// The drawer Transition animation picker's preview (#294): a mini home page
// whose drawer opens in the chosen style, stays a moment and closes, on a
// loop. It plays the drawer's own choreography: the desktop fades and the
// sheet slides up with its content arriving late (DrawerOpenCurve), or zooms
// or fades in place (DrawerInPlaceCurve), at the launcher's durations under
// the Animation speed pref. The sheet wears the drawer's colours. Built in
// code with its icons, never from a layout.
@android.annotation.SuppressLint("ViewConstructor")
class DrawerPreviewView(
    context: Context,
    prefs: LauncherPrefs,
    icons: List<Drawable>,
    columns: Int
) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val home = MotionPreviewParts.page(context, icons, columns)
    // Everything on the sheet but the search pill, which rides its top edge:
    // the apps in another order than the home page's, so the drawer reads
    // as a list of its own, closer under the pill than a page under the
    // status bar.
    private val content = MotionPreviewParts.page(context, icons.reversed(), columns).apply {
        setPadding(paddingLeft, paddingBottom, paddingRight, paddingBottom)
    }
    private val column: LinearLayout
    private val sheet: FrameLayout
    private val speed = prefs.animationSpeed.factor
    private var transition = DrawerTransition.SLIDE_UP
    private val clock = PreviewClock(this, ::onFrame)

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val look = Styles.resolve(context, prefs).of(SurfaceId.DRAWER)
        val corner = SHEET_CORNER_DP * density
        val pill = View(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = PILL_HEIGHT_DP * density / 2
                setColor(PILL_ALPHA or (look.text and RGB))
            }
        }
        column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val side = (PILL_MARGIN_DP * density).toInt()
            addView(
                pill,
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, (PILL_HEIGHT_DP * density).toInt())
                    .apply { setMargins(side, side, side, 0) }
            )
            addView(content, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        sheet = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(corner, corner, corner, corner, 0f, 0f, 0f, 0f)
                setColor(look.surface)
            }
            addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        addView(home, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(sheet, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        draw(0f)
    }

    fun show(transition: DrawerTransition) {
        this.transition = transition
        replay()
    }

    fun replay() {
        draw(0f)
        if (isAttachedToWindow) clock.restart()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        clock.restart()
    }

    override fun onDetachedFromWindow() {
        clock.stop()
        super.onDetachedFromWindow()
    }

    private fun onFrame(elapsed: Long) {
        val slides = transition == DrawerTransition.SLIDE_UP
        val pace = if (slides) Motion.OUT else LINEAR
        val opening = scaled(if (slides) DrawerOpenCurve.SLIDE_MS else DrawerInPlaceCurve.OPEN_MS)
        val closing = scaled(if (slides) DrawerOpenCurve.SLIDE_CLOSE_MS else DrawerInPlaceCurve.CLOSE_MS)
        val closeAt = IDLE_MS + opening + HOLD_MS
        val t = elapsed % (closeAt + closing + PAUSE_MS)
        when {
            t < IDLE_MS -> draw(0f)
            t < IDLE_MS + opening -> draw(pace.getInterpolation((t - IDLE_MS) / opening.toFloat()))
            t < closeAt -> draw(1f)
            t < closeAt + closing ->
                draw(1f - pace.getInterpolation((t - closeAt) / closing.toFloat()), leaving = true)
            else -> draw(0f)
        }
    }

    private fun scaled(baseMs: Long): Long = (baseMs * speed).toLong().coerceAtLeast(1L)

    // The whole picture at open progress p, as the drawer draws it.
    private fun draw(p: Float, leaving: Boolean = false) {
        sheet.visibility = if (p > 0f) VISIBLE else INVISIBLE
        if (transition == DrawerTransition.SLIDE_UP) drawSlide(p) else drawInPlace(p, leaving)
    }

    private fun drawSlide(p: Float) {
        val travel = height.toFloat()
        home.alpha = DrawerOpenCurve.homeAlpha(p)
        home.translationY = -DrawerOpenCurve.homeShift(p) * travel
        sheet.translationY = (1f - p) * travel
        content.alpha = DrawerOpenCurve.contentAlpha(p)
        place(alpha = 1f, scale = 1f, background = 1f)
    }

    private fun drawInPlace(p: Float, leaving: Boolean) {
        val zoom = transition == DrawerTransition.ZOOM
        home.alpha = DrawerInPlaceCurve.homeAlpha(p)
        home.translationY = 0f
        sheet.translationY = 0f
        content.alpha = 1f
        place(
            alpha = DrawerInPlaceCurve.contentAlpha(p, leaving, zoom),
            scale = if (zoom) DrawerInPlaceCurve.scale(p, leaving) else 1f,
            background = DrawerInPlaceCurve.backgroundAlpha(p, leaving)
        )
    }

    private fun place(alpha: Float, scale: Float, background: Float) {
        column.alpha = alpha
        column.scaleX = scale
        column.scaleY = scale
        sheet.background.alpha = (background * OPAQUE_ALPHA).toInt()
    }

    private companion object {
        const val IDLE_MS = 700L
        const val HOLD_MS = 1000L
        const val PAUSE_MS = 300L
        const val SHEET_CORNER_DP = 16f
        const val PILL_HEIGHT_DP = 28f
        const val PILL_MARGIN_DP = 12f
        const val PILL_ALPHA = 0x24000000
        const val RGB = 0xFFFFFF
        const val OPAQUE_ALPHA = 255
        val LINEAR = LinearInterpolator()
    }
}
