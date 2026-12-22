package com.supernova.launcher.ui

import kotlin.math.roundToInt

// The home screen's lengths, measured beside the launcher this one is made
// to look like, on two phones with the same backup. An icon's box is its size
// setting's, but the icon inside is shrunk as that launcher shrinks an
// adaptive icon of the phone's shape; in its cell, the box and the room under
// it for the label's lines are centred; the grid runs down to a band for the
// dock, as tall as the dock's box, BAND_EXTRA_DP and all the lines its labels
// may take (the box and BAND_EXTRA_BARE_DP when they are off), the box
// DOCK_TOP_DP under the band's top.
internal object CellGeometry {

    // Under an icon's box, for its two lines of label at the default size.
    const val BLOCK_EXTRA_DP = 40f
    // The same from the label's own room, whatever its lines and size.
    private const val LABEL_SHARE = 1.1f
    private const val LABEL_EXTRA_DP = 6.67f
    private const val BAND_EXTRA_DP = 20f
    private const val BAND_EXTRA_BARE_DP = 16f
    private const val DOCK_TOP_DP = 7.75f
    private const val BAND_RISE_ABOVE_DEFAULT = 1.8f
    private const val BAR_ICON_SHARE = 0.905f

    // With a bar, as measured on the reference: the bar's band is
    // BottomChrome.BAR_BAND_DP, on top of the dock's; a bar above the dock has
    // its bottom 23dp over the dock's band. Under a bar on top the grid runs
    // 5dp lower than the dock's band starts.
    private const val ABOVE_BAR_OVER_BAND_DP = 23f
    private const val GRID_OVER_TOP_BAR_DP = -5f

    // How far the dock's height margin over its default (`lift`, signed) raises
    // the band's top, as measured: twice the margin below the default, 1.8
    // times it above, where the grid's floor stops following.
    private fun bandRise(lift: Int): Int =
        if (lift > 0) (lift * BAND_RISE_ABOVE_DEFAULT).roundToInt() else 2 * lift

    // Where the box of a dock icon starts under the band's top: the margin
    // raises the icons by it, and the band as bandRise says.
    private fun dockTopPx(density: Float, lift: Int): Int =
        (DOCK_TOP_DP * density).roundToInt() + bandRise(lift) - lift

    // The bottom chrome: the band for a dock of its own row in portrait,
    // BottomChrome's for anything else. The dock keeps its band under a search
    // bar too: the bar takes a band of its own above it or under the dock, and
    // the grid ends over both. An overlay dock stands where the band
    // has it, and the grid runs under it.
    fun layout(dockBoxPx: Int, dockLabelsDp: Float, s: BottomChrome.Spec): BottomChrome.Result {
        val chrome = BottomChrome.layout(s)
        if (!s.dockEnabled || s.landscape) return chrome
        val band = onTheBand(chrome, dockBoxPx, dockLabelsDp, s).overArrow(s)
        return if (s.dockOverlay) band.withFloor(chrome.pagerBottom) else band
    }

    // The search bar beside the dock runs from its first icon to its last, as
    // drawn, a pixel over at each end: how far in from the dock's own room.
    fun barInsetPx(dockBoxPx: Int, slotPx: Int, density: Float): Int =
        ((slotPx - dockBoxPx * BAR_ICON_SHARE) / 2 - density).roundToInt().coerceAtLeast(0)

    // The dock's band over the navigation bar.
    fun dockBandPx(dockBoxPx: Int, dockLabelsDp: Float, lift: Int, density: Float): Int {
        val extra = if (dockLabelsDp > 0) BAND_EXTRA_DP + dockLabelsDp else BAND_EXTRA_BARE_DP
        return dockBoxPx + (extra * density).roundToInt() + bandRise(lift)
    }

    private fun BottomChrome.Result.withFloor(floor: Int) =
        BottomChrome.Result(dockBottom, barBottom, arrowBottom, indicatorBottom, floor)

    private fun onTheBand(
        chrome: BottomChrome.Result,
        dockBoxPx: Int,
        dockLabelsDp: Float,
        s: BottomChrome.Spec
    ): BottomChrome.Result {
        val lift = s.dockLift
        val bandTop = s.navInset + dockBandPx(dockBoxPx, dockLabelsDp, lift, s.density)
        val dockTop = bandTop - dockTopPx(s.density, lift) + s.dockIconInset
        val indicatorHalf = (PageIndicatorView.HEIGHT_DP * s.density / 2).roundToInt()
        if (s.slot != null) return underBar(chrome, s, bandTop, dockTop - s.dockHeight, indicatorHalf)
        return BottomChrome.Result(
            dockBottom = dockTop - s.dockHeight,
            barBottom = chrome.barBottom,
            arrowBottom = chrome.arrowBottom,
            indicatorBottom = bandTop - indicatorHalf,
            pagerBottom = bandTop
        )
    }

    // A dock on its band with a bar: the bar's band is added over the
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
                else -> BottomChrome.BAR_BAND_DP.toFloat()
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
        val label = when (val room = fit?.labelPx) {
            null -> BLOCK_EXTRA_DP * density * scale
            0 -> 0f
            else -> (room * LABEL_SHARE + LABEL_EXTRA_DP * density) * scale
        }
        val centred = (height.toFloat() / params.rows - box - label) / 2
        return if (scale < 1f) maxOf(0f, centred) else centred
    }

    // The top of an icon's tile, `padTop` over its box.
    fun iconTop(params: WorkspaceCanvas.IconParams, height: Int, padTop: Int, density: Float): Int {
        val cellTop = params.centerY * height - height.toFloat() / params.rows / 2
        return (cellTop + inCell(params, height, density)).roundToInt() - padTop
    }
}

private const val ARROW_STRIP_DP = 24

// The swipe arrow's strip, between the dock and the grid.
private fun BottomChrome.Result.overArrow(s: BottomChrome.Spec): BottomChrome.Result {
    if (!s.arrowWanted) return this
    val strip = (ARROW_STRIP_DP * s.density).roundToInt()
    val arrow = pagerBottom + (strip - s.arrowHeight) / 2
    return BottomChrome.Result(dockBottom, barBottom, arrow, indicatorBottom + strip, pagerBottom + strip)
}
