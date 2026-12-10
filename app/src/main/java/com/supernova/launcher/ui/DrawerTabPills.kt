package com.supernova.launcher.ui

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.google.android.material.tabs.TabLayout

// The Pills tab type: a rounded chip per tab, the selected one filled with
// the accent and the others on a darker shade. The bar's tabs share its width
// while they fit and scroll once they don't; a lone tab is half the bar wide.
internal object DrawerTabPills {
    private const val RADIUS_DP = 14f
    private const val GAP_DP = 8
    private const val EDGE_DP = 13
    private const val MIN_WIDTH_DP = 88
    private const val HEIGHT_DP = 40
    private const val BELOW_DP = 24
    private const val BAR_DP = HEIGHT_DP + BELOW_DP
    private const val TEXT_SP = 15f
    private const val IDLE_SHADE = 0x70
    private const val IDLE_TEXT_ALPHA = 0x82

    fun style(tabs: TabLayout, accent: Int, text: Int) {
        val density = tabs.resources.displayMetrics.density
        val edge = (EDGE_DP * density).toInt() - (GAP_DP * density).toInt() / 2
        tabs.setSelectedTabIndicatorColor(Color.TRANSPARENT)
        tabs.setSelectedTabIndicator(null)
        tabs.layoutParams = tabs.layoutParams.apply {
            height = (BAR_DP * density).toInt()
            (this as? ViewGroup.MarginLayoutParams)?.apply {
                marginStart = edge
                marginEnd = edge
            }
        }
        tabs.tabGravity = TabLayout.GRAVITY_FILL
        tabs.setTabTextColors(ColorUtils.setAlphaComponent(text, IDLE_TEXT_ALPHA), readableOn(accent))
        for (i in 0 until tabs.tabCount) tabs.getTabAt(i)?.view?.let { decorate(it, accent) }
        fit(tabs)
    }

    // Tabs that all fit share the width, others scroll at their own width. A
    // lone tab is a chip of half the bar, so it stays scrollable.
    fun fit(tabs: TabLayout) {
        val density = tabs.resources.displayMetrics.density
        val margins = (tabs.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.marginStart + it.marginEnd } ?: 0
        val room = (tabs.width.takeIf { it > 0 } ?: tabs.resources.displayMetrics.widthPixels) - margins
        val needed = tabs.tabCount * ((MIN_WIDTH_DP + GAP_DP) * density).toInt()
        val lone = tabs.tabCount == 1
        tabs.tabMode = if (needed <= room && !lone) TabLayout.MODE_FIXED else TabLayout.MODE_SCROLLABLE
        if (lone) tabs.getTabAt(0)?.view?.minimumWidth = (room + (GAP_DP * density).toInt()) / 2
    }

    // Every tab view, as a tab is added or the accent changes: TabLayout
    // pools views, so a view is dressed again each time.
    fun decorate(view: View, accent: Int) {
        val density = view.resources.displayMetrics.density
        val radius = RADIUS_DP * density
        val half = (GAP_DP * density).toInt() / 2
        fun chip(color: Int) = InsetDrawable(
            GradientDrawable().apply {
                cornerRadius = radius
                setColor(color)
            },
            half, 0, half, (BELOW_DP * density).toInt()
        )
        val chips = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_selected), chip(accent))
            addState(intArrayOf(), chip(ColorUtils.setAlphaComponent(Color.BLACK, IDLE_SHADE)))
        }
        val text = view.findViewById<TextView>(android.R.id.text1)
        val dressed = view.background as? Pills
        val stock = dressed?.stock ?: Stock(view.background, view.minimumHeight, view.minimumWidth, text?.textSize)
        view.background = Pills(chips, stock)
        view.minimumHeight = (BAR_DP * density).toInt()
        view.minimumWidth = ((MIN_WIDTH_DP + GAP_DP) * density).toInt()
        text?.setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
    }

    // Back to the tab view the bar made, for a style that is not Pills.
    fun undress(tabs: TabLayout) {
        tabs.tabMode = TabLayout.MODE_SCROLLABLE
        tabs.layoutParams = tabs.layoutParams.apply {
            height = ViewGroup.LayoutParams.WRAP_CONTENT
            (this as? ViewGroup.MarginLayoutParams)?.apply {
                marginStart = 0
                marginEnd = 0
            }
        }
        for (i in 0 until tabs.tabCount) {
            val view = tabs.getTabAt(i)?.view ?: continue
            (view.background as? Pills)?.let { restore(view, it.stock) }
        }
    }

    private fun restore(view: View, stock: Stock) {
        view.background = stock.background
        view.minimumHeight = stock.minHeight
        view.minimumWidth = stock.minWidth
        val text = view.findViewById<TextView>(android.R.id.text1)
        stock.textSize?.let { text?.setTextSize(TypedValue.COMPLEX_UNIT_PX, it) }
    }

    private class Stock(val background: Drawable?, val minHeight: Int, val minWidth: Int, val textSize: Float?)

    // The chips under the bar's own ripple.
    private class Pills(chips: Drawable, val stock: Stock) :
        LayerDrawable(listOfNotNull(chips, stock.background).toTypedArray())

    private fun readableOn(background: Int): Int {
        val onBlack = ColorUtils.calculateContrast(Color.BLACK, background)
        val onWhite = ColorUtils.calculateContrast(Color.WHITE, background)
        return if (onBlack >= onWhite) Color.BLACK else Color.WHITE
    }
}
