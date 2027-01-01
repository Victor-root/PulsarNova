package com.supernova.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import androidx.appcompat.content.res.AppCompatResources
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ItemWidgetPickerHeaderBinding
import com.supernova.launcher.databinding.ItemWidgetPickerRowBinding
import com.supernova.launcher.databinding.ItemWidgetPickerShortcutsBinding
import com.supernova.launcher.search.forSearch

// Add list: collapsible per-app cards, each expanding into its widgets, one
// under the other, then the app's shortcuts three to a row.
class WidgetPickerAdapter(
    private val onPickWidget: (AppWidgetProviderInfo) -> Unit,
    private val onPickShortcut: (ShortcutTarget) -> Unit,
    // Long-press on a preview: the host may pick the widget up and drag it
    // to a spot (the in-activity add sheet does; a dialog picker cannot, its
    // touches live in another window). Returns whether it took the press.
    private val onDragWidget: ((AppWidgetProviderInfo, View) -> Boolean)? = null,
    // The same for a shortcut row, lifted by its icon; its flow then runs
    // for the cell it is dropped on.
    private val onDragShortcut: ((ShortcutTarget, View) -> Boolean)? = null
): RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    // What rows are made from, when not the list's own context: the
    // in-activity sheet's (WidgetPickerSheet.readableContext).
    var inflationContext: Context? = null

    private var groups: List<WidgetPickerGroup> = emptyList()
    private var query: String = ""
    // Packages currently expanded. A single-app picker (the popup "Widgets"
    // row) starts fully expanded; the general picker starts collapsed.
    private val expanded = mutableSetOf<String>()
    // Those opened among a search's results, forgotten with it.
    private val expandedInSearch = mutableSetOf<String>()
    private var startExpanded = false
    private val open: MutableSet<String> get() = if (query.isEmpty()) expanded else expandedInSearch

    // One app's list has its name over it: no row for the app, no cards.
    var singleApp = false

    private val flat = mutableListOf<WidgetPickerEntry>()
    private val previewCache = LruCache<String, Drawable>(40)

    // Each app's widgets and shortcuts, worked out the first time the app is
    // opened (or searched), by group key; and the keys being worked out now.
    private val contents = mutableMapOf<String, WidgetPickerContents>()
    private val loading = mutableSetOf<String>()
    // Keys whose contents came over from the previous list: shown as they
    // were while they are worked out again.
    private val stale = mutableSetOf<String>()
    // Bumped by every submit, so loads for an older list are dropped.
    private var generation = 0
    private val rebuildSoon = Runnable { rebuild() }

    fun submit(list: List<WidgetPickerGroup>, expandAll: Boolean) {
        // A row handed over again as the very same group (the launcher's
        // own, shown first while the rest load) keeps what it has loaded.
        // An app back in a new list (the edit-mode sheet opened again) keeps
        // its rows until they load again, so one opened meanwhile shows its
        // widgets at once and the list keeps its place.
        val kept = list.mapNotNull { group -> contents[group.key]?.let { group to it } }
        stale.clear()
        kept.forEach { (group, _) -> if (groups.none { it === group }) stale.add(group.key) }
        groups = list
        generation++
        contents.clear()
        loading.clear()
        kept.forEach { (group, loaded) -> contents[group.key] = loaded }
        startExpanded = expandAll
        if (expandAll) list.forEach { expanded.add(it.key) }
        rebuild()
    }

    fun filter(text: String) {
        val typed = text.trim().forSearch()
        if (typed == query) return
        query = typed
        expandedInSearch.clear()
        rebuild()
    }

    fun collapse() {
        if (expanded.isEmpty()) return
        expanded.clear()
        rebuild()
    }

    // Works a group's contents out in the background; the list redraws
    // when it lands. Results that land together redraw once.
    private fun ensureLoaded(group: WidgetPickerGroup) {
        if ((group.key in contents && group.key !in stale) || !loading.add(group.key)) return
        val ticket = generation
        groupLoader.execute {
            val loaded = runCatching { group.load() }.getOrElse { WidgetPickerContents(emptyList(), emptyList()) }
            mainHandler.post {
                if (ticket != generation) return@post
                loading.remove(group.key)
                stale.remove(group.key)
                contents[group.key] = loaded
                mainHandler.removeCallbacks(rebuildSoon)
                mainHandler.post(rebuildSoon)
            }
        }
    }

    val isEmpty: Boolean get() = groups.isEmpty()

    // Told after each rebuild whether a search has found nothing, once
    // every app it looks in has loaded: the sheet then says so.
    var onNoMatches: (Boolean) -> Unit = {}

    private fun rebuild() {
        flat.clear()
        val q = query
        for (group in groups) {
            val isExpanded = startExpanded || group.key in open
            // Searching looks inside every app, so all of them get loaded.
            if (isExpanded || q.isNotEmpty()) ensureLoaded(group)
            val loaded = contents[group.key]
            val groupMatches = q.isEmpty() || group.label.forSearch().contains(q)
            val widgets = when {
                loaded == null -> emptyList()
                groupMatches -> loaded.widgets
                else -> loaded.widgets.filter { it.label.forSearch().contains(q) }
            }
            val shortcuts = when {
                loaded == null -> emptyList()
                groupMatches -> loaded.shortcuts
                else -> loaded.shortcuts.filter { it.label.forSearch().contains(q) }
            }
            // Not loaded yet: the app's row shows while browsing or when its
            // name matches; a match inside it shows up once it has loaded.
            if (if (loaded == null) !groupMatches else widgets.isEmpty() && shortcuts.isEmpty()) continue
            if (!singleApp) flat.add(
                WidgetPickerEntry.Header(
                    key = group.key,
                    label = group.label,
                    icon = group.icon,
                    widgetCount = group.widgetCount,
                    shortcutCount = group.shortcutCount,
                    expanded = isExpanded,
                    found = (widgets.map { it.label } + shortcuts.map { it.label })
                        .takeIf { q.isNotEmpty() }?.joinToString(", ")
                )
            )
            if (!isExpanded) continue
            flat.addAll(widgets)
            shortcuts.chunked(SHORTCUTS_PER_ROW).mapTo(flat) { WidgetPickerEntry.ShortcutRow(it) }
        }
        notifyDataSetChanged()
        onNoMatches(q.isNotEmpty() && flat.isEmpty() && loading.isEmpty())
    }

    override fun getItemViewType(position: Int): Int = when (flat[position]) {
        is WidgetPickerEntry.Header -> TYPE_HEADER
        is WidgetPickerEntry.Widget -> TYPE_WIDGET
        is WidgetPickerEntry.ShortcutRow -> TYPE_SHORTCUTS
    }

    override fun getItemCount(): Int = flat.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(inflationContext ?: parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderViewHolder(ItemWidgetPickerHeaderBinding.inflate(inflater, parent, false))
            TYPE_SHORTCUTS -> ShortcutsViewHolder(ItemWidgetPickerShortcutsBinding.inflate(inflater, parent, false))
            else -> WidgetViewHolder(ItemWidgetPickerRowBinding.inflate(inflater, parent, false), parent)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val entry = flat[position]) {
            is WidgetPickerEntry.Header -> (holder as HeaderViewHolder).bind(entry)
            is WidgetPickerEntry.Widget -> (holder as WidgetViewHolder).bind(entry)
            is WidgetPickerEntry.ShortcutRow -> (holder as ShortcutsViewHolder).bind(entry.shortcuts)
        }
        if (singleApp) holder.itemView.background = null else flat.shapeAsCard(holder.itemView, position)
    }

    inner class HeaderViewHolder(private val binding: ItemWidgetPickerHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(entry: WidgetPickerEntry.Header) {
            val res = binding.root.context.resources
            binding.headerLabel.text = entry.label
            binding.headerIcon.setImageDrawable(entry.icon)
            val parts = buildList {
                if (entry.widgetCount > 0) {
                    add(res.getQuantityString(R.plurals.widget_count, entry.widgetCount, entry.widgetCount))
                }
                if (entry.shortcutCount > 0) {
                    add(res.getQuantityString(R.plurals.shortcut_count, entry.shortcutCount, entry.shortcutCount))
                }
            }
            binding.headerCount.text = entry.found ?: parts.joinToString(", ")
            binding.headerChevron.rotation = if (entry.expanded) 180f else 0f
            binding.root.setOnClickListener {
                if (!open.remove(entry.key)) open.add(entry.key)
                rebuild()
            }
        }
    }

    inner class WidgetViewHolder(private val binding: ItemWidgetPickerRowBinding, private val list: View) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(widget: WidgetPickerEntry.Widget) {
            val context = binding.root.context
            binding.widgetName.text = widget.label
            binding.widgetSpan.text = context.getString(R.string.widget_span, widget.spanX, widget.spanY)
            binding.widgetDescription.text = widget.description
            binding.widgetDescription.isVisible = widget.description.isNotEmpty()

            val preview = binding.widgetPreview
            val room = (list.width - 2 * context.dp(PREVIEW_SIDE_DP)).takeIf { it > 0 } ?: widget.widthPx
            // Drawn by day or by night as the widget itself will be.
            val live = widget.preview == null &&
                preview.showLive(widget, room)
            if (!live) showPicture(preview.showPicture(widget.widthPx, room), widget)
            binding.root.setOnClickListener { onPickWidget(widget.info) }
            binding.root.setOnLongClickListener { onDragWidget?.invoke(widget.info, preview.content) ?: false }
        }

        private fun showPicture(picture: ImageView, widget: WidgetPickerEntry.Widget) {
            val key = widget.info.provider.flattenToString()
            previewCache.get(key)?.let { return picture.setImageDrawable(it) }
            // Loading opens the provider app's resources and decodes a
            // bitmap, which on the main thread made the picker stutter as
            // a group opened. A recycled row's picture is a new view, so a
            // late one lands on a view no longer shown.
            val context = picture.context.applicationContext
            previewLoader.execute {
                val loaded = widget.picture(context)
                mainHandler.post {
                    if (loaded != null) previewCache.put(key, loaded)
                    picture.setImageDrawable(loaded)
                }
            }
        }
    }

    inner class ShortcutsViewHolder(binding: ItemWidgetPickerShortcutsBinding) :
        RecyclerView.ViewHolder(binding.root) {

        private val cells = listOf(binding.shortcutA, binding.shortcutB, binding.shortcutC)

        fun bind(shortcuts: List<WidgetPickerEntry.Shortcut>) = cells.forEachIndexed { index, cell ->
            val shortcut = shortcuts.getOrNull(index)
            cell.root.isVisible = shortcut != null
            if (shortcut == null) return@forEachIndexed
            cell.shortcutLabel.text = shortcut.label
            cell.shortcutIcon.setImageDrawable(shortcut.icon)
            cell.root.setOnClickListener { onPickShortcut(shortcut.target) }
            cell.root.setOnLongClickListener {
                onDragShortcut?.invoke(shortcut.target, cell.shortcutIcon) ?: false
            }
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_WIDGET = 1
        private const val TYPE_SHORTCUTS = 2
        private const val SHORTCUTS_PER_ROW = 3

        // The card's margin and the row's own, on each side of a preview.
        private const val PREVIEW_SIDE_DP = 32

        // One background thread for working out apps' contents, apart from
        // the previews so an opened app never waits behind pictures.
        private val groupLoader: java.util.concurrent.ExecutorService by lazy {
            java.util.concurrent.Executors.newSingleThreadExecutor { task ->
                Thread(task, "widget-picker-apps").apply { isDaemon = true }
            }
        }

        // One background thread for every picker's previews, in the order
        // the cells asked for them.
        private val previewLoader: java.util.concurrent.ExecutorService by lazy {
            java.util.concurrent.Executors.newSingleThreadExecutor { task ->
                Thread(task, "widget-previews").apply { isDaemon = true }
            }
        }
        private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    }
}

