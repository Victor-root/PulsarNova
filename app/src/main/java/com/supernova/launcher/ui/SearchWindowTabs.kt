package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.supernova.launcher.R
import com.supernova.launcher.data.SearchWindowTab

// The search window's tabs. Each is as wide as its label, the room left over
// shared out evenly between them so the strip spans the window, with a bar
// under the selected one.
class SearchWindowTabs @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    var onSelected: (SearchWindowTab) -> Unit = {}
    var selectedTab = SearchWindowTab.RECENT
        private set

    private val density = resources.displayMetrics.density
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labels = SearchWindowTab.entries.associateWith { tab ->
        TextView(context).apply {
            setText(labelOf(tab))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, LABEL_SP)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = true
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, 0, 0, (LIFT_DP * density).toInt())
            setOnClickListener { select(tab, notify = true) }
        }
    }
    private var textColor = 0
    private var dimColor = 0

    init {
        orientation = HORIZONTAL
        setWillNotDraw(false)
        labels.values.forEach { addView(it, LayoutParams(0, LayoutParams.MATCH_PARENT)) }
    }

    fun setColors(text: Int, accent: Int) {
        textColor = text
        dimColor = (DIM_ALPHA shl ALPHA_SHIFT) or (text and RGB)
        bar.color = accent
        paintLabels()
        invalidate()
    }

    fun select(tab: SearchWindowTab, notify: Boolean = false) {
        if (tab == selectedTab && !notify) return
        selectedTab = tab
        paintLabels()
        invalidate()
        if (notify) onSelected(tab)
    }

    private fun paintLabels() {
        labels.forEach { (tab, label) -> label.setTextColor(if (tab == selectedTab) textColor else dimColor) }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val own = labels.values.map { label ->
            label.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
            label.measuredWidth
        }
        val spare = ((width - own.sum()) / (2 * own.size)).coerceAtLeast(0)
        labels.values.zip(own).forEach { (label, text) -> label.layoutParams.width = text + 2 * spare }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val selected = labels.getValue(selectedTab)
        canvas.drawRect(
            selected.left.toFloat(), height - BAR_DP * density, selected.right.toFloat(), height.toFloat(), bar
        )
    }

    private fun labelOf(tab: SearchWindowTab): Int = when (tab) {
        SearchWindowTab.FREQUENT -> R.string.search_tab_frequent
        SearchWindowTab.RECENT -> R.string.search_tab_recent
        SearchWindowTab.NEW_UPDATED -> R.string.search_tab_new_updated
    }

    private companion object {
        const val LABEL_SP = 13f
        const val BAR_DP = 3f
        // The labels sit a little above the middle of the row, clear of the bar.
        const val LIFT_DP = 4f
        const val DIM_ALPHA = 0x80
        const val ALPHA_SHIFT = 24
        const val RGB = 0xFFFFFF
    }
}

// What a tab says while it has no app to show; null: it is never empty for long.
val SearchWindowTab.emptyText: Int?
    get() = when (this) {
        SearchWindowTab.FREQUENT -> R.string.search_tab_frequent_empty
        SearchWindowTab.RECENT -> R.string.search_tab_recent_empty
        SearchWindowTab.NEW_UPDATED -> null
    }
