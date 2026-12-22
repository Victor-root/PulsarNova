package com.supernova.launcher.ui

import android.graphics.Point
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.supernova.launcher.R

// Where a folder may open on the screen, in screen pixels: under the status
// bar, and over the dock when there is one, or clear of the bottom's bar.
// Measured beside the launcher this one copies.
//
// below: from its bottom to the screen's.
internal class FolderSpace(private val top: Int, private val bottom: Int, val below: Int) {

    val height: Int get() = bottom - top

    // Where a card rests in its window: centred over its icon's cell, clear
    // of the edges and, upright, of the strip under the status bar. A card
    // taller than the space is centred in it and may touch the sides.
    fun placed(card: View, window: View, anchor: View): Point {
        val anchorAt = IntArray(2).also(anchor::getLocationOnScreen)
        val windowAt = IntArray(2).also(window::getLocationOnScreen)
        val tall = card.height > height
        val upright = window.height > window.width
        val margin = if (tall) 0 else card.context.dp(FolderMeasures.MARGIN_DP).toInt()
        val sides = pageSides(anchor, card.width).takeUnless { upright }
            ?: (windowAt[0] + margin..windowAt[0] + window.width - margin)
        val left = (anchorAt[0] + (anchor.width - card.width) / 2)
            .coerceIn(sides.first, (sides.last - card.width).coerceAtLeast(sides.first))
        val screenTop = if (tall) {
            top + (height - card.height) / 2
        } else {
            val highest = top + if (upright) card.context.dp(HEAD_ROOM_DP) else 0
            (cellCenterY(anchor) - card.height / 2).coerceAtMost(bottom - card.height).coerceAtLeast(highest)
        }
        return Point(left - windowAt[0], screenTop - windowAt[1])
    }

    // On its side, a phone's card keeps to the page its icon is on, clear of
    // the dock and the camera; null when it is too wide for what holds it.
    private fun pageSides(anchor: View, cardWidth: Int): IntRange? {
        val page = anchor.parent as? View ?: return null
        val start = IntArray(2).also(page::getLocationOnScreen)[0]
        val sides = start + page.paddingLeft..start + page.width - page.paddingRight
        return sides.takeIf { it.last - it.first >= cardWidth }
    }

    // The centre of the cell the anchor's icon sits in: a home page knows its
    // own; elsewhere the icon's box and the label's room under it. An anchor
    // without an icon is its own cell.
    private fun cellCenterY(anchor: View): Int {
        fun topOf(view: View) = IntArray(2).also(view::getLocationOnScreen)[1]
        val inPage = anchor.layoutParams as? WorkspaceCanvas.IconParams
        val page = anchor.parent as? View
        val icon = anchor.findViewById<View>(R.id.icon)
        return when {
            inPage != null && page != null -> topOf(page) + (inPage.centerY * page.height).toInt()
            icon == null -> topOf(anchor) + anchor.height / 2
            else -> topOf(icon) + (icon.height + anchor.context.dp(CellGeometry.BLOCK_EXTRA_DP).toInt()) / 2
        }
    }

    companion object {
        // Kept free under the status bar while the card can.
        private const val HEAD_ROOM_DP = 60

        // dockTop: the dock's top on the screen; null without a dock to stay
        // clear of.
        fun around(anchor: View, dockTop: Int?): FolderSpace {
            val root = anchor.rootView
            val screenTop = IntArray(2).also(root::getLocationOnScreen)[1]
            val bars = ViewCompat.getRootWindowInsets(anchor)?.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val screenBottom = screenTop + root.height
            val bottom = dockTop
                ?: (screenBottom - (bars?.bottom ?: 0) - anchor.context.dp(FolderMeasures.MARGIN_DP).toInt())
            return FolderSpace(screenTop + (bars?.top ?: 0), bottom, screenBottom - bottom)
        }
    }
}
