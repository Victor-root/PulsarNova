package com.supernova.launcher.data

import com.supernova.launcher.data.WorkspaceGeometry.CellRect
import com.supernova.launcher.data.WorkspaceGeometry.ReorderMove

// A placed widget taken to `rect`, in cells (half ones with the subgrid on).
// `push` is the way its edge went: what is in the way steps aside along it
// first, then the other way. Null for a widget moved without a push.
data class WidgetResize(val itemId: String, val rect: CellRect, val push: Pair<Int, Int>? = null) {

    // What has to step aside, null when nothing can make the room. With widget
    // overlap on, the widget goes over and under the others instead.
    fun moves(model: LauncherModel, cols: Int, rows: Int): List<ReorderMove>? {
        val widget = model.items.firstOrNull { it.id == itemId && it.itemType == ItemType.WIDGET }
        if (widget == null || WorkspaceGeometry.allowWidgetOverlap) return widget?.let { emptyList() }
        // Items already under the widget were let in there (widget overlap,
        // overlap when placing) and stay: only the rest is in the way.
        val underneath = WorkspaceGeometry.idsOverlapping(
            model, widget.page, WorkspaceGeometry.itemRect(widget, cols, rows), cols, rows
        )
        return WorkspaceGeometry.solveReorder(
            model, widget.page, bounded(cols, rows), cols, rows, underneath + itemId, push
        )
    }

    // The layout with the widget at its new size, null when it is refused.
    fun applied(model: LauncherModel, cols: Int, rows: Int): LauncherModel? {
        val moved = moves(model, cols, rows)
            ?.let { LauncherRepository.applyDisplacement(model, it, itemId, cols, rows) } ?: return null
        val area = bounded(cols, rows)
        return moved.copy(
            items = moved.items.map { if (it.id == itemId) WorkspaceGeometry.widgetOn(it, area) else it }
        )
    }

    private fun bounded(cols: Int, rows: Int): CellRect {
        val width = (rect.right - rect.left).coerceIn(MIN_SPAN, cols.toFloat())
        val height = (rect.bottom - rect.top).coerceIn(MIN_SPAN, rows.toFloat())
        val left = rect.left.coerceIn(0f, cols - width)
        val top = rect.top.coerceIn(0f, rows - height)
        return CellRect(left, top, left + width, top + height)
    }

    private companion object {
        // The narrowest a widget resizes to: half a cell, on the subgrid.
        const val MIN_SPAN = 0.5f
    }
}
