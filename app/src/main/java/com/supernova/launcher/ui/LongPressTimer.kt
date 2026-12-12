package com.supernova.launcher.ui

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.graphics.Rect
import com.supernova.launcher.widget.SupernovaWidgetHostView
import kotlin.math.hypot

// How long a press is held before it is a long press: the delay chosen in
// Settings, or the system's touch and hold delay while none is.
object LongPressDelay {
    @Volatile
    var ms: Int = 0

    fun timeoutMs(): Long = if (ms > 0) ms.toLong() else ViewConfiguration.getLongPressTimeout().toLong()
}

// Long presses at the delay chosen in Settings. A view only knows the
// system's delay, so for the press that has just landed the view that would
// be long-clicked is told not to be, and is long-clicked here instead once
// the finger has been still for the delay. Fed every touch of the
// launcher's windows (LiveDragController.routeGesture), before any view
// sees it. With no delay chosen it does nothing and the system's runs.
class LongPressTimer {

    private val handler = Handler(Looper.getMainLooper())
    private var held: View? = null
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private val rect = Rect()

    private val fire = Runnable {
        val view = held ?: return@Runnable
        held = null
        view.isLongClickable = true
        if (view.isPressed && view.isAttachedToWindow && view.performLongClick()) cancelPress(view)
    }

    fun onTouch(ev: MotionEvent, root: View?, delayMs: Int) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> start(ev, root, delayMs)
            MotionEvent.ACTION_MOVE -> {
                val slop = held?.let { ViewConfiguration.get(it.context).scaledTouchSlop } ?: return
                if (hypot(ev.x - downX, ev.y - downY) > slop) release()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> release()
        }
    }

    private fun start(ev: MotionEvent, root: View?, delayMs: Int) {
        release()
        if (delayMs <= 0 || root == null) return
        val view = handlerAt(root, ev.x.toInt(), ev.y.toInt())?.takeIf { it.isLongClickable } ?: return
        held = view
        view.isLongClickable = false
        downX = ev.x
        downY = ev.y
        downTime = ev.downTime
        handler.postDelayed(fire, delayMs.toLong())
    }

    private fun release() {
        handler.removeCallbacks(fire)
        held?.isLongClickable = true
        held = null
    }

    // The view that takes a press at this point: the topmost, deepest one
    // that is clickable. A widget's host keeps time by itself.
    private fun handlerAt(view: View, x: Int, y: Int): View? {
        val under = view.visibility == View.VISIBLE && view !is SupernovaWidgetHostView &&
            view.getGlobalVisibleRect(rect) && rect.contains(x, y)
        if (!under) return null
        val inside = (view as? ViewGroup)?.let { group ->
            (group.childCount - 1 downTo 0).firstNotNullOfOrNull { handlerAt(group.getChildAt(it), x, y) }
        }
        return inside ?: view.takeIf { it.isClickable || it.isLongClickable }
    }

    // The press is spent on the long press: the view lets go, so that the
    // lift is not a tap.
    private fun cancelPress(view: View) {
        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(downTime, now, MotionEvent.ACTION_CANCEL, downX, downY, 0)
        view.dispatchTouchEvent(cancel)
        cancel.recycle()
    }
}