// An expanded app reads as one card: the header takes the top corners,
// the group's last row the bottom ones, and the rows between are square
// and butt together with no gap. Cards stack as one list: its first top
// and last bottom corners are round, the cards' other corners barely.
private fun List<WidgetPickerEntry>.shapeAsCard(view: View, position: Int) {
    val isHeader = this[position] is WidgetPickerEntry.Header
    val next = getOrNull(position + 1)
    val closesGroup = next == null || next is WidgetPickerEntry.Header
    val res = view.resources
    val outer = res.getDimension(R.dimen.picker_card_radius)
    val inner = res.getDimension(R.dimen.picker_card_inner_radius)
    val top = if (isHeader) (if (position == 0) outer else inner) else 0f
    val bottom = if (closesGroup) (if (next == null) outer else inner) else 0f
    val background = AppCompatResources.getDrawable(view.context, R.drawable.bg_picker_card)
        ?.mutate() as? GradientDrawable
    background?.cornerRadii = floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom)
    view.background = background
    val gap = res.getDimensionPixelSize(R.dimen.picker_card_gap)
    (view.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
        lp.topMargin = if (isHeader) gap else 0
        lp.bottomMargin = if (closesGroup) gap else 0
        view.layoutParams = lp
    }
}

// The app's own picture of it, else its app's icon as the launcher draws it,
// at a fixed size with room for the icon's shadow. Slow.
private fun WidgetPickerEntry.Widget.picture(context: Context): Drawable? =
    (preview ?: widgetPicture(context, info))?.takeIf { it.intrinsicWidth > 0 && it.intrinsicHeight > 0 }
        ?: standInIcon(context)

private fun WidgetPickerEntry.Widget.standInIcon(context: Context): Drawable? {
    val icon = appIcon
        ?: runCatching { context.packageManager.getApplicationIcon(info.provider.packageName) }.getOrNull()
        ?: AppCompatResources.getDrawable(context, R.drawable.ic_widget)
    val size = context.resources.getDimensionPixelSize(R.dimen.widget_preview_icon)
    val inner = (size / (1f + 2 * ICON_PICTURE_ROOM_FRACTION)).toInt()
    return icon?.let {
        runCatching { iconPictureWithRoom(it, inner, inner).first.toDrawable(context.resources) }.getOrNull()
    }
}
