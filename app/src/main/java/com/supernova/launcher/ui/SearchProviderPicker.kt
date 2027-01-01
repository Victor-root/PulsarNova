package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.search.SearchChip

// The providers a search can be taken to: every one with a tick, the ticked
// ones first and in the user's order, a handle on each that drags it to a new
// place. The first ticked one is where a plain search goes. Nothing is applied
// until Save.
class SearchProviderPicker(
    private val context: Context,
    initial: List<SearchChip>,
    // Asks for the Custom provider's address; says whether one was set.
    private val askCustomUrl: (done: (Boolean) -> Unit) -> Unit
) {
    private val rows: MutableList<SearchChip> =
        (initial + SearchChip.entries.filterNot { it in initial }).toMutableList()
    private val ticked: MutableSet<SearchChip> = initial.toMutableSet()
    private val adapter = RowAdapter()
    private lateinit var touch: ItemTouchHelper

    fun show(onSave: (List<SearchChip>) -> Unit) {
        val list = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = this@SearchProviderPicker.adapter
        }
        touch = ItemTouchHelper(object : LiftedRowDrag(R.drawable.bg_provider_lifted) {
            override fun isLongPressDragEnabled() = false

            override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) =
                makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                rows.add(to, rows.removeAt(from))
                adapter.notifyItemMoved(from, to)
                return true
            }
        })
        touch.attachToRecyclerView(list)
        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.search_chips)
            .setView(list)
            .setPositiveButton(R.string.save) { _, _ -> onSave(rows.filter { it in ticked }) }
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.show()
        OpenDialogs.track(dialog)
    }

    private fun tick(chip: SearchChip, on: Boolean, box: CheckBox) {
        if (on && chip == SearchChip.CUSTOM) {
            // Ticked only with an address to search at.
            box.isChecked = false
            askCustomUrl { set ->
                if (set) ticked.add(chip) else ticked.remove(chip)
                adapter.notifyItemChanged(rows.indexOf(chip))
            }
            return
        }
        if (on) ticked.add(chip) else ticked.remove(chip)
    }

    private inner class RowAdapter : RecyclerView.Adapter<RowHolder>() {
        override fun getItemCount() = rows.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = RowHolder(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setPaddingRelative(context.dp(PAD_START_DP), 0, context.dp(PAD_END_DP), 0)
            }
        )

        override fun onBindViewHolder(holder: RowHolder, position: Int) = holder.bind(rows[position])
    }

    @SuppressLint("ClickableViewAccessibility")
    private inner class RowHolder(private val row: LinearLayout) : RecyclerView.ViewHolder(row) {
        private val box = CheckBox(context)
        private val handle = ImageView(context).apply {
            setImageResource(R.drawable.ic_drag_handle)
            imageTintList = ColorStateList.valueOf(context.getColor(R.color.textSecondary))
            importantForAccessibility = ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO
            context.dp(HANDLE_PAD_DP).let { setPadding(it, it, it, it) }
        }

        init {
            row.addView(box, LinearLayout.LayoutParams(0, context.dp(ROW_DP), 1f))
            row.addView(handle, LinearLayout.LayoutParams(context.dp(ROW_DP), context.dp(ROW_DP)))
            handle.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) touch.startDrag(this)
                false
            }
        }

        fun bind(chip: SearchChip) {
            box.setOnCheckedChangeListener(null)
            box.text = SearchMarks.labelOf(context, chip)
            box.isChecked = chip in ticked
            box.setOnCheckedChangeListener { _, on -> tick(chip, on, box) }
        }
    }

    private companion object {
        const val PAD_START_DP = 24
        const val PAD_END_DP = 8
        const val ROW_DP = 48
        const val HANDLE_PAD_DP = 12
    }
}
