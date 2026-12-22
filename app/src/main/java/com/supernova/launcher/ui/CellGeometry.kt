package com.supernova.launcher.ui

import android.view.View
import com.supernova.launcher.data.AppCatalog
import com.supernova.launcher.data.LauncherPrefs
import kotlin.math.roundToInt

// The home screen's lengths, measured beside the launcher this one is made
// to look like, on two phones with the same backup. An icon's box is its size
// setting's, but the icon inside is shrunk as that launcher shrinks an
// adaptive icon of the phone's shape; in its cell, the box and BLOCK_EXTRA_DP
// under it for the label are centred; the grid runs down to a band for the
// dock, as tall as the dock's box, BAND_EXTRA_DP and all the lines its labels
// may take (the box and BAND_EXTRA_BARE_DP when they are off), the box
// DOCK_TOP_DP under the band's top.
internal object CellGeometry {

    const val BLOCK_EXTRA_DP = 40f
    private const val BAND_EXTRA_DP = 20f
    private const val BAND_EXTRA_BARE_DP = 16f
    private const val DOCK_TOP_DP = 7.75f
    private const val BAND_RISE_ABOVE_DEFAULT = 1.8f

    // With a bar, as measured on the reference: the bar's band is
    // BottomChrome.BAR_BAND_DP; the grid ends 83dp over the dock's band, 7dp
    // under the top of the bar's, and a bar above the dock has its bottom 23dp
    // over the dock's band. Under a bar on top the grid runs 5dp lower than
    // the dock's band starts.
    private const val GRID_OVER_BAR_BAND_DP = 83f
    private const val ABOVE_BAR_OVER_BAND_DP = 23f
    private const val GRID_OVER_TOP_BAR_DP = -5f

    // The shrink, by the shape it was worked out for.
    private var shrink: Pair<String, Float>? = null

    // The icon drawn inside its box: inset by the shrink.
    fun insetIcon(icon: View, prefs: LauncherPrefs, catalog: AppCatalog) {
        val side = icon.layoutParams?.width?.takeIf { it > 0 } ?: return
        val inset = (side * (1f - shrinkOf(prefs, catalog)) / 2f).roundToInt()
        if (icon.paddingLeft != inset || icon.paddingTop != inset) icon.setPadding(inset, inset, inset, inset)
    }

    private fun shrinkOf(prefs: LauncherPrefs, catalog: AppCatalog): Float {
        val key = "${prefs.iconShape}|${prefs.iconShapeCustom}"
        shrink?.let { (shape, value) -> if (shape == key) return value }
        return catalog.adaptiveShrink().also { shrink = key to it }
    }

    // How far the dock's height margin over its default (`lift`, signed) raises
    // the band's top, as measured: twice the margin below the default, 1.8
    // times it above, where the grid's floor stops following.
    private fun bandRise(lift: Int): Int =
        if (lift > 0) (lift * BAND_RISE_ABOVE_DEFAULT).roundToInt() else 2 * lift

    // Where the box of a dock icon starts under the band's top: the margin
    // raises the icons by it, and the band as bandRise says.
    fun dockTopPx(density: Float, lift: Int): Int =
        (DOCK_TOP_DP * density).roundToInt() + bandRise(lift) - lift

    // Whether the dock has a band of its own: a dock of its own row in
    // portrait with no search bar.
    fun onBand(
        dockEnabled: Boolean,
        dockOverlay: Boolean,
        slot: BottomChrome.BarSlot?,
        landscape: Boolean,
        sideBySide: Boolean
    ): Boolean = dockEnabled && !dockOverlay && slot == null && !landscape && !sideBySide

    // The bottom chrome: the band for a dock that has one, BottomChrome's for
    // anything else. A dock with a background is held to its band, from the
    // top of the band to where it rests. A bare dock keeps its band under a
    // search bar too: the bar takes a band of its own above the band (over the
    // dock) or under the dock, and the grid ends a little under that.
    fun layout(dockBoxPx: Int, dockLabelsDp: Float, s: BottomChrome.Spec): BottomChrome.Result {
        val chrome = BottomChrome.layout(s)
        val barred = s.slot != null && s.dockBare &&
            onBand(s.dockEnabled, s.dockOverlay, null, s.landscape, s.sideBySide)
        return if (barred || onBand(s.dockEnabled, s.dockOverlay, s.slot, s.landscape, s.sideBySide)) {
            onTheBand(chrome, dockBoxPx, dockLabelsDp, s, barred)
        } else {
            chrome
        }
    }

