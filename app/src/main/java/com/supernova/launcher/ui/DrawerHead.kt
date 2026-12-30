package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView

// What stands over the drawer's list on every tab: the top rows, which go up
// with the list, then the tab bar when it is at the top, which stops under
// the search field and stays there. The list keeps its height free at its own
// top, and a drag that starts on the rows scrolls the list.
@SuppressLint("ViewConstructor") // Made by code alone.
internal class DrawerHead(
    context: Context,
    private val list: RecyclerView,
    // Whether a gesture fed to the list is now the list's (a scroll, a swipe
    // to the next tab).
    private val listHasGesture: () -> Boolean
) : LinearLayout(context) {

    // What scrolls away.
    val rows: LinearLayout = LinearLayout(context).apply {
        orientation = VERTICAL
        clipChildren = false
    }

    // Where the head starts, down from the top of the list's room.
    private var restTop = 0

    // The room under the tabs that apps scroll through before they reach the
    // bar's rule; 0 for a bar without one.
    private var underBar = 0
    private val rulePaint = Paint()
    private var ruleColor = 0
    private val ruleHeight = dp(RULE_DP)

    // How far the list scrolls before nothing more of the head goes up.
    val collapse: Int get() = if (hasBar) rows.height - rows.paddingTop else 0

    private val hasBar: Boolean get() = (1 until childCount).any { getChildAt(it).isVisible }

    // Under this line of the list's room, the list shows; 0 with no bar.
    private val listTop: Int get() = if (hasBar) restTop + height - collapse - underBar else 0

    init {
        orientation = VERTICAL
        clipChildren = false
        setWillNotDraw(false)
        addView(rows, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun place(restTop: Int, underBar: Int, text: Int) {
        this.restTop = restTop
        this.underBar = underBar
        ruleColor = text
        follow()
    }

    // Up with the list, as far as it goes.
    fun follow() {
        val offset = list.computeVerticalScrollOffset()
        val moved = if (hasBar) offset.coerceAtMost(collapse) else offset
        translationY = (restTop - moved).toFloat()
        // Rows on their way out end at the search field, and are gone once the
        // bar has stopped under it.
        val left = if (hasBar) rows.height - 2 * (collapse - moved) else 0
        val cut = maxOf(moved - restTop, left)
        clipBounds = if (cut > 0) Rect(0, cut, list.width, height) else null
        val shown = (offset.toFloat() / dp(RULE_FADE_DP)).coerceIn(0f, 1f)
        rulePaint.color = ColorUtils.setAlphaComponent(ruleColor, (RULE_ALPHA * shown).toInt())
        clipUnder(list)
        invalidate()
    }

    // Cuts a list off where the bar hides it. `sides`: what a page effect
    // under way left of its width.
    fun clipUnder(view: View, sides: Rect? = null) {
        if (listTop <= 0) {
            view.clipBounds = sides
            return
        }
        view.clipBounds = Rect(sides?.left ?: 0, listTop, sides?.right ?: view.width, view.height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (underBar <= 0 || !hasBar) return
        val middle = (height - underBar).toFloat()
        canvas.drawRect(0f, middle - ruleHeight / 2f, width.toFloat(), middle + ruleHeight / 2f, rulePaint)
    }

    // --- Touches on the rows ---

    private var feeding = false
    private var stolen = false

    // An icon that took the gesture for itself (its menu, a drag) keeps it.
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (disallowIntercept && feeding && !stolen) stopFeeding()
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    private fun stopFeeding() {
        feeding = false
        val now = android.os.SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        list.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) return press(ev)
        if (feeding) {
            feed(ev)
            if (!stolen && listHasGesture()) takeFromRows(ev)
        }
        return stolen || super.dispatchTouchEvent(ev)
    }

    // Not taken by the rows, the press goes on to the list under them.
    private fun press(ev: MotionEvent): Boolean {
        stolen = false
        feeding = false
        val handled = super.dispatchTouchEvent(ev)
        feeding = handled && ev.y < rows.height
        if (feeding) feed(ev)
        return handled
    }

    private fun takeFromRows(ev: MotionEvent) {
        stolen = true
        val cancel = MotionEvent.obtain(ev)
        cancel.action = MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    // In the list's own coordinates.
    private fun feed(ev: MotionEvent) {
        val room = list.parent as? ViewGroup ?: return
        val copy = MotionEvent.obtain(ev)
        copy.offsetLocation(x - room.x - list.x, y - room.y - list.y)
        list.dispatchTouchEvent(copy)
        copy.recycle()
    }

    private companion object {
        const val RULE_DP = 2
        const val RULE_ALPHA = 0x3C
        const val RULE_FADE_DP = 96
    }
}
