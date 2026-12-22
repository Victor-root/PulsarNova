package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.LinearLayout

// An app's or a folder's tile: a folder's says when a finger is on it.
class IconTileLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    // A folder's: true as a finger lands on it, false as it lifts or a
    // scroll takes the touch. It gets the card's views ready (FolderParts).
    var onTouched: ((down: Boolean) -> Unit)? = null

    // The press and the click stay View's own.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val handled = super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (handled && isClickable) onTouched?.invoke(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onTouched?.invoke(false)
        }
        return handled
    }
}
