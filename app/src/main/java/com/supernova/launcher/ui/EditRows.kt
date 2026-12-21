package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.updateLayoutParams
import com.supernova.launcher.R
import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LARGE_ICON_SPAN
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.WorkspaceGeometry
import com.supernova.launcher.data.isLargeIcon
import com.supernova.launcher.databinding.ItemIconBinding
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.SurfaceId
import kotlin.math.abs
import kotlin.math.roundToInt

// A row of icons as one place of the launcher draws it.
internal class EditRow(
    val entries: List<Entry>,
    // The row's width there, and an icon's cell's.
    val widthPx: Int,
    val cellPx: Int,
    val labelled: Boolean,
    // Over the wallpaper; null where the place has none.
    val background: Int? = null,
    val style: (ItemIconBinding, LauncherItem) -> Unit
) {
    // An item, and its middle as a share of the row's width.
    class Entry(val item: LauncherItem, val center: Float, val edited: Boolean)
}

// The row an item sits in: on the home screen, in the dock, in its folder or
// in the drawer.
internal class EditRows(private val context: Context, private val viewModel: LauncherViewModel) {

    private val prefs = viewModel.state.value.prefs
    private val resources = context.resources

    fun around(item: LauncherItem): EditRow = when (item.container) {
        ContainerType.WORKSPACE -> onDesktop(item)
        ContainerType.DOCK -> inDock(item)
        ContainerType.FOLDER -> inFolder(item)
    }

    // The row around an app in the drawer.
    fun around(app: LaunchableApp): EditRow {
        val scale = if (prefs.drawerMatchDesktop) prefs.iconScale * desktopFit() else prefs.drawerIconScale
        val list = prefs.drawerStyle == DrawerStyle.VERTICAL_LIST
        val width = resources.displayMetrics.widthPixels
        val columns = when {
            list -> 1
            prefs.drawerColumns > 0 -> prefs.drawerColumns
            else -> autoDrawerColumns(context, width, scale)
        }
        val apps = viewModel.visibleApps().ifEmpty { listOf(app) }
        val at = apps.indexOfFirst { viewModel.hiddenKey(it) == viewModel.hiddenKey(app) }
        // An app hidden from the drawer has no neighbours there.
        val row = if (at < 0) listOf(app) else apps.chunked(columns)[at / columns]
        val rowPx = width - 2 * context.dp(prefs.drawerSideDp())
        val entries = row.mapIndexed { index, each ->
            EditRow.Entry(
                each.asItem(), slotCenter(index, columns), viewModel.hiddenKey(each) == viewModel.hiddenKey(app)
            )
        }
        return EditRow(
            entries, rowPx, rowPx / columns, prefs.drawerLabels || list,
            backgroundOf(SurfaceId.DRAWER, prefs.drawerBgOpacity)
        ) { view, _ ->
            styleTile(view, scale, LabelContext.DRAWER)
            if (list) layAsListRow(view)
        }
    }

    // The page's items level with this one; widgets have no icon to compare.
    private fun onDesktop(item: LauncherItem): EditRow {
        val cols = prefs.gridCols
        val rows = prefs.gridRows
        val page = WorkspaceGeometry.fitted(viewModel.state.value.model, cols, rows).items
            .filter { it.container == ContainerType.WORKSPACE && it.page == item.page }
        fun rowOf(each: LauncherItem): Float =
            WorkspaceGeometry.itemRect(each, cols, rows).let { (it.top + it.bottom) / 2 }
        val self = page.firstOrNull { it.id == item.id } ?: item
        val row = page.filter { it.itemType != ItemType.WIDGET && it.id != item.id }
            .filter { it.isLargeIcon == item.isLargeIcon && abs(rowOf(it) - rowOf(self)) < HALF } + self
        val rowPx = IconFitRoom.desktopWidthPx.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val look = HomeIconLook(context, viewModel.appCatalog())
        val cell = IconFitRoom.desktopCell(cols, rows)
        val entries = row.map { each ->
            val rect = WorkspaceGeometry.itemRect(each, cols, rows)
            EditRow.Entry(each, each.workspaceX ?: ((rect.left + rect.right) / 2 / cols), each.id == item.id)
        }
        val span = if (item.isLargeIcon) LARGE_ICON_SPAN else 1
        return EditRow(entries, rowPx, rowPx / cols * span, prefs.showLabels) { view, each ->
            look.apply(view, each, viewModel.overrideFor(each), prefs)
            val fit = view.root.getTag(R.id.tag_icon_fit) as? WorkspaceCanvas.IconFit
            if (cell != null && fit != null) {
                val fitted = fittedIconPx(cell.first, cell.second, fit.boxPx, fit.padPx)
                val icon = largeIconBoxPx(span, cell.first, cell.second, fitted, fit.padPx)
                fit.apply(icon, fitted, (cell.second * span - icon - fit.padPx * 2).coerceAtLeast(0))
            }
        }
    }

