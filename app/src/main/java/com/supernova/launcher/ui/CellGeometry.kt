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
// dock, as tall as the dock's box and BAND_EXTRA_DP (BAND_EXTRA_BARE_DP when
// its labels are off), the box DOCK_TOP_DP under the band's top.
internal object CellGeometry {

    const val BLOCK_EXTRA_DP = 40f
    private const val BAND_EXTRA_DP = 37.5f
    private const val BAND_EXTRA_BARE_DP = 16f
    private const val DOCK_TOP_DP = 7.75f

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

    // Where the box of a dock icon starts under the band's top.
    fun dockTopPx(density: Float): Int = (DOCK_TOP_DP * density).roundToInt()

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
    // top of the band to where it rests.
    fun layout(dockBoxPx: Int, dockLabels: Boolean, s: BottomChrome.Spec): BottomChrome.Result {
        val chrome = BottomChrome.layout(s)
        if (!onBand(s.dockEnabled, s.dockOverlay, s.slot, s.landscape, s.sideBySide)) return chrome
        val bandExtra = if (dockLabels) BAND_EXTRA_DP else BAND_EXTRA_BARE_DP
        val bandTop = s.navInset + dockBoxPx + (bandExtra * s.density).roundToInt()
        val dockTop = bandTop - dockTopPx(s.density) + s.dockIconInset
        val indicatorHalf = (PageIndicatorView.HEIGHT_DP * s.density / 2).roundToInt()
        return BottomChrome.Result(
            dockBottom = if (s.dockBare) dockTop - s.dockHeight else chrome.dockBottom,
            dockHeight = if (s.dockBare) 0 else dockTop - chrome.dockBottom,
            barBottom = chrome.barBottom,
            arrowBottom = chrome.arrowBottom,
            indicatorBottom = bandTop - indicatorHalf,
            pagerBottom = bandTop
        )
    }

    // The room a label has under its icon: it keeps all its lines, `linesPx`
    // tall, whatever its cell leaves.
    fun labelRoom(room: Int, linesPx: Int): Int = maxOf(room, linesPx)

    // The top of an icon's tile, `padTop` over its box, on a canvas `height` tall.
    fun iconTop(params: WorkspaceCanvas.IconParams, height: Int, padTop: Int, density: Float): Int {
        val box = params.fitIconPx.takeIf { it > 0 } ?: params.fit?.boxPx ?: 0
        val cell = height.toFloat() / params.rows
        val block = box + BLOCK_EXTRA_DP * density
        return (params.centerY * height - cell / 2 + (cell - block) / 2).roundToInt() - padTop
    }
}
