package com.supernova.launcher.ui.settings.preview

import android.annotation.SuppressLint
import android.content.Context
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.AppDrawerAdapter
import com.supernova.launcher.ui.DrawerSort
import com.supernova.launcher.ui.DrawerStyle
import com.supernova.launcher.ui.DrawerTileFit
import com.supernova.launcher.ui.FrequentAppsRowView
import com.supernova.launcher.ui.IconFitRoom
import com.supernova.launcher.ui.IconShrink
import com.supernova.launcher.ui.ItemIcons
import com.supernova.launcher.ui.LabelContext
import com.supernova.launcher.ui.LabelStyler
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.dp
import com.supernova.launcher.ui.drawerSideDp
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.SurfaceId
import kotlin.math.roundToInt

// The top of the drawer's main list, drawn by the drawer's own adapter: its
// folders, its first apps in its order, and the top row over them. Laid out
// at the drawer's width, and only to look at: it takes no touch.
@SuppressLint("ViewConstructor")
internal class DrawerListStrip(
    context: Context,
    private val viewModel: LauncherViewModel,
    private val widthPx: Int
) : RecyclerView(context) {

    private val icons = ItemIcons(context, viewModel)
    private val topRow = FrequentAppsRowView(context)

    // The top row when it stands over the tab bar instead of in the list.
    var rowOverTabs: View? = null
        private set
    private val tiles = AppDrawerAdapter(
        appCatalog = viewModel.appCatalog(),
        decorateIcon = { icon, app ->
            icons.withBadge(icon?.copied(resources), app.packageName, app.className, app.userSerial)
        },
        decorateFolderIcon = { icon, folder -> icons.withFolderBadge(icon.copied(resources), folder.members) },
        onClick = { _, _ -> },
        onLongPress = { _, _ -> },
        onWebSearch = {}
    )
    private var columns = 1

    init {
        clipToPadding = false
        clipChildren = false
        itemAnimator = null
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        adapter = tiles
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun dispatchTouchEvent(event: MotionEvent): Boolean = false

    fun bind(prefs: LauncherPrefs, columns: Int, tabsOnTop: Boolean) {
        val list = prefs.drawerStyle == DrawerStyle.VERTICAL_LIST
        this.columns = columns
        tiles.displayMode = if (list) AppDrawerAdapter.DisplayMode.ROW else AppDrawerAdapter.DisplayMode.TILE
        layoutManager = GridLayoutManager(context, if (list) 1 else columns).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int = tiles.spanSizeAt(position, spanCount)
            }
        }
        val order = when (prefs.drawerSort) {
            DrawerSort.ALPHA -> AppDrawerAdapter.Order.A_Z
            DrawerSort.ALPHA_REVERSE -> AppDrawerAdapter.Order.Z_A
            else -> AppDrawerAdapter.Order.UNSORTED
        }
        tiles.submit(mainListApps(), folders(), prefs.drawerFoldersFirst, order, replace = true)
        val row = topRow.takeIf { prefs.drawerFrequentRow }
        rowOverTabs = row.takeIf { tabsOnTop && prefs.drawerStyle != DrawerStyle.PAGED_GRID }
        tiles.setHeader(row.takeIf { rowOverTabs == null })
    }

    // iconScale: the size the drawer draws at. Any setting can change every tile.
    @SuppressLint("NotifyDataSetChanged")
    fun update(prefs: LauncherPrefs, iconScale: Float, top: Int) {
        val side = context.dp(prefs.drawerSideDp())
        if (paddingLeft != side || paddingTop != top) setPadding(side, top, side, 0)
        tiles.tileWidthPx = (widthPx - 2 * side) / columns
        tiles.setDisplay(iconScale, prefs.drawerLabels, prefs)
        fitRows(prefs)
        if (prefs.drawerFrequentRow) bindTopRow(prefs, iconScale)
        tiles.notifyDataSetChanged()
    }

    // The rows of a grid with Rows set, as DrawerController.refreshGridRows
    // cuts them, once the drawer has been laid out.
    private fun fitRows(prefs: LauncherPrefs) {
        val height = IconFitRoom.drawerHeightPx
        val rowed = prefs.drawerStyle != DrawerStyle.VERTICAL_LIST && prefs.drawerRows > 0 && height > 0
        val measured = if (rowed) tiles.measureTile(this) else null
        tiles.tileHeightPx = if (measured == null) 0 else DrawerTileFit.rowHeight(height, prefs.drawerRows, 0, false)
        tiles.verticalTiles = prefs.drawerStyle == DrawerStyle.VERTICAL_GRID
        tiles.tileContentPx = measured?.get(0) ?: 0
        tiles.tileCompactPx = measured?.get(1) ?: 0
    }

    private fun bindTopRow(prefs: LauncherPrefs, iconScale: Float) {
        val catalog = viewModel.appCatalog()
        val text = Styles.resolve(context, prefs).of(SurfaceId.DRAWER).text
        val tile = tiles.tileLook(context)
        val box = tile?.let { (it.iconPx * it.fit.iconScale).roundToInt() }
            ?: (context.dp(IconFitRoom.BASE_DP) * iconScale).toInt().coerceAtMost(tiles.tileWidthPx)
        topRow.setPadding(0, 0, 0, 0)
        val apps = viewModel.frequentApps(columns)
        if (apps.isEmpty()) {
            topRow.bindEmpty(
                context.getString(R.string.drawer_no_frequent_apps), text,
                tile?.rowPx ?: (box + context.dp(EMPTY_EXTRA_DP))
            )
            return
        }
        val look = FrequentAppsRowView.CellLook(
            box, tile?.rowPx ?: 0, tile?.fit?.paddingPx ?: 0,
            styleIcon = { icon -> IconShrink.insetIcon(icon, prefs, catalog) }
        ) { label ->
            LabelStyler.apply(label, prefs, onWallpaper = false, context = LabelContext.DRAWER)
            tile?.let { label.setTextSize(TypedValue.COMPLEX_UNIT_PX, label.textSize * it.fit.labelScale) }
            label.visibility = if (prefs.drawerLabels) View.VISIBLE else View.GONE
        }
        val entries = apps.map { app ->
            FrequentAppsRowView.Entry(app.label, catalog.iconFor(app)?.copied(resources)) {}
        }
        topRow.bindLabeled(entries, text, columns, sidePaddingDp = 0, look = look)
    }

    // The All tab's apps, less those its folders and isolated tabs hold
    // (DrawerController.tabContent).
    private fun mainListApps(): List<LaunchableApp> {
        val elsewhere = viewModel.isolatedTabKeys() +
            viewModel.drawerFolderGroups().filter { viewModel.leavesMainList(it) }.flatMap { it.members }
        return viewModel.visibleApps()
            .filterNot { viewModel.hiddenKey(it) in elsewhere }
            .take(columns * ROWS)
    }

    private fun folders(): List<AppDrawerAdapter.FolderEntry> = viewModel.drawerFoldersFor(null)
        .filter { viewModel.drawerFolderHasContent(it) }
        .map { group ->
            val members = viewModel.drawerFolderApps(group)
            AppDrawerAdapter.FolderEntry(group, icons.drawerFolderIcon(group, members), members)
        }

    private companion object {
        // More rows than the strip ever shows.
        const val ROWS = 6
        const val EMPTY_EXTRA_DP = 60
    }
}
