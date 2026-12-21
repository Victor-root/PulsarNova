package com.supernova.launcher.ui

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView
import androidx.core.view.isGone
import androidx.core.view.updateLayoutParams
import com.supernova.launcher.R
import com.supernova.launcher.data.AppCatalog
import com.supernova.launcher.data.AppOverride
import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.LARGE_ICON_SPAN
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.isLargeIcon
import com.supernova.launcher.databinding.ItemIconBinding

// How a home screen or dock item's icon and label are sized and styled: the
// home screen itself and the Home screen page's preview both draw them here.
internal class HomeIconLook(private val context: Context, private val catalog: AppCatalog) {

    // The icon box a desktop item draws in. It has no slot to stay inside:
    // the canvas places an item by its centre, and a big icon's item may be
    // larger than its cell.
    fun desktopBoxPx(prefs: LauncherPrefs): Int = (context.dp(IconFitRoom.BASE_DP) * prefs.iconScale).toInt()

    // dockBoxPx: the box of an icon in the dock, unused on the desktop.
    fun apply(
        view: ItemIconBinding,
        item: LauncherItem,
        override: AppOverride?,
        prefs: LauncherPrefs,
        dockBoxPx: Int = 0
    ) {
        val inDock = item.container == ContainerType.DOCK
        if (inDock) {
            // The dock splits a fixed width dockCount ways, so scaleX/scaleY
            // here drew outside the slot and was clipped by it. Sizing the box
            // instead means the column measures what it draws, and the dock
            // grows to fit rather than shaving the icon's top and bottom off.
            view.icon.updateLayoutParams {
                width = dockBoxPx
                height = dockBoxPx
            }
            // Icons align across the row while labels grow downward, so a
            // wrapped label doesn't push its own icon out of line.
            view.root.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            val pad = context.dp(IconFitRoom.PADDING_DP)
            view.root.setPadding(pad, pad, pad, pad)
        } else {
            // Sized, not scaled, for the dock's reason: scaleX/scaleY drew a
            // big icon out past its box, where the item's padding cut it
            // square and the label, drawn after it, covered its bottom. The
            // item now measures what it draws, so the label sits below the
            // icon at any size. The label fills the item, which the page's
            // canvas widens to its cell (WorkspaceCanvas), so it runs the
            // cell's width, whatever the icon's size. A large icon's box is
            // twice the size, over its 2x2 cells.
            val box = desktopBoxPx(prefs) * if (item.isLargeIcon) LARGE_ICON_SPAN else 1
            view.icon.updateLayoutParams {
                width = box
                height = box
            }
        }
        CellGeometry.insetIcon(view.icon, prefs, catalog)
        view.label.text = override?.customLabel ?: item.shownLabel
        LabelStyler.apply(
            view.label, prefs, onWallpaper = true,
            context = if (inDock) LabelContext.DOCK else LabelContext.DESKTOP
        )
        val labelled = (if (inDock) prefs.dockLabels else prefs.showLabels) && override?.hideLabel != true
        view.label.visibility = if (labelled) View.VISIBLE else View.GONE
        if (!inDock) view.root.setTag(R.id.tag_icon_fit, desktopFit(view, prefs))
        // A bound icon swipe is invisible otherwise; the mark rides as the
        // icon's foreground so it costs no layout and can't move the label.
        // A swipe-to-open folder has a swipe too.
        val swipes = item.swipeAction != null || item.swipeActionDown != null || item.swipeToOpen
        view.icon.foreground = if (prefs.iconSwipeIndicator && swipes) {
            SwipeIndicatorDrawable(
                context.resources.displayMetrics.density,
                LabelStyler.parseColor(prefs.labelColor, context.getColor(R.color.onWallpaper))
            )
        } else {
            null
        }
    }

    // How a desktop icon shrinks into a cell smaller than it needs, which the
    // page's canvas decides: icon, label and padding by the same scale, and
    // the label on one line, so icons in a dense grid stay clear of their
    // neighbours. Scale 1 puts it back as bound.
    private fun desktopFit(view: ItemIconBinding, prefs: LauncherPrefs): WorkspaceCanvas.IconFit {
        val textPx = view.label.textSize
        val linePx = view.label.lineHeight
        val lines = view.label.maxLines
        val gap = context.resources.getDimensionPixelSize(R.dimen.icon_label_gap)
        val box = desktopBoxPx(prefs)
        return WorkspaceCanvas.IconFit(box, view.root.paddingTop) { size, cellIcon, room ->
            view.icon.updateLayoutParams {
                width = size
                height = size
            }
            CellGeometry.insetIcon(view.icon, prefs, catalog)
            val scale = (cellIcon / box.toFloat()).coerceAtMost(1f)
            val labelRoom = CellGeometry.labelRoom((room - gap).coerceAtLeast(0), linePx * lines)
            fitLabel(view.label, textPx * scale, linePx, lines, labelRoom)
        }
    }

    // The label under a fitted desktop icon. The icon has taken its size
    // from the Icon size bar alone (#383), and the label keeps its own size
    // beside it (`sizePx`), shrunk only by the scale a cell too small for the
    // icon shrank the grid's icons by. Squeezed into what the icon left of a
    // short cell, it went down to 60% under big icons (#494). It wraps only
    // where two lines fit.
    private fun fitLabel(label: TextView, sizePx: Float, linePx: Int, lines: Int, roomPx: Int) {
        if (label.isGone || linePx <= 0) return
        if (label.textSize != sizePx) label.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx)
        val wanted = if (roomPx >= linePx * 2) lines else 1
        if (label.maxLines != wanted) label.maxLines = wanted
    }
}
