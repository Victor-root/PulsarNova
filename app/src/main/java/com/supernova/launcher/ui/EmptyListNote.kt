package com.supernova.launcher.ui

import android.graphics.Canvas
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.withTranslation
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.R

// A line in the middle of a list that has nothing to show, faint.
class EmptyListNote(private val list: RecyclerView) : RecyclerView.ItemDecoration() {

    private val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        textSize = list.resources.getDimension(R.dimen.text_secondary)
    }
    private val side = list.resources.getDimensionPixelSize(R.dimen.space_lg)

    var text: String? = null
        set(value) {
            if (field == value) return
            field = value
            list.contentDescription = value
            list.invalidate()
        }

    init {
        list.addItemDecoration(this)
    }

    fun setColor(color: Int) {
        paint.color = (ALPHA shl ALPHA_SHIFT) or (color and RGB)
        list.invalidate()
    }

    override fun onDrawOver(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val line = text ?: return
        val width = parent.width - 2 * side
        if (state.itemCount > 0 || width <= 0) return
        val layout = StaticLayout.Builder.obtain(line, 0, line.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        canvas.withTranslation(side.toFloat(), (parent.height - layout.height) / 2f) {
            layout.draw(this)
        }
    }

    private companion object {
        const val ALPHA = 0xB3
        const val ALPHA_SHIFT = 24
        const val RGB = 0xFFFFFF
    }
}
