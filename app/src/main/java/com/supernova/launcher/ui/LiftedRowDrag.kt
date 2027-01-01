package com.supernova.launcher.ui

import android.graphics.Canvas
import androidx.annotation.DrawableRes
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView

// Rows put in order by dragging: the one held lifts off the list, on a plate
// of its own with a shadow, so the rows it passes stay under it.
abstract class LiftedRowDrag(@param:DrawableRes private val plate: Int) : ItemTouchHelper.Callback() {

    override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
        super.onSelectedChanged(viewHolder, actionState)
        if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) viewHolder?.itemView?.setBackgroundResource(plate)
    }

    // The helper raises a dragged row just over its neighbours; this one
    // stands well clear.
    override fun onChildDraw(
        c: Canvas,
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        dX: Float,
        dY: Float,
        actionState: Int,
        isCurrentlyActive: Boolean
    ) {
        super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
        if (isCurrentlyActive) viewHolder.itemView.elevation = recyclerView.dp(LIFT_DP).toFloat()
    }

    override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
        super.clearView(recyclerView, viewHolder)
        viewHolder.itemView.background = null
        viewHolder.itemView.elevation = 0f
    }

    override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

    private companion object {
        const val LIFT_DP = 8
    }
}
