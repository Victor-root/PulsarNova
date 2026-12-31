package com.supernova.launcher.ui.settings

import android.view.View
import android.widget.SeekBar
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.databinding.ItemSettingLabelGroupBinding

// The Label group: the labels' switch, and opened, their size, font, shadow
// and single line in two columns. With the labels off, or while the whole
// group waits on another row, the options stay in view, greyed, and a tap on
// one leads to the switch that is in the way.
internal class LabelGroupHolder(
    private val binding: ItemSettingLabelGroupBinding,
    private val previews: PreviewController,
    private val onToggle: (Int) -> Unit,
    private val onShowRow: (Int) -> Unit,
    private val onTap: (View) -> Unit
) : RecyclerView.ViewHolder(binding.root) {

    // The row over the options: what a landing search flashes.
    val header: View get() = binding.labelRow

    fun bind(item: SettingItem.LabelGroup, prefs: LauncherPrefs, expanded: Boolean) {
        val waitsFor = item.waitingOn(prefs)
        bindHeader(item, prefs, expanded, waitsFor)
        val blocker = waitsFor ?: item.title.takeIf { !item.shown(prefs) && !item.alwaysShown(prefs) }
        binding.labelBody.isVisible = expanded
        binding.labelBody.alpha = if (blocker == null) 1f else BLOCKED_ALPHA
        bindSize(item, prefs)
        binding.labelFontBox.text = item.font(prefs)
        ViewCompat.setStateDescription(binding.labelFontBox, item.font(prefs))
        // The font menu drops out of the box itself.
        binding.labelFontBox.setOnClickListener {
            onTap(it)
            item.pickFont()
        }
        binding.labelShadowCheck.sync(item.shadow(prefs), item.setShadow)
        binding.labelSingleLineCheck.sync(item.singleLine(prefs), item.setSingleLine)
        bindBlocked(blocker)
    }

    // Greyed, the options let the tap through to the panel, which leads to
    // the row in the way.
    private fun bindBlocked(blocker: Int?) {
        binding.labelSizeSeek.isEnabled = blocker == null
        for (option in listOf(binding.labelFontBox, binding.labelShadowCheck, binding.labelSingleLineCheck)) {
            option.isEnabled = blocker == null
            option.isClickable = blocker == null
        }
        binding.labelBody.setOnClickListener { blocker?.let(onShowRow) }
        binding.labelBody.isClickable = blocker != null
    }

    private fun bindHeader(item: SettingItem.LabelGroup, prefs: LauncherPrefs, expanded: Boolean, waitsFor: Int?) {
        binding.labelHeader.setText(item.title)
        binding.labelHeader.bindFold(expanded)
        binding.labelHeader.setOnClickListener { if (waitsFor != null) onShowRow(waitsFor) else onToggle(item.title) }
        binding.labelSwitch.sync(item.shown(prefs), item.setShown)
        binding.labelSwitch.isVisible = !item.alwaysShown(prefs)
        binding.labelSwitch.isEnabled = waitsFor == null
        val alpha = if (waitsFor == null) 1f else BLOCKED_ALPHA
        binding.labelHeader.alpha = alpha
        binding.labelSwitch.alpha = alpha
    }

    // As a Slider row: ticks preview, release commits, and a rebind never
    // yanks the thumb out from under a finger.
    private fun bindSize(item: SettingItem.LabelGroup, prefs: LauncherPrefs) {
        val seek = binding.labelSizeSeek
        seek.max = item.sizeMax - item.sizeMin
        val size = item.size(prefs)
        if (!seek.isPressed) seek.progress = size - item.sizeMin
        showSize(item, size)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                val value = item.sizeMin + progress
                showSize(item, value)
                if (fromUser) previews.onTick(item.previewSize, value)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
                previews.isTracking = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                previews.isTracking = false
                item.setSize(item.sizeMin + seekBar.progress)
            }
        })
    }

    private fun showSize(item: SettingItem.LabelGroup, size: Int) {
        val text = item.sizeDisplay(size)
        binding.labelSizeValue.text = text
        ViewCompat.setStateDescription(binding.labelSizeSeek, text)
    }
}
