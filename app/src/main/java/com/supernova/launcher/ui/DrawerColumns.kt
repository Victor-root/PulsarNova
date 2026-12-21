package com.supernova.launcher.ui

import android.content.Context
import com.supernova.launcher.data.DeviceProfile

// The drawer's columns across `widthPx` with no count set: as many cells as
// it holds. The cell grows with the icon it has to hold, and starts wider on
// a tablet: ten 48dp icons across a 10" screen is a contact sheet, not a
// drawer.
internal fun autoDrawerColumns(context: Context, widthPx: Int, iconScale: Float): Int {
    val cellDp = if (DeviceProfile.isWide(context)) WIDE_CELL_DP else CELL_DP
    val cell = (context.resources.displayMetrics.density * cellDp * iconScale.coerceAtLeast(1f)).toInt()
    return (widthPx / cell.coerceAtLeast(1)).coerceAtLeast(MIN_COLUMNS)
}

private const val CELL_DP = 72f
private const val WIDE_CELL_DP = 96f
private const val MIN_COLUMNS = 3