    private fun onTheBand(
        chrome: BottomChrome.Result,
        dockBoxPx: Int,
        dockLabelsDp: Float,
        s: BottomChrome.Spec,
        barred: Boolean
    ): BottomChrome.Result {
        val bandExtra = if (dockLabelsDp > 0) BAND_EXTRA_DP + dockLabelsDp else BAND_EXTRA_BARE_DP
        val lift = s.lift
        val bandTop = s.navInset + dockBoxPx + (bandExtra * s.density).roundToInt() + bandRise(lift)
        val dockTop = bandTop - dockTopPx(s.density, lift) + s.dockIconInset
        val indicatorHalf = (PageIndicatorView.HEIGHT_DP * s.density / 2).roundToInt()
        if (barred) return underBar(chrome, s, bandTop, dockTop - s.dockHeight, indicatorHalf)
        return BottomChrome.Result(
            dockBottom = if (s.dockBare) dockTop - s.dockHeight else chrome.dockBottom,
            dockHeight = if (s.dockBare) 0 else dockTop - chrome.dockBottom,
            barBottom = chrome.barBottom,
            arrowBottom = chrome.arrowBottom,
            indicatorBottom = bandTop - indicatorHalf,
            pagerBottom = bandTop
        )
    }

    // A bare dock on its band with a bar: the bar's band is added over the
    // dock's, or under the dock, which rises by it.
    private fun underBar(
        chrome: BottomChrome.Result,
        s: BottomChrome.Spec,
        bandTop: Int,
        bandDockBottom: Int,
        indicatorHalf: Int
    ): BottomChrome.Result {
        fun dp(value: Float) = (value * s.density).roundToInt()
        val pagerBottom = bandTop + dp(
            when (s.slot) {
                BottomChrome.BarSlot.TOP -> GRID_OVER_TOP_BAR_DP
                else -> GRID_OVER_BAR_BAND_DP
            }
        )
        val below = s.slot == BottomChrome.BarSlot.BELOW_DOCK
        return BottomChrome.Result(
            dockBottom = bandDockBottom + if (below) dp(BottomChrome.BAR_BAND_DP.toFloat()) else 0,
            barBottom = when (s.slot) {
                BottomChrome.BarSlot.ABOVE_DOCK -> bandTop + dp(ABOVE_BAR_OVER_BAND_DP)
                else -> chrome.barBottom
            },
            arrowBottom = chrome.arrowBottom,
            indicatorBottom = pagerBottom - indicatorHalf,
            pagerBottom = pagerBottom
        )
    }

    // Where an icon's box starts under its cell's top, on a canvas `height`
    // tall: the box and its label centred in the cell, by the cell's own scale;
    // shrunk to a short cell, they start at its top.
    fun inCell(params: WorkspaceCanvas.IconParams, height: Int, density: Float): Float {
        val fit = params.fit
        val box = params.fitIconPx.takeIf { it > 0 } ?: fit?.boxPx ?: 0
        val scale = if (fit == null || fit.boxPx <= 0) 1f else box / fit.boxPx.toFloat()
        val label = if (fit?.labelPx == 0) 0f else BLOCK_EXTRA_DP * density * scale
        val centred = (height.toFloat() / params.rows - box - label) / 2
        return if (scale < 1f) maxOf(0f, centred) else centred
    }

    // The top of an icon's tile, `padTop` over its box.
    fun iconTop(params: WorkspaceCanvas.IconParams, height: Int, padTop: Int, density: Float): Int {
        val cellTop = params.centerY * height - height.toFloat() / params.rows / 2
        return (cellTop + inCell(params, height, density)).roundToInt() - padTop
    }
}
