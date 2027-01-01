package com.supernova.launcher.ui

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import com.google.android.material.snackbar.Snackbar

// The bar that offers to take a change back: a small white pill in the middle
// of the screen, over the dock, its action in the accent. A longer message
// widens it.
object UndoBar {
    private const val MIN_WIDTH_DP = 216
    private const val SIDE_DP = 16
    private const val HEIGHT_DP = 48
    private const val RADIUS_DP = 16
    private const val BOTTOM_DP = 30
    private const val TEXT_SP = 14f
    private const val TEXT_COLOR = 0xFF212121.toInt()

    fun style(bar: Snackbar, accent: Int): Snackbar {
        val density = bar.view.resources.displayMetrics.density
        bar.view.background = GradientDrawable().apply {
            cornerRadius = RADIUS_DP * density
            setColor(Color.WHITE)
        }
        bar.view.minimumHeight = (HEIGHT_DP * density).toInt()
        bar.view.minimumWidth = (MIN_WIDTH_DP * density).toInt()
        bar.view.layoutParams = placed(bar.view.layoutParams, density)
        bar.setActionTextColor(accent)
        bar.view.findViewById<TextView>(com.google.android.material.R.id.snackbar_text)?.apply {
            setTextColor(TEXT_COLOR)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
        }
        bar.view.findViewById<TextView>(com.google.android.material.R.id.snackbar_action)?.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            minWidth = 0
            setPaddingRelative(0, paddingTop, 0, paddingBottom)
        }
        return bar
    }

    private fun placed(params: ViewGroup.LayoutParams, density: Float): ViewGroup.LayoutParams {
        val side = (SIDE_DP * density).toInt()
        val gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        val bottom = (BOTTOM_DP * density).toInt()
        return when (params) {
            is CoordinatorLayout.LayoutParams -> params.apply {
                width = ViewGroup.LayoutParams.WRAP_CONTENT
                this.gravity = gravity
                setMargins(side, topMargin, side, bottom)
            }
            is FrameLayout.LayoutParams -> params.apply {
                width = ViewGroup.LayoutParams.WRAP_CONTENT
                this.gravity = gravity
                setMargins(side, topMargin, side, bottom)
            }
            else -> params
        }
    }
}
