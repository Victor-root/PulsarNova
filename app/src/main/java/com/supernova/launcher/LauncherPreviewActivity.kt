package com.supernova.launcher

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.addCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.ui.Motion
import kotlin.math.hypot

// The settings' full preview: the launcher itself, as the settings have just
// made it, over the page that opened it. Only to look at: a finger turns the
// home screen's pages and scrolls the drawer, and nothing opens, moves or is
// changed. Back, or the badge at the top, returns to the settings.
class LauncherPreviewActivity : LauncherActivity() {

    // What it opens on; a folder and the search window open over the home
    // screen once it is there, with their own animations.
    enum class Scene { HOME, DRAWER, FOLDER, SEARCH }

    override val previewOnly: Boolean get() = true

    private val scene by lazy {
        intent.getStringExtra(EXTRA_SCENE)?.let { name -> Scene.entries.firstOrNull { it.name == name } } ?: Scene.HOME
    }
    private lateinit var badge: TextView
    private var drawn = false
    private var entered = false
    private var staged = false
    private var pressOnBadge = false
    private var tapping = false
    private var downX = 0f
    private var downY = 0f

    private val fadeBadge = Runnable {
        badge.animate().alpha(0f).setDuration(BADGE_FADE_MS).setInterpolator(Motion.OUT).start()
    }

    // Held back until the icons are on it, so that what slides in is the
    // screen and not an empty wallpaper.
    private val firstFrame = object : ViewTreeObserver.OnPreDrawListener {
        private val deadline = android.os.SystemClock.uptimeMillis() + FIRST_FRAME_WAIT_MS

        override fun onPreDraw(): Boolean {
            val ready = drawn || android.os.SystemClock.uptimeMillis() > deadline
            if (ready) window.decorView.viewTreeObserver.removeOnPreDrawListener(this)
            return ready
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        entered = savedInstanceState != null
        window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        addBadge()
        window.decorView.viewTreeObserver.addOnPreDrawListener(firstFrame)
        onBackPressedDispatcher.addCallback(this) { backToSettings() }
    }

    // Back to the settings by bringing them over this screen rather than by
    // closing it: between two windows that show the wallpaper, a close draws
    // the wallpaper over the one coming back until its animation has ended.
    // Being the task's one instance, they take this screen off as they come.
    // (The transition asked for in the start's own options goes unheard, as
    // no activity is started.)
    @Suppress("DEPRECATION")
    private fun backToSettings() {
        startActivity(Intent(this, SettingsActivity::class.java).setAction(ACTION_BACK_FROM_PREVIEW))
        overridePendingTransition(R.anim.preview_back_in, R.anim.preview_out)
    }

    override fun onHomeDrawn() {
        if (drawn) return
        if (scene == Scene.DRAWER) openDrawerAtOnce()
        // The pages and the dock are laid out in the frame after this one.
        window.decorView.post {
            drawn = true
            window.decorView.invalidate()
            stage()
        }
    }

    override fun onEnterAnimationComplete() {
        super.onEnterAnimationComplete()
        entered = true
        stage()
    }

    private fun stage() {
        val ready = drawn && entered && !isFinishing
        if (staged || !ready) return
        staged = true
        when (scene) {
            Scene.FOLDER -> openFirstFolder()
            Scene.SEARCH -> openSearch()
            Scene.HOME, Scene.DRAWER -> Unit
        }
        badge.postDelayed(fadeBadge, BADGE_SHOWN_MS)
    }

    private fun addBadge() {
        badge = layoutInflater.inflate(R.layout.preview_badge, findViewById(android.R.id.content), false) as TextView
        badge.setOnClickListener { backToSettings() }
        addContentView(
            badge,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            )
        )
        ViewCompat.setOnApplyWindowInsetsListener(badge) { view, insets ->
            val top = insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            ).top
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = top + resources.getDimensionPixelSize(R.dimen.space_sm)
            }
            insets
        }
    }

    // Nothing under the finger is ever pressed: the list alone gets the
    // touches, as its own, so that it scrolls and settles as it always does.
    // A tap brings the badge back.
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressOnBadge = badge.alpha > 0f && badge.contains(ev)
                tapping = true
                downX = ev.x
                downY = ev.y
            }
            MotionEvent.ACTION_MOVE -> {
                val slop = ViewConfiguration.get(this).scaledTouchSlop
                if (hypot(ev.x - downX, ev.y - downY) > slop) tapping = false
            }
            MotionEvent.ACTION_UP -> if (tapping && pressOnBadge) badge.performClick() else if (tapping) showBadge()
        }
        if (!pressOnBadge) previewScroller()?.let { scroll(it, ev) }
        return true
    }

    private fun showBadge() {
        badge.removeCallbacks(fadeBadge)
        badge.animate().cancel()
        badge.alpha = 1f
        badge.postDelayed(fadeBadge, BADGE_SHOWN_MS)
    }

    private fun scroll(list: RecyclerView, ev: MotionEvent) {
        val place = IntArray(2).also(list::getLocationInWindow)
        val own = MotionEvent.obtain(ev)
        own.offsetLocation(-place[0].toFloat(), -place[1].toFloat())
        list.onTouchEvent(own)
        own.recycle()
    }

    private fun View.contains(ev: MotionEvent): Boolean =
        Rect().also(::getGlobalVisibleRect).contains(ev.x.toInt(), ev.y.toInt())

    companion object {
        // The settings coming back as they were left, not opened on a page.
        const val ACTION_BACK_FROM_PREVIEW = "com.supernova.launcher.BACK_FROM_PREVIEW"
        private const val EXTRA_SCENE = "scene"
        private const val FIRST_FRAME_WAIT_MS = 1200L
        private const val BADGE_SHOWN_MS = 2200L
        private const val BADGE_FADE_MS = 250L

        fun open(from: Activity, scene: Scene) {
            from.startActivity(
                intent(from, scene),
                ActivityOptions.makeCustomAnimation(from, R.anim.preview_in, R.anim.preview_back_out).toBundle()
            )
        }

        private fun intent(context: Context, scene: Scene): Intent =
            Intent(context, LauncherPreviewActivity::class.java).putExtra(EXTRA_SCENE, scene.name)
    }
}
