package com.supernova.launcher.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ItemIconSourceBinding

// A place an icon can come from, in IconPickerSheet's list: shown by a
// picture of its own, or by a glyph on a tile. Tapping it runs `open`.
class IconSourceEntry(
    val label: String,
    val art: Drawable? = null,
    @DrawableRes val glyph: Int = 0,
    val open: () -> Unit
)

class IconSourceAdapter(
    context: Context,
    entries: List<IconSourceEntry>
) : ArrayAdapter<IconSourceEntry>(context, R.layout.item_icon_source, entries) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView?.let(ItemIconSourceBinding::bind)
            ?: ItemIconSourceBinding.inflate(LayoutInflater.from(context), parent, false)
        val entry = checkNotNull(getItem(position))
        row.sourceLabel.text = entry.label
        row.sourceArt.setImageDrawable(entry.art)
        row.sourceGlyph.isVisible = entry.art == null
        if (entry.art == null) {
            row.sourceGlyph.setImageResource(entry.glyph)
            row.sourceTile.setBackgroundResource(R.drawable.bg_settings_tile)
        } else {
            row.sourceTile.background = null
        }
        return row.root
    }
}
