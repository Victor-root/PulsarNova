package com.supernova.launcher.ui

import android.graphics.PointF
import android.graphics.RectF
import android.view.ViewGroup
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.WorkspaceGeometry
import com.supernova.launcher.ui.theme.PaletteRole
import com.supernova.launcher.ui.theme.PaletteTone
import com.supernova.launcher.ui.theme.Styles

// The placement grid on a workspace page: cell-corner sparkles under the
// page's items and the target's outline over them, two views the page's
// layout carries (view_workspace_page.xml). One of these drives the grid for
// one kind of gesture and remembers the page it is up on, so it can be taken
// down again: a live drag (LiveDragController) has one, and a widget resize
// (WidgetController) another, both showing the same grid (#377).
internal class DragGridOverlay(private val currentPrefs: () -> LauncherPrefs) {

    // The page showing the grid, if any.
    private var page: ViewGroup? = null
    private val pageLocation = IntArray(2)

    // One frame of the gesture: the grid on the page holding `canvas`, over
    // that canvas's cells, with the sparkles brightest at the screen point
    // (rawX, rawY) and the cells of `target` outlined (null for none; not
    // `outlined`, only its corners' sparkles stay lit). The grid lives in the
    // page, around the canvas, so it slides away with the page on a flip.
    fun show(
        canvas: ViewGroup,
        target: WorkspaceGeometry.CellRect?,
        rawX: Float,
        rawY: Float,
        outlined: Boolean = true
    ) {
        val page = canvas.parent as? ViewGroup ?: return hide(animate = true)
        if (page !== this.page) hide(animate = true)
        this.page = page
        val prefs = currentPrefs()
        if (prefs.gridCols <= 0 || prefs.gridRows <= 0) return
        // The grid views fill the page, so page coordinates are theirs. Edit
        // mode scales the pager, and a resize can run on a page scaled like
        // that, so the finger is measured in the page's own pixels.
        page.getLocationOnScreen(pageLocation)
        val scale = page.screenScale()
        val hover = GridHover(
            prefs.gridCols, prefs.gridRows,
            RectF(canvas.left.toFloat(), canvas.top.toFloat(), canvas.right.toFloat(), canvas.bottom.toFloat()),
            PointF((rawX - pageLocation[0]) / scale.x, (rawY - pageLocation[1]) / scale.y),
            target, outlined
        )
        page.findViewById<DragSparklesView>(R.id.dragSparkles)
            ?.update(hover, Animations.duration(prefs, SPARKLES_FADE_MS))
        page.findViewById<DragOutlineView>(R.id.dragOutline)
            ?.update(hover, Styles.toned(page.context, prefs, OUTLINE), Animations.duration(prefs, OUTLINE_FADE_MS))
    }

    fun hide(animate: Boolean) {
        val page = page ?: return
        this.page = null
        fun fade(ms: Long) = if (animate) Animations.duration(currentPrefs(), ms) else 0L
        page.findViewById<DragSparklesView>(R.id.dragSparkles)?.dismiss(fade(SPARKLES_FADE_MS))
        page.findViewById<DragOutlineView>(R.id.dragOutline)?.dismiss(fade(OUTLINE_FADE_MS))
    }

    private companion object {
        const val SPARKLES_FADE_MS = 400L
        const val OUTLINE_FADE_MS = 250L
        val OUTLINE = PaletteTone(PaletteRole.PRIMARY, tone = 60)
    }
}
