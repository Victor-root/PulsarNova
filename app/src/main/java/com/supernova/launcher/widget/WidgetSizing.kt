package com.supernova.launcher.widget

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import com.supernova.launcher.data.SearchBarItem
import kotlin.math.ceil
import kotlin.math.max

object WidgetSizing {

    // An app that names no size in cells starts no larger than this.
    private const val MAX_STARTING_SPAN = 4

    fun defaultSpans(
        context: Context,
        info: AppWidgetProviderInfo,
        cellWidthPx: Int,
        cellHeightPx: Int,
        cols: Int,
        rows: Int
    ): Pair<Int, Int> {
        // Sizes are already resolved to px by the framework. Counted in the
        // smaller cells of either way round, so the widget still has its room
        // with the phone turned.
        val shortSide = context.resources.displayMetrics.run { minOf(widthPixels, heightPixels) }
        val cellWidth = minOf(cellWidthPx, shortSide / cols)
        val cellHeight = minOf(cellHeightPx, shortSide / rows)
        fun spans(width: Int, height: Int) = ceilDiv(width, cellWidth).coerceIn(1, minOf(cols, MAX_STARTING_SPAN)) to
            ceilDiv(height, cellHeight).coerceIn(1, minOf(rows, MAX_STARTING_SPAN))

        if (SearchBarWidget.isIt(info)) return SearchBarItem.SPAN_X.coerceAtMost(cols) to SearchBarItem.SPAN_Y
        // The app's own choice of cells, unless those are too small for it here.
        val (leastX, leastY) = spans(info.minResizeWidth, info.minResizeHeight)
        val targeted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            info.targetCellWidth in leastX..cols && info.targetCellHeight in leastY..rows
        return if (targeted) info.targetCellWidth to info.targetCellHeight else spans(info.minWidth, info.minHeight)
    }

    fun reportSize(hostView: AppWidgetHostView, widthPx: Int, heightPx: Int, density: Float) {
        val widthDp = (widthPx - hostView.paddingLeft - hostView.paddingRight) / density
        val heightDp = (heightPx - hostView.paddingTop - hostView.paddingBottom) / density
        if (widthDp <= 0f || heightDp <= 0f) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hostView.updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
        } else {
            // Fixed-cell host: current size is both min and max.
            @Suppress("DEPRECATION")
            hostView.updateAppWidgetSize(null, widthDp.toInt(), heightDp.toInt(), widthDp.toInt(), heightDp.toInt())
        }
    }

    fun initialBindOptions(
        spanX: Int,
        spanY: Int,
        cellWidthPx: Int,
        cellHeightPx: Int,
        density: Float
    ): Bundle {
        val widthDp = (spanX * cellWidthPx / density).toInt()
        val heightDp = (spanY * cellHeightPx / density).toInt()
        return Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
            putInt(
                AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
                AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
            )
        }
    }

    private fun ceilDiv(value: Int, divisor: Int): Int =
        ceil(value.toDouble() / max(1, divisor)).toInt()
}
