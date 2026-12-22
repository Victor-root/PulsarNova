package com.supernova.launcher.ui

import android.content.Context
import com.supernova.launcher.data.LauncherPrefs
import kotlin.math.min
import kotlin.math.roundToInt

// What an opened folder's cells are sized by: labelLines is 0 without labels.
internal data class FolderLook(
    val iconScale: Float,
    val labelLines: Int,
    val fullScreen: Boolean,
    val sideways: Boolean
) {
    companion object {
        fun of(prefs: LauncherPrefs) = FolderLook(
            iconScale = if (prefs.folderMatchDesktop) prefs.iconScale else prefs.folderIconScale,
            labelLines = when {
                !prefs.folderLabels -> 0
                LabelStyler.singleLineFor(LabelContext.FOLDER, prefs) -> 1
                else -> 2
            },
            fullScreen = prefs.folderMode == FolderMode.IMMERSIVE,
            sideways = prefs.folderScroll == FolderScroll.HORIZONTAL
        )
    }
}

// An opened folder's sizes, in pixels, as measured beside the launcher this
// one copies. The window, the settings' preview of it and the edit preview
// share them.
internal class FolderMeasures(private val context: Context, private val look: FolderLook) {

    private val metrics = context.resources.displayMetrics
    private val iconBox = context.dp(ICON_BOX_DP * look.iconScale).toInt()

    // A cell grows with the icon, and gives some of its sides up to keep one
    // more column while the icon still has room in it.
    private val naturalWidth: Int = run {
        val cap = px(if (metrics.widthPixels > metrics.heightPixels) WIDE_CELL_CAP_DP else CELL_CAP_DP)
        val natural = iconBox + px(CELL_SIDE_DP)
        when {
            look.labelLines == 0 -> iconBox + px(BARE_SIDE_DP)
            natural <= cap || iconBox + px(CELL_SIDE_MIN_DP) <= cap -> min(natural, cap)
            else -> min(natural, px(BIG_CELL_CAP_DP))
        }
    }

    // A row is as tall with one-line labels as with two-line ones.
    val cellHeight: Int = iconBox + if (look.labelLines == 0) {
        px(BARE_SIDE_DP)
    } else {
        px(LABEL_BASE_DP + look.labelLines * LABEL_LINE_DP)
    }

    // About what the screen leaves a folder, for a preview.
    private val usualRoom: Int get() = (metrics.heightPixels * USUAL_ROOM).toInt()

    fun grid(count: Int, columnsOverride: Int, roomHeight: Int = usualRoom): FolderGrid {
        val limits = FolderGrid.Limits.within(
            metrics.widthPixels - px(WINDOW_ROOM_DP), roomHeight, naturalWidth, cellHeight
        )
        return when {
            columnsOverride > 0 -> FolderGrid.withColumns(count, columnsOverride, limits.rows)
            look.fullScreen -> FolderGrid.withColumns(count, FULL_SCREEN_COLUMNS, limits.rows)
            else -> FolderGrid.fitting(count, limits)
        }
    }

    fun rowsWithin(height: Int): Int = (height / cellHeight).coerceAtLeast(1)

    // A cell's width once `columns` of them are held inside the screen.
    fun cellWidth(columns: Int): Int {
        val paged = if (look.sideways) px(SIDEWAYS_CELL_DP) else 0
        val margin = when {
            !look.fullScreen -> MARGIN_DP
            look.sideways -> FULL_SCREEN_SIDEWAYS_MARGIN_DP
            else -> FULL_SCREEN_MARGIN_DP
        }
        val wide = if (look.fullScreen) maxOf(naturalWidth, iconBox + px(CELL_SIDE_DP)) else naturalWidth
        return min(wide + paged, (metrics.widthPixels - 2 * px(margin)) / columns)
    }

    private fun px(dp: Float): Int = context.dp(dp).roundToInt()

    companion object {
        // A window's distance from the screen's edges.
        const val MARGIN_DP = 8f

        // item_icon's icon box, before the size setting scales it.
        private const val ICON_BOX_DP = 48f
        private const val CELL_SIDE_DP = 29.33f
        private const val CELL_SIDE_MIN_DP = 4f
        private const val CELL_CAP_DP = 80f
        private const val WIDE_CELL_CAP_DP = 90f
        private const val BIG_CELL_CAP_DP = 106.67f
        private const val BARE_SIDE_DP = 16f
        private const val SIDEWAYS_CELL_DP = 2f
        private const val LABEL_BASE_DP = 19f
        private const val LABEL_LINE_DP = 18.33f

        // What the screen's width keeps from a window's columns: its margins
        // and the dots beside its pages.
        private const val WINDOW_ROOM_DP = 40f
        private const val USUAL_ROOM = 0.77f
        private const val FULL_SCREEN_COLUMNS = 4
        private const val FULL_SCREEN_MARGIN_DP = 28f
        private const val FULL_SCREEN_SIDEWAYS_MARGIN_DP = 16f

        fun of(context: Context, prefs: LauncherPrefs) = FolderMeasures(context, FolderLook.of(prefs))
    }
}
