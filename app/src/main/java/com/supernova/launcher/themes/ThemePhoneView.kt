package com.supernova.launcher.themes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PorterDuff
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.dp

// A little phone wearing a theme: its home screen, its drawer or a folder
// open, laid out at the screen's width and shrunk to this view's. Behind them
// is the theme's wallpaper, or the phone's own through a hole in the window.
internal class ThemePhoneView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    enum class Scene { HOME, DRAWER, FOLDER }

    class Look(val prefs: LauncherPrefs, val sample: ThemeSample, val icons: Map<String, Drawable>)

    private val screenWidth = resources.displayMetrics.run { minOf(widthPixels, heightPixels) }
    private var look: Look? = null
    private var scene = Scene.HOME
    private var wallpaper: Bitmap? = null
    private var ownWallpaper = false

    init {
        setWillNotDraw(false)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, context.dp(RADIUS_DP).toFloat())
            }
        }
    }

    // Nothing in the phone takes a touch: the card or the list around it does.
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    fun show(scene: Scene, look: Look?, wallpaper: Bitmap?, ownWallpaper: Boolean = false) {
        this.scene = scene
        this.look = look
        this.wallpaper = wallpaper
        this.ownWallpaper = ownWallpaper
        build()
    }

    // The screen's shape, from whichever side the parent sets; the height wins
    // where it sets both ends of it (the row of three).
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val byHeight = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY
        val w = if (byHeight) (MeasureSpec.getSize(heightMeasureSpec) / RATIO).toInt()
        else MeasureSpec.getSize(widthMeasureSpec)
        val h = if (byHeight) MeasureSpec.getSize(heightMeasureSpec) else (w * RATIO).toInt()
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post(::build)
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (ownWallpaper) canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        super.dispatchDraw(canvas)
    }

    private fun build() {
        removeAllViews()
        if (width == 0 || height == 0) return
        if (!ownWallpaper) {
            addView(ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(wallpaper)
            })
        }
        val look = look ?: return
        val scale = width / screenWidth.toFloat()
        val screenHeight = (height / scale).toInt()
        val stage = FrameLayout(context).apply {
            pivotX = 0f
            pivotY = 0f
            scaleX = scale
            scaleY = scale
        }
        val screens = ThemeScreens(context, look, screenWidth)
        if (scene == Scene.DRAWER) {
            stage.addView(screens.drawer())
        } else {
            stage.addView(screens.home(screenHeight))
            if (scene == Scene.FOLDER) stage.addView(screens.openFolder())
        }
        addView(Unshrunk(context, screenWidth, screenHeight).apply { addView(stage) })
    }

    // Gives what it holds the screen's size, whatever room there is.
    private class Unshrunk(context: Context, private val w: Int, private val h: Int) : FrameLayout(context) {
        init {
            clipChildren = false
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = super.onMeasure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        )
    }

    private companion object {
        const val RADIUS_DP = 24
        const val RATIO = 1.9f
    }
}
