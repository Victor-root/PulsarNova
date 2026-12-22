package com.supernova.launcher.ui

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.view.updatePaddingRelative
import com.supernova.launcher.R
import com.supernova.launcher.databinding.PopupFolderBinding

// The full-screen folder's name, menu and dots: around its card instead of
// in it, the name over it in bigger letters.
internal class FolderHead(private val binding: PopupFolderBinding) {

    private val context = binding.root.context
    private val row = binding.folderTitleRow
    private val dots = binding.folderSideDots

    fun lift(color: Int, font: LabelFont) {
        moveOut(row, FrameLayout.LayoutParams(0, context.dp(ROW_DP)))
        moveOut(dots, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 0))
        row.updatePaddingRelative(end = context.dp(ROW_END_DP).toInt(), bottom = 0)
        binding.folderTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, TITLE_SP)
        binding.folderTitle.setTypeface(LabelStyler.typefaceFor(font), Typeface.BOLD)
        binding.folderTitle.updatePadding(bottom = context.dp(TITLE_LIFT_DP).toInt())
        binding.folderTitle.setTextColor(color)
        binding.folderCount.setTextColor(color)
        binding.folderAction.setTextColor(color)
        binding.folderEditButton.imageTintList = ColorStateList.valueOf(color)
        binding.folderCard.addOnLayoutChangeListener { card, left, top, right, bottom, _, _, _, _ ->
            follow(card, left, top, right, bottom)
        }
    }

    private fun moveOut(view: View, params: FrameLayout.LayoutParams) {
        (view.parent as ViewGroup).removeView(view)
        // Over the card's own shadow, and not among what the card swallows.
        view.elevation = binding.folderCard.elevation
        binding.folderScrim.addView(view, params)
    }

    private fun follow(card: View, left: Int, top: Int, right: Int, bottom: Int) {
        val origin = binding.folderScrim
        row.translationX = (left - origin.paddingLeft).toFloat()
        row.translationY = (top - origin.paddingTop - context.dp(ROW_DP)).toFloat()
        dots.translationX = (right - origin.paddingLeft).toFloat()
        dots.translationY = (top - origin.paddingTop).toFloat()
        if (row.layoutParams.width == right - left && dots.layoutParams.height == bottom - top) return
        // Asked for once this layout pass is over.
        card.post {
            row.updateLayoutParams { width = right - left }
            dots.updateLayoutParams { height = bottom - top }
        }
    }

    companion object {
        const val TITLE_SP = 24f

        private const val ROW_DP = 48
        private const val ROW_END_DP = 19.33f

        // The name sits a little over the middle of its row.
        private const val TITLE_LIFT_DP = 6.67f
    }
}
