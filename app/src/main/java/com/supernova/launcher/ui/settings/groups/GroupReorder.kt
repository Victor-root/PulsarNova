package com.supernova.launcher.ui.settings.groups

import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.R
import com.supernova.launcher.ui.LiftedRowDrag

// Dragging a group to a new place, by its handle or by a hold on its row:
// among its own kind, or onto the other card to become a tab or a folder
// (#267). The row lifts off its card while it is held. onDragging brackets
// the drag; onDropped says whether any row moved.
class GroupReorder(
    private val adapter: GroupListAdapter,
    private val onDragging: (Boolean) -> Unit,
    private val onDropped: (Boolean) -> Unit
) : LiftedRowDrag(R.drawable.bg_group_lifted) {

    private var moved = false

    private fun group(holder: RecyclerView.ViewHolder) =
        (adapter.row(holder.bindingAdapterPosition) as? GroupListRow.Group)?.group

    override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int =
        if (group(viewHolder) == null) 0 else makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)

    // Any other group, or the other card's New row: the way onto that card
    // when it is empty, and its foot coming up from below.
    override fun canDropOver(
        recyclerView: RecyclerView,
        current: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean {
        if (group(current) == null) return false
        return when (val row = adapter.row(target.bindingAdapterPosition)) {
            is GroupListRow.Group -> true
            is GroupListRow.Add -> row.type != adapter.cardType(current.bindingAdapterPosition)
            else -> false
        }
    }

    override fun onMove(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean {
        val from = viewHolder.bindingAdapterPosition
        val to = target.bindingAdapterPosition
        if (group(viewHolder) == null || from < 0 || to < 0) return false
        val crossing = adapter.cardType(from) != adapter.cardType(to)
        adapter.move(from, to)
        // The cards' ends moved: their insets follow.
        if (crossing) recyclerView.invalidateItemDecorations()
        moved = true
        return true
    }

    override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
        super.onSelectedChanged(viewHolder, actionState)
        if (actionState != ItemTouchHelper.ACTION_STATE_DRAG || viewHolder == null) return
        // The card's decoration draws the band it left.
        viewHolder.itemView.isActivated = true
        onDragging(true)
    }

    override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
        super.clearView(recyclerView, viewHolder)
        viewHolder.itemView.isActivated = false
        recyclerView.invalidateItemDecorations()
        onDragging(false)
        onDropped(moved)
        moved = false
    }
}
