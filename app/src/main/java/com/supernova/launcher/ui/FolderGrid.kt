package com.supernova.launcher.ui

import kotlin.math.max
import kotlin.math.min

// An opened folder's grid: its columns, the rows a page shows, and the pages
// its apps take. Measured beside the launcher this one copies.
internal data class FolderGrid(val columns: Int, val rows: Int, val pages: Int) {

    val paged: Boolean get() = pages > 1

    // The most columns and rows a page may have.
    data class Limits(val columns: Int, val rows: Int) {
        companion object {
            // How much longer than wide a page may be, and the reverse.
            private const val RATIO = 1.5f

            // What fits in a room, all in pixels, before the page grows too
            // long for its width or too wide for its height.
            fun within(roomWidth: Int, roomHeight: Int, cellWidth: Int, cellHeight: Int): Limits {
                val columns = max(1, roomWidth / max(1, cellWidth))
                val rows = max(1, roomHeight / max(1, cellHeight))
                return Limits(
                    min(columns, max(1, (rows * RATIO).toInt())),
                    min(rows, max(1, (columns * RATIO).toInt()))
                )
            }
        }
    }

    companion object {

        // The squarest grid that holds `count` apps, a column wider rather
        // than a row taller; more than a page holds go on whole pages.
        fun fitting(count: Int, limits: Limits): FolderGrid {
            var columns = 1
            var rows = 1
            while (columns * rows < count && (columns < limits.columns || rows < limits.rows)) {
                val wider = columns < limits.columns && (columns <= rows || rows == limits.rows)
                if (wider) columns++ else rows++
            }
            return of(count, columns, rows)
        }

        // A number of columns chosen by hand, as many rows as they need.
        fun withColumns(count: Int, columns: Int, maxRows: Int): FolderGrid =
            of(count, columns, share(count, columns).coerceAtMost(maxRows))

        fun of(count: Int, columns: Int, rows: Int): FolderGrid =
            FolderGrid(columns, rows, share(count, columns * rows))

        // The rows or pages `count` apps take, `each` to one.
        private fun share(count: Int, each: Int): Int = max(1, (count + each - 1) / each)
    }
}
