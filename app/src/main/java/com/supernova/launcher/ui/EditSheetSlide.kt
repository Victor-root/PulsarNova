package com.supernova.launcher.ui

import android.view.View
import androidx.core.view.isInvisible
import androidx.core.view.updateLayoutParams
import com.supernova.launcher.databinding.ActivityLauncherBinding

// Edit mode's widgets sheet on its way from its peek to fully open: the pages
// and their buttons fade into a plain backdrop, and the title turns into the
// search field.
internal class EditSheetSlide(private val binding: ActivityLauncherBinding) {

    // progress: 0 at the peek, 1 fully open.
    fun apply(progress: Float, overlay: View?) {
        val shown = progress.coerceIn(0f, 1f)
        binding.workspacePager.alpha = 1f - shown
        overlay?.alpha = 1f - shown
        binding.editBackdrop.alpha = shown
        turnIntoField(shown)
    }

    fun turnIntoField(shown: Float) {
        val head = binding.editWidgetHead
        val height = head.dp(between(TITLE_HEIGHT_DP, FIELD_HEIGHT_DP, shown)).toInt()
        if (head.layoutParams.height != height) head.updateLayoutParams { this.height = height }
        val centre = between(TITLE_CENTRE_DP, FIELD_CENTRE_DP, shown)
        binding.editWidgetHeader.translationY = head.dp(centre - TITLE_CENTRE_DP)
        // The words change over halfway, once the field's plate shows.
        val words = ((shown - WORDS_FROM) / WORDS_SPAN).coerceIn(0f, 1f)
        binding.editWidgetHeader.alpha = 1f - words
        binding.editWidgetSearch.apply {
            isInvisible = shown == 0f
            translationY = head.dp(centre - FIELD_CENTRE_DP)
            background?.mutate()?.alpha = (shown * OPAQUE).toInt()
            setHintTextColor(hintTextColors.withAlpha((words * HINT_ALPHA).toInt()))
            compoundDrawablesRelative.firstOrNull()?.mutate()?.alpha = (words * OPAQUE).toInt()
        }
    }

    private fun between(from: Float, to: Float, share: Float) = from + (to - from) * share

    private companion object {
        // The title's room under the handle and the middle of its line, then
        // the field's.
        const val TITLE_HEIGHT_DP = 49f
        const val TITLE_CENTRE_DP = 25f
        const val FIELD_HEIGHT_DP = 80f
        const val FIELD_CENTRE_DP = 48f
        const val WORDS_FROM = 0.3f
        const val WORDS_SPAN = 0.4f
        const val OPAQUE = 255
        const val HINT_ALPHA = 0xB3
    }
}