    // The dock page the item is on, over the dock's own background.
    private fun inDock(item: LauncherItem): EditRow {
        val count = prefs.dockCount.coerceAtLeast(1)
        val row = viewModel.dockItems()
            .filter { it.rank / count == item.rank / count && it.itemType != ItemType.WIDGET }
        val rowPx = resources.displayMetrics.widthPixels - 2 * context.dp(prefs.dockPaddingH)
        val background =
            if (prefs.dockBgStyle == DockBgStyle.NONE) null else backgroundOf(SurfaceId.DOCK, prefs.dockBgOpacity)
        val look = HomeIconLook(context, viewModel.appCatalog())
        val scale = if (prefs.dockMatchDesktop) prefs.iconScale * desktopFit() else prefs.dockIconScale
        val slot = rowPx / count
        val box = boxPx(scale).coerceAtMost(slot)
        val entries = row.map { EditRow.Entry(it, slotCenter(it.rank % count, count), it.id == item.id) }
        return EditRow(entries, rowPx, slot, prefs.dockLabels, background) { view, each ->
            look.apply(view, each, viewModel.overrideFor(each), prefs, box)
        }
    }

    // The row of the folder's window the item is in, on that window.
    private fun inFolder(item: LauncherItem): EditRow {
        val members = item.folderId?.let(viewModel::folderMembers).orEmpty().ifEmpty { listOf(item) }
        val scale = if (prefs.folderMatchDesktop) prefs.iconScale else prefs.folderIconScale
        val fullScreen = prefs.folderMode == FolderMode.IMMERSIVE
        val columns = FolderPopup.columnsFor(context, members.size, prefs.folderColumns, fullScreen, scale)
        val at = members.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        val rowPx = FolderPopup.gridWidthPx(context, columns, scale, fullScreen)
        val entries = members.chunked(columns)[at / columns].mapIndexed { index, each ->
            EditRow.Entry(each, slotCenter(index, columns), each.id == item.id)
        }
        val background = backgroundOf(SurfaceId.FOLDER)
        return EditRow(entries, rowPx, rowPx / columns, prefs.folderLabels, background) { view, _ ->
            styleTile(view, scale, LabelContext.FOLDER)
        }
    }

    private fun boxPx(scale: Float): Int = (context.dp(IconFitRoom.BASE_DP) * scale).toInt()

    // A cell too small for the icon size shrinks every surface that follows
    // the desktop's (IconFitRoom).
    private fun desktopFit(): Float = IconFitRoom.desktopFit(
        prefs.gridCols, prefs.gridRows, boxPx(prefs.iconScale), context.dp(IconFitRoom.PADDING_DP)
    )

    // The place's own background over the wallpaper.
    private fun backgroundOf(surface: SurfaceId, opacity: Float? = null): Int {
        val color = Styles.resolve(context, prefs).of(surface).surface
        val alpha = StyleConfig.decode(prefs.styleConfig).styleFor(surface).alpha ?: opacity
        if (alpha == null) return color
        return ColorUtils.setAlphaComponent(color, (alpha.coerceIn(0f, 1f) * Color.alpha(Color.BLACK)).roundToInt())
    }

    private fun styleTile(view: ItemIconBinding, scale: Float, labels: LabelContext) {
        view.icon.updateLayoutParams {
            width = boxPx(scale)
            height = boxPx(scale)
        }
        CellGeometry.insetIcon(view.icon, prefs, viewModel.appCatalog())
        LabelStyler.apply(view.label, prefs, onWallpaper = false, context = labels)
    }

    // The drawer's list style: the name beside the icon.
    private fun layAsListRow(view: ItemIconBinding) {
        view.root.orientation = LinearLayout.HORIZONTAL
        view.root.gravity = Gravity.CENTER_VERTICAL
        view.label.gravity = Gravity.START
        view.label.updateLayoutParams<LinearLayout.LayoutParams> {
            topMargin = 0
            marginStart = context.dp(LIST_LABEL_GAP_DP)
        }
    }

    private companion object {
        const val LIST_LABEL_GAP_DP = 13
    }
}

private fun slotCenter(index: Int, count: Int): Float = (index + HALF) / count

private fun LaunchableApp.asItem() = LauncherItem(
    id = "$userSerial/$packageName/$className", itemType = ItemType.APP, label = label,
    packageName = packageName, className = className, userSerial = userSerial
)

private const val HALF = 0.5f
