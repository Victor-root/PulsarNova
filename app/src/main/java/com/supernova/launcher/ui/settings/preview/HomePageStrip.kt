package com.supernova.launcher.ui.settings.preview

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.core.view.isVisible
import com.supernova.launcher.R
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LARGE_ICON_SPAN
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.WorkspaceGeometry
import com.supernova.launcher.data.widgetInsetDp
import com.supernova.launcher.data.isLargeIcon
import com.supernova.launcher.databinding.ItemIconBinding
import com.supernova.launcher.ui.HomeIconLook
import com.supernova.launcher.ui.IconFitRoom
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.WorkspaceCanvas
import com.supernova.launcher.ui.dp
import com.supernova.launcher.ui.pagePaddingBottomPx
import com.supernova.launcher.ui.pagePaddingTopPx
import com.supernova.launcher.widget.SupernovaWidgetHostView
import kotlin.math.ceil
import kotlin.math.roundToInt

// A band of one of the home screen's own pages: the page laid out by the home
// screen's canvas at its real size, shrunk to the strip's width and shown
// through it, two rows or so tall. It shows the rows with the most icons, or
// a widget while the widget settings move. Only to look at: it takes no touch.
@SuppressLint("ViewConstructor") // Made by code alone.
internal class HomePageStrip(
    context: Context,
    private val viewModel: LauncherViewModel,
    private val home: OwnHome,
    // The apps an empty home screen is shown with.
    private val samples: (count: Int) -> List<LaunchableApp>
) : ViewGroup(context) {

    private val canvas = WorkspaceCanvas(context).apply { recordsRoom = false }
    private val window = Rect()
    private val look = HomeIconLook(context, viewModel.appCatalog())
    private val icons = mutableListOf<Pair<LauncherItem, ItemIconBinding>>()
    private val widgets = mutableListOf<Pair<LauncherItem, View>>()
    private val hosted = PreviewWidgets(context)

    private var prefs = LauncherPrefs()
    private var bound = false
    // The widget to show, while the widget settings move.
    private var focus: LauncherItem? = null

    var onPageShown: (Int) -> Unit = {}
    private var page = 0

    init {
        // A tight top row's icons start over the canvas.
        clipChildren = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        addView(canvas)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean = false

    // Back to the icons for the next time the page is opened.
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!isVisible) focus = null
    }

    // The page built again: anything about it may have changed.
    fun bind(next: LauncherPrefs) {
        follow(next)
        build()
    }

    // The settings alone moved, a slider's frame most often.
    fun update(next: LauncherPrefs) {
        if (follow(next)) build() else applyPrefs()
    }

    // Takes the prefs in, and whether they move the strip to another page: a
    // widget setting shows on a widget, any other back on the icons.
    private fun follow(next: LauncherPrefs): Boolean {
        // Alone: the stored settings, taking the place of the defaults as they
        // load, move everything.
        val widgetMoved =
            next == prefs.copy(widgetPadding = next.widgetPadding, widgetCornerRadius = next.widgetCornerRadius)
        val moved = bound && next != prefs
        prefs = next
        bound = true
        val pages = home.pages(prefs)
        val main = home.mainPage(pages)
        if (moved) focus = if (widgetMoved) widgetToShow(pages, main) else null
        val shown = page
        page = focus?.page ?: main
        return page != shown
    }

    // One that draws something before one still to be set up, on the main page
    // before another.
    private fun widgetToShow(pages: Map<Int, List<LauncherItem>>, main: Int): LauncherItem? =
        pages.values.flatten().filter { it.itemType == ItemType.WIDGET }
            .minWithOrNull(compareBy({ hosted.infoOf(it) == null }, { it.page != main }, { it.page }, { it.cellY }))

    private fun build() {
        onPageShown(page)
        canvas.removeAllViews()
        icons.clear()
        widgets.clear()
        val items = home.pages(prefs)[page].orEmpty().ifEmpty { sampleItems() }
        for (item in items) {
            if (item.itemType == ItemType.WIDGET) {
                val view = hosted.viewOf(item, prefs)
                (view.parent as? ViewGroup)?.removeView(view)
                widgets += item to view
                canvas.addView(view)
            } else {
                val view = ItemIconBinding.inflate(LayoutInflater.from(context))
                view.icon.setImageDrawable(home.icon(item) { redraw(item, view) })
                icons += item to view
                canvas.addView(view.root)
            }
        }
        applyPrefs()
    }

    private fun redraw(item: LauncherItem, view: ItemIconBinding) {
        home.icon(item) {}?.let(view.icon::setImageDrawable)
    }

    private fun sampleItems(): List<LauncherItem> = samples(prefs.gridCols).mapIndexed { index, app ->
        LauncherItem(
            id = "sample$index", itemType = ItemType.APP, cellX = index, label = app.label,
            packageName = app.packageName, className = app.className, userSerial = app.userSerial
        )
    }

    // Every item styled and placed for the prefs, as WorkspacePagerAdapter
    // places them on the home screen.
    private fun applyPrefs() {
        val cols = prefs.gridCols
        val rows = prefs.gridRows
        for ((item, view) in icons) {
            look.apply(view, item, viewModel.overrideFor(item), prefs)
            val span = if (item.isLargeIcon) LARGE_ICON_SPAN else 1
            view.root.layoutParams = WorkspaceCanvas.IconParams(
                item.workspaceX ?: ((item.cellX + span / 2f) / cols),
                item.workspaceY ?: ((item.cellY + span / 2f) / rows),
                cols, rows, view.root.getTag(R.id.tag_icon_fit) as? WorkspaceCanvas.IconFit, span
            )
        }
        for ((item, view) in widgets) {
            (view as? SupernovaWidgetHostView)?.cornerRadiusPx = context.dp(prefs.widgetCornerRadius).toFloat()
            val rect = WorkspaceGeometry.itemRect(item, cols, rows)
            view.layoutParams = WorkspaceCanvas.WidgetParams(
                0, 0, 1, 1, cols, rows, context.dp(item.widgetInsetDp(prefs))
            ).apply {
                cellX = rect.left
                cellY = rect.top
                spanX = rect.right - rect.left
                spanY = rect.bottom - rect.top
            }
        }
        requestLayout()
    }

    // The page around the canvas, as the home screen last laid one out;
    // before it has, most of the screen.
    private val pageWidth: Int
        get() = IconFitRoom.pageWidthPx.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
    private val pageHeight: Int
        get() = IconFitRoom.pageHeightPx.takeIf { it > 0 }
            ?: (resources.displayMetrics.heightPixels * PAGE_SHARE).toInt()

    private val landscape: Boolean
        get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    private val paddingTopPx: Int
        get() = pagePaddingTopPx(prefs.desktopPaddingV, resources.displayMetrics.density, landscape)
    private val paddingBottomPx: Int
        get() = pagePaddingBottomPx(prefs.desktopPaddingV, resources.displayMetrics.density, landscape)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        canvas.measure(
            MeasureSpec.makeMeasureSpec(pageWidth - 2 * context.dp(prefs.desktopPaddingH), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(pageHeight - paddingTopPx - paddingBottomPx, MeasureSpec.EXACTLY)
        )
        val scale = width / pageWidth.toFloat()
        canvas.pivotX = 0f
        canvas.pivotY = 0f
        canvas.scaleX = scale
        canvas.scaleY = scale
        setMeasuredDimension(width, MeasureSpec.getSize(heightMeasureSpec))
    }

    // The canvas slid so the band to show is in the strip's middle, with
    // nothing of the rows around it: they would be cut at the strip's edges.
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val scale = canvas.scaleX
        val shown = height / scale
        val cell = canvas.measuredHeight / prefs.gridRows.toFloat()
        val x = (context.dp(prefs.desktopPaddingH) * scale).roundToInt()
        canvas.layout(x, 0, x + canvas.measuredWidth, canvas.measuredHeight)
        // As many rows as fit whole, labels included.
        val most = ceil(shown / cell).toInt().coerceIn(1, prefs.gridRows)
        val drawn = (most downTo 1).firstNotNullOf { rows ->
            showOnly(band(rows)).takeIf { rows == 1 || it.last - it.first <= shown }
        }
        // What is drawn sits in the middle rather than its cells: a tight
        // row's icons start over their cells. A widget taller than the strip
        // shows its top, corners included.
        val tall = drawn.last - drawn.first
        val above = if (tall > shown) context.dp(TALL_TOP_DP).toFloat() else (shown - tall) / 2
        canvas.offsetTopAndBottom(((above - drawn.first) * scale).roundToInt())
        window.set(0, 0, width, height)
        clipBounds = window
    }

    // Leaves only the items in `band`, and says from where to where in the
    // canvas they draw.
    private fun showOnly(band: ClosedFloatingPointRange<Float>): IntRange {
        for ((item, view) in icons) view.root.visibility = if (rowOf(item) in band) VISIBLE else INVISIBLE
        for ((item, view) in widgets) {
            val rect = itemRect(item)
            view.visibility = if (rect.top < band.endInclusive && rect.bottom > band.start) VISIBLE else INVISIBLE
        }
        val drawn = canvas.children.filter { it.isVisible }
        return (drawn.minOfOrNull { it.top } ?: 0)..(drawn.maxOfOrNull { it.bottom } ?: 0)
    }

    private fun itemRect(item: LauncherItem) = WorkspaceGeometry.itemRect(item, prefs.gridCols, prefs.gridRows)

    // Where an item's middle is, in rows.
    private fun rowOf(item: LauncherItem): Float = itemRect(item).let { (it.top + it.bottom) / 2 }

    // The rows to show: a widget's, or the `tall` ones holding the most
    // icons, the highest such.
    private fun band(tall: Int): ClosedFloatingPointRange<Float> {
        focus?.let { widget -> return itemRect(widget).let { it.top..it.bottom } }
        val rows = icons.map { (item, _) -> rowOf(item) }
        return (0..prefs.gridRows - tall).map { it.toFloat()..(it + tall).toFloat() }
            .maxBy { band -> rows.count { it in band } }
    }

    private companion object {
        const val PAGE_SHARE = 0.7f
        const val TALL_TOP_DP = 12
    }
}
