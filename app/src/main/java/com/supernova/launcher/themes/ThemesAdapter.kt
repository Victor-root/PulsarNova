package com.supernova.launcher.themes

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.supernova.launcher.databinding.ItemThemeBeforeBinding
import com.supernova.launcher.databinding.ItemThemeCardBinding

// The gallery: a card a theme, under the way back to the look a theme took
// the place of, when there is one.
internal class ThemesAdapter(
    private val onOpen: (LookTheme) -> Unit,
    private val onRestore: () -> Unit
) : RecyclerView.Adapter<ThemesAdapter.Holder>() {

    class Holder(val binding: ViewBinding) : RecyclerView.ViewHolder(binding.root)

    private class Art(val wallpaper: Bitmap, val look: ThemePhoneView.Look?)

    private val art = HashMap<LookTheme, Art>()
    private var on: LookTheme? = null
    private var hasBefore = false
    private val lead get() = if (hasBefore) 1 else 0

    init {
        stateRestorationPolicy = StateRestorationPolicy.PREVENT_WHEN_EMPTY
    }

    fun show(on: LookTheme?, hasBefore: Boolean) {
        if (hasBefore != this.hasBefore) {
            this.hasBefore = hasBefore
            if (hasBefore) notifyItemInserted(0) else notifyItemRemoved(0)
        }
        val was = this.on
        this.on = on
        if (was != on) listOfNotNull(was, on).forEach { notifyItemChanged(lead + it.ordinal, TICK) }
    }

    fun setArt(theme: LookTheme, wallpaper: Bitmap, look: ThemePhoneView.Look?) {
        art[theme] = Art(wallpaper, look ?: art[theme]?.look)
        notifyItemChanged(lead + theme.ordinal, ART)
    }

    fun spans(columns: Int) = object : GridLayoutManager.SpanSizeLookup() {
        override fun getSpanSize(position: Int): Int = if (position < lead) columns else 1
    }

    override fun getItemCount(): Int = lead + LookTheme.entries.size

    override fun getItemViewType(position: Int): Int = if (position < lead) TYPE_BEFORE else TYPE_THEME

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val inflater = LayoutInflater.from(parent.context)
        if (viewType == TYPE_BEFORE) {
            return Holder(ItemThemeBeforeBinding.inflate(inflater, parent, false).apply {
                themeRestore.setOnClickListener { onRestore() }
            })
        }
        val card = ItemThemeCardBinding.inflate(inflater, parent, false)
        return Holder(card).also { holder ->
            card.root.setOnClickListener {
                LookTheme.entries.getOrNull(holder.bindingAdapterPosition - lead)?.let(onOpen)
            }
        }
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val card = holder.binding as? ItemThemeCardBinding ?: return
        val theme = LookTheme.entries[position - lead]
        card.themeLabel.setText(theme.labelRes)
        bindTick(card, theme)
        bindArt(card, theme)
    }

    override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
        val card = holder.binding as? ItemThemeCardBinding
        if (card == null || payloads.isEmpty()) return onBindViewHolder(holder, position)
        val theme = LookTheme.entries[position - lead]
        if (TICK in payloads) bindTick(card, theme)
        if (ART in payloads) bindArt(card, theme)
    }

    private fun bindTick(card: ItemThemeCardBinding, theme: LookTheme) {
        card.themeOn.isVisible = theme == on
    }

    private fun bindArt(card: ItemThemeCardBinding, theme: LookTheme) {
        val art = art[theme]
        card.themePhone.show(ThemePhoneView.Scene.HOME, art?.look, art?.wallpaper)
    }

    private companion object {
        const val TYPE_BEFORE = 0
        const val TYPE_THEME = 1
        const val TICK = "tick"
        const val ART = "art"
    }
}
