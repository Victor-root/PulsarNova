package com.supernova.launcher.ui

import android.view.ViewGroup
import com.supernova.launcher.data.WidgetResize
import com.supernova.launcher.data.WorkspaceGeometry
import com.supernova.launcher.widget.WidgetResizeFrame

// What a resize frame does to its page: the items in the way step aside while
// an edge is dragged, and the size it ends on is saved with them there.
internal class WidgetResizing(
    private val viewModel: LauncherViewModel,
    private val onRefused: () -> Unit
) : WidgetResizeFrame.Host {

    private val preview = ReorderPreview { viewModel.state.value.prefs }

    override fun canTake(canvas: ViewGroup, resize: WidgetResize): Boolean {
        val state = viewModel.state.value
        val moves = resize.moves(state.model, state.prefs.gridCols, state.prefs.gridRows) ?: return false
        preview.show(canvas, moves)
        return true
    }

    override fun commit(resize: WidgetResize) {
        val state = viewModel.state.value
        val widget = state.model.items.firstOrNull { it.id == resize.itemId } ?: return dismiss()
        if (resize.rect == WorkspaceGeometry.itemRect(widget, state.prefs.gridCols, state.prefs.gridRows)) {
            return dismiss()
        }
        preview.hold()
        viewModel.resizeWidget(resize, onRefused)
    }

    override fun dismiss() = preview.clear(animate = true)
}
