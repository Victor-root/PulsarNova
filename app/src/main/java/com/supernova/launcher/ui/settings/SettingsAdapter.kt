package com.supernova.launcher.ui.settings

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.CompoundButton
import android.widget.SeekBar
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.databinding.ItemSettingAccordionBinding
import com.supernova.launcher.databinding.ItemSettingGroupLabelBinding
import com.supernova.launcher.databinding.ItemSettingGroupRowBinding
import com.supernova.launcher.databinding.ItemSettingLabelGroupBinding
import com.supernova.launcher.databinding.ItemSettingPreviewBinding
import com.supernova.launcher.databinding.ItemSettingSectionBinding
import com.supernova.launcher.databinding.ItemSettingSliderBinding
import com.supernova.launcher.databinding.ItemSettingStyleTargetBinding
import com.supernova.launcher.databinding.ItemSettingToggleBinding
import com.supernova.launcher.ui.Steppers

// Renders SettingItems from the latest LauncherPrefs snapshot. Prefs updates
// rebind rows; controls the user is actively touching are left alone so a
// state emission can't clobber an in-progress gesture.
class SettingsAdapter(private val previews: PreviewController) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    // The row a tap came from, reported before the row's own action runs.
    // Choice actions are plain () -> Unit and have no view of their own, so
    // this is how a settings menu knows what to open under.
    var onRowTapped: ((View) -> Unit)? = null

    // Scrolls to a row of this page and flashes it: where a greyed row's tap
    // leads (SettingItem.waitsOn).
    var onShowRow: ((Int) -> Unit)? = null

    // Picks a row up by its handle: set by the page's touch helper.
    var onDragStart: ((RecyclerView.ViewHolder) -> Unit)? = null

    private var items: List<SettingItem> = emptyList()
    private var visible: List<SettingItem> = emptyList()

    // Each Toggle with deeper rows right after it, and those rows: it opens
    // and closes them as the Label group does its band (#227).
    private val nests = java.util.IdentityHashMap<SettingItem, List<SettingItem>>()

    // Each item keeps one id for as long as it is on the page, so a prefs
    // change rebinds every row in its own view. Without them, a rebuild
    // hands the rows out to whichever views come back from the pool, and the
    // row just tapped can lose its view mid-ripple.
    private val ids = java.util.IdentityHashMap<SettingItem, Long>()
    private var nextId = 0L

    init {
        setHasStableIds(true)
    }
    private var prefs = LauncherPrefs()
    // One-shot search-navigation cue, consumed by the next bind of the row
    // whose title matches; 0 = none.
    private var highlightTitle = 0

    fun setHighlight(@StringRes titleRes: Int) {
        highlightTitle = titleRes
    }

    // Accordions collapsed by default, remembered per adapter instance and
    // per page: sections repeat accordion titles (three have an Advanced),
    // and each keeps its own open or closed.
    private val expandedAccordions = mutableMapOf<Int, MutableSet<Int>>()

    // The page the items belong to (a section's title), set with them.
    private var page = 0

    // Every page's rows sit in rounded cards, one per run between Headers,
    // and each Header labels the card under it. An Accordion heads a card of
    // its own, and each Cards page entry is one. SettingsGroupDecoration
    // draws the cards from these. A tiled page (the root list and Style)
    // leads its rows with icon tiles, so its dividers and its untiled rows'
    // text start past the tiles; a section page's start 16dp in.
    var tiled = false
        private set

    fun isGroupCard(position: Int): Boolean =
        position in visible.indices && visible[position] !is SettingItem.Header &&
            visible[position] !is SettingItem.Preview

    fun isLabel(position: Int): Boolean = position in visible.indices && visible[position] is SettingItem.Header

    // The group label over the row at position: the nearest Header at or
    // before it, unless a Preview comes between (rows under a Preview have
    // no label). 0 for none.
    @StringRes
    fun labelOver(position: Int): Int {
        if (position !in visible.indices) return 0
        val opener = (position downTo 0).asSequence().map { visible[it] }
            .firstOrNull { it is SettingItem.Header || it is SettingItem.Preview }
        return (opener as? SettingItem.Header)?.title ?: 0
    }

    // The panel an open switch or accordion makes with its rows: for each
    // visible row, the position of the one that opened its panel, or -1.
    private var panels: List<Int> = emptyList()

    fun inPanel(position: Int): Boolean = panels.getOrElse(position) { -1 } >= 0

    fun startsPanel(position: Int): Boolean = inPanel(position) && panels[position] == position

    fun endsPanel(position: Int): Boolean =
        inPanel(position) && panels.getOrNull(position + 1) != panels[position]

    private fun panelOpeners(): List<Int> {
        var opener = -1
        return visible.mapIndexed { position, item ->
            val continues = opener >= 0 && (item.isNested || visible[opener] is SettingItem.Accordion)
            opener = when {
                item is SettingItem.Header || item is SettingItem.Preview -> -1
                opensPanel(item) -> position
                continues && item !is SettingItem.Accordion -> opener
                else -> -1
            }
            opener
        }
    }

    private fun opensPanel(item: SettingItem): Boolean = item.title in openHere && when (item) {
        is SettingItem.Accordion, is SettingItem.LabelGroup -> true
        else -> nestOf(item)?.opens == true
    }

    fun startsCard(position: Int): Boolean =
        isGroupCard(position) && (!isGroupCard(position - 1) || breaksBefore(position))

    fun endsCard(position: Int): Boolean =
        isGroupCard(position) && (!isGroupCard(position + 1) || breaksBefore(position + 1))

    private fun breaksBefore(position: Int): Boolean =
        visible[position] is SettingItem.Accordion ||
            (visible.getOrNull(position - 1) as? SettingItem.SectionLink)?.prime == true

    private val openHere: MutableSet<Int>
        get() = expandedAccordions.getOrPut(page) { mutableSetOf() }

    // The open accordions as page and title pairs, one after another, for
    // the activity to carry across a recreate. Set before the first submit,
    // the list's saved scroll finds the rows it was on.
    var openAccordions: IntArray
        get() = expandedAccordions.flatMap { (key, titles) -> titles.flatMap { listOf(key, it) } }.toIntArray()
        set(pairs) {
            expandedAccordions.clear()
            for (i in 0 until pairs.size / 2) {
                expandedAccordions.getOrPut(pairs[2 * i]) { mutableSetOf() }.add(pairs[2 * i + 1])
            }
            rebuild()
        }

    private fun toggleAccordion(@StringRes titleRes: Int) {
        if (!openHere.remove(titleRes)) openHere.add(titleRes)
        rebuild()
    }

    fun clearHighlight() {
        highlightTitle = 0
    }

    // Position of the row with this title in the currently visible list, or
    // -1 (also for title 0, which Preview headers share).
    fun positionOf(@StringRes titleRes: Int): Int =
        if (titleRes == 0) -1 else visible.indexOfFirst { it.title == titleRes }

    // Sets the row to flash on its next bind and opens what folds it away.
    // Its position, or -1 for a row the page doesn't show.
    fun reveal(@StringRes titleRes: Int): Int {
        setHighlight(titleRes)
        if (positionOf(titleRes) < 0) rebuild()
        return positionOf(titleRes).also { if (it < 0) clearHighlight() }
    }

    // page names the list: a section's title, or 0 for one without
    // accordions. It picks which accordions are open.
    fun submit(items: List<SettingItem>, prefs: LauncherPrefs, @StringRes page: Int = 0, tiled: Boolean = false) {
        this.items = items
        nests.clear()
        for ((index, item) in items.withIndex()) {
            val opens = item is SettingItem.Toggle || item is SettingItem.LabelGroup
            if (!opens || item.isNested) continue
            val rows = items.drop(index + 1).takeWhile { it.isNested }
            if (rows.isNotEmpty()) nests[item] = rows
        }
        val kept = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<SettingItem, Boolean>())
        kept.addAll(items)
        ids.keys.retainAll(kept)
        this.prefs = prefs
        this.page = page
        this.tiled = tiled
        previews.latestPrefs = prefs
        rebuild()
    }

    fun updatePrefs(prefs: LauncherPrefs) {
        this.prefs = prefs
        previews.latestPrefs = prefs
        rebuild()
    }

    private fun rebuild() {
        // A pending search highlight must be reachable: expand the accordion
        // that covers it before computing visibility.
        if (highlightTitle != 0) {
            var scope = 0
            // The switch the current row is nested under.
            var opener: SettingItem? = null
            for (item in items) {
                if (!item.isNested) opener = item.takeIf { it in nests }
                if (item.isNested && item.title == highlightTitle) opener?.let { openHere.add(it.title) }
                when (item) {
                    is SettingItem.Header, is SettingItem.Preview -> scope = 0
                    is SettingItem.Accordion -> scope = item.title
                    else -> if (item.title == highlightTitle) {
                        if (scope != 0) openHere.add(scope)
                        // Search lands on the Label card for the controls
                        // inside it, so the card opens too.
                        if (item is SettingItem.LabelGroup) openHere.add(item.title)
                    }
                }
            }
        }
        val open = openHere
        val out = ArrayList<SettingItem>(items.size)
        var hidden = false
        // Whether the rows are nested under a closed switch.
        var folded = false
        for ((index, item) in items.withIndex()) {
            if (folded && item.isNested) continue
            val opensGroup = item is SettingItem.Header || item is SettingItem.Accordion
            if (opensGroup || item is SettingItem.Preview) hidden = false
            // A group label or accordion whose rows are all hidden would
            // stand alone over nothing, so it goes with them.
            val shown = item.shownIn(prefs) && (!opensGroup || groupHasRows(index))
            if (!hidden && shown) out.add(item)
            if (item is SettingItem.Accordion) hidden = item.title !in open
            // A switch its page hides can't be opened, so it folds nothing:
            // its rows go by their own conditions.
            folded = shown && item in nests && item.title !in open
        }
        visible = inUserOrder(out)
        panels = panelOpeners()
        notifyDataSetChanged()
    }

    private fun reorderOf(item: SettingItem?): SettingItem.Reorder? = item?.reorder

    // The rows of each reorderable group, in the order the user put them.
    private fun inUserOrder(rows: List<SettingItem>): List<SettingItem> {
        val ordered = ArrayList<SettingItem>(rows.size)
        var at = 0
        while (at < rows.size) {
            val group = reorderOf(rows[at])?.group
            if (group == null) {
                ordered.add(rows[at++])
                continue
            }
            val run = rows.drop(at).takeWhile { reorderOf(it)?.group === group }
            val order = group.order(prefs)
            ordered.addAll(run.sortedBy { order.indexOf(reorderOf(it)?.key) })
            at += run.size
        }
        return ordered
    }

    fun isDraggable(position: Int): Boolean = reorderOf(visible.getOrNull(position)) != null

    // A dragged row passing another of its group takes its place.
    fun move(from: Int, to: Int): Boolean {
        val group = reorderOf(visible.getOrNull(from))?.group
        if (group == null || reorderOf(visible.getOrNull(to))?.group !== group) return false
        visible = visible.toMutableList().apply { add(to, removeAt(from)) }
        notifyItemMoved(from, to)
        return true
    }

    // A dragged row let go at position: its group's rows, as they now stand,
    // are the new order.
    fun dropped(position: Int) {
        val group = reorderOf(visible.getOrNull(position))?.group ?: return
        group.onMoved(visible.mapNotNull { reorderOf(it)?.takeIf { row -> row.group === group }?.key })
    }

    // Whether the Header or Accordion at index has a row its prefs show,
    // collapsed or not: its rows run to the next Header, Accordion or
    // Preview.
    private fun groupHasRows(index: Int): Boolean =
        items.drop(index + 1)
            .takeWhile { it !is SettingItem.Header && it !is SettingItem.Accordion && it !is SettingItem.Preview }
            .any { it.shownIn(prefs) }

    override fun getItemCount(): Int = visible.size

    override fun getItemId(position: Int): Long = ids.getOrPut(visible[position]) { nextId++ }

    override fun getItemViewType(position: Int): Int = when (visible[position]) {
        is SettingItem.Toggle -> TYPE_TOGGLE
        is SettingItem.Slider -> TYPE_SLIDER
        is SettingItem.Row -> TYPE_ROW
        is SettingItem.SectionLink -> TYPE_SECTION
        is SettingItem.Preview -> TYPE_PREVIEW
        is SettingItem.Header -> TYPE_HEADER
        is SettingItem.Accordion -> TYPE_ACCORDION
        is SettingItem.StyleTarget -> TYPE_STYLE_TARGET
        is SettingItem.LabelGroup -> TYPE_LABEL_GROUP
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_TOGGLE -> ToggleHolder(
                ItemSettingToggleBinding.inflate(inflater, parent, false), ::toggleAccordion, ::showRow
            ) { onDragStart?.invoke(it) }
            TYPE_SLIDER -> SliderHolder(ItemSettingSliderBinding.inflate(inflater, parent, false), previews, ::showRow)
            TYPE_PREVIEW -> PreviewHolder(ItemSettingPreviewBinding.inflate(inflater, parent, false), previews)
            TYPE_HEADER -> GroupLabelHolder(ItemSettingGroupLabelBinding.inflate(inflater, parent, false))
            TYPE_ACCORDION -> AccordionHolder(ItemSettingAccordionBinding.inflate(inflater, parent, false), ::toggleAccordion)
            TYPE_STYLE_TARGET -> StyleTargetHolder(
                ItemSettingStyleTargetBinding.inflate(inflater, parent, false), ::showRow
            ) { onRowTapped?.invoke(it) }
            TYPE_LABEL_GROUP -> LabelGroupHolder(
                ItemSettingLabelGroupBinding.inflate(inflater, parent, false), previews, ::toggleAccordion, ::showRow
            ) { onRowTapped?.invoke(it) }
            TYPE_SECTION -> SectionHolder(
                ItemSettingSectionBinding.inflate(inflater, parent, false)
            ) { onRowTapped?.invoke(it) }
            else -> GroupRowHolder(
                ItemSettingGroupRowBinding.inflate(inflater, parent, false), ::showRow
            ) { onRowTapped?.invoke(it) }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = visible[position]) {
            is SettingItem.Toggle -> (holder as ToggleHolder).bind(item, prefs, tiled, nestOf(item))
            is SettingItem.Slider -> (holder as SliderHolder).bind(item, prefs)
            is SettingItem.Row -> (holder as GroupRowHolder).bind(item, prefs, tiled)
            is SettingItem.SectionLink -> (holder as SectionHolder).bind(item, prefs)
            is SettingItem.Preview -> (holder as PreviewHolder).bind(item)
            is SettingItem.Header -> (holder as GroupLabelHolder).bind(item)
            is SettingItem.Accordion ->
                (holder as AccordionHolder).bind(item, item.title in openHere)
            is SettingItem.StyleTarget -> (holder as StyleTargetHolder).bind(item, prefs)
            is SettingItem.LabelGroup ->
                (holder as LabelGroupHolder).bind(item, prefs, item.title in openHere)
        }
        clipToCard(holder.itemView, position)
        holder.itemView.background = null
        flashIfLanding(holder, visible[position])
    }

    private fun showRow(@StringRes title: Int) {
        onShowRow?.invoke(title)
    }

    private fun nestOf(item: SettingItem): Nest? =
        nests[item]?.let { rows -> Nest(rows.any { it.shownIn(prefs) }, item.title in openHere) }

    private fun flashIfLanding(holder: RecyclerView.ViewHolder, item: SettingItem) {
        if (highlightTitle == 0 || item.title != highlightTitle) return
        highlightTitle = 0
        flashHighlight((holder as? LabelGroupHolder)?.header ?: holder.itemView)
    }

    // A card's first and last rows are clipped to its rounded corners, so a
    // press ripple or the search-landing wash doesn't square them off. The
    // row's corners are the card's less the card's 4dp inset. A panel's rows
    // are clipped to the panel the same way, its sides included.
    private fun clipToCard(view: View, position: Int) {
        val panel = inPanel(position)
        val top = if (panel) startsPanel(position) else startsCard(position)
        val bottom = if (panel) endsPanel(position) else endsCard(position)
        if (!top && !bottom && !panel) {
            view.clipToOutline = false
            view.outlineProvider = ViewOutlineProvider.BACKGROUND
            return
        }
        val density = view.resources.displayMetrics.density
        val radius = density * ROW_CORNER_DP
        val side = if (panel) (density * PANEL_INSET_DP).toInt() else 0
        val overhang = radius.toInt() + 1
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setRoundRect(
                    side, if (top) 0 else -overhang,
                    v.width - side, if (bottom) v.height else v.height + overhang, radius
                )
            }
        }
        view.clipToOutline = true
    }

    // Search-landing cue: a translucent accent wash that fades out, or with
    // animations off stays as long and then goes. Rows keep
    // no background of their own: the ripple is a foreground, and the cards
    // and panels are drawn under them.
    private fun flashHighlight(view: View) {
        val accent = com.supernova.launcher.ui.theme.CustomAccent.of(view) and 0xFFFFFF
        fun wash(strength: Float) {
            val alpha = (strength * 0x44).toInt()
            view.setBackgroundColor((alpha shl 24) or accent)
        }
        val fadeMs = com.supernova.launcher.ui.Animations.duration(prefs, FLASH_FADE_MS)
        if (fadeMs <= 0L) {
            wash(1f)
            view.postDelayed({ view.background = null }, FLASH_HOLD_MS + FLASH_FADE_MS)
            return
        }
        android.animation.ValueAnimator.ofFloat(1f, 0f).apply {
            startDelay = FLASH_HOLD_MS
            duration = fadeMs
            addUpdateListener { animator -> wash(animator.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    view.background = null
                }
            })
            start()
        }
    }

    // A switch's nested rows: whether any shows (something to open), and
    // whether they are open.
    private class Nest(val opens: Boolean, val expanded: Boolean)

    private class ToggleHolder(
        private val binding: ItemSettingToggleBinding,
        private val onToggleNest: (Int) -> Unit,
        private val onShowRow: (Int) -> Unit,
        private val onDragStart: (RecyclerView.ViewHolder) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        @SuppressLint("ClickableViewAccessibility")
        private fun pickUpByHandle() {
            binding.settingHandle.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) onDragStart(this)
                false
            }
        }

        init {
            pickUpByHandle()
        }

        // The control the row shows: its switch, or its checkbox.
        private var button: CompoundButton = binding.settingSwitch

        fun bind(item: SettingItem.Toggle, prefs: LauncherPrefs, tiled: Boolean, nest: Nest?) {
            // On a tiled page it is an option of the tiled row above (Theme's
            // Use location): its text starts where that row's text does.
            val density = binding.root.resources.displayMetrics.density
            binding.root.setPaddingRelative(
                ((if (tiled) GROUP_TEXT_START_DP else GROUP_SIDE_DP) * density).toInt(), binding.root.paddingTop,
                binding.root.paddingEnd, binding.root.paddingBottom
            )
            val titleText = item.titleText
            if (titleText != null) binding.settingTitle.text = titleText else binding.settingTitle.setText(item.title)
            val blocked = item.blockedBy(prefs)
            bindSubtitle(item, prefs, blocked)
            button = if (item.isBoxed) binding.settingCheck else binding.settingSwitch
            binding.settingCheck.isVisible = item.isBoxed
            binding.settingSwitch.isVisible = !item.isBoxed
            button.sync(item.get(prefs), item.set)
            val open = item.onOpen
            val opensNest = nest?.opens == true
            val waitsFor = item.waitingOn(prefs)
            binding.root.setOnClickListener {
                when {
                    waitsFor != null -> onShowRow(waitsFor)
                    open != null -> open()
                    opensNest -> onToggleNest(item.title)
                    else -> button.toggle()
                }
            }
            bindNest(nest)
            binding.settingHandle.isVisible = item.reorder != null
            // A row that opens something leaves the switch its own taps; on
            // the rest the whole row is the switch. Set both ways: rows are
            // reused.
            val ownTaps = (open != null || nest != null) && waitsFor == null
            button.isClickable = ownTaps
            button.isFocusable = ownTaps
            bindGreyed(blocked != null, waitsFor != null)
        }

        private fun bindSubtitle(item: SettingItem.Toggle, prefs: LauncherPrefs, blocked: Int?) {
            val subtitle = blocked ?: item.subtitle
            val subtitleText = item.subtitleText?.invoke(prefs)
            when {
                subtitle != 0 -> binding.settingSubtitle.setText(subtitle)
                subtitleText != null -> binding.settingSubtitle.text = subtitleText
            }
            binding.settingSubtitle.visibility = if (subtitle != 0 || subtitleText != null) View.VISIBLE else View.GONE
        }

        // Greyed: the title and switch fade, the reason stays readable. A
        // row waiting on another fades whole and still takes the tap.
        private fun bindGreyed(blocked: Boolean, waiting: Boolean) {
            val alpha = if (blocked || waiting) BLOCKED_ALPHA else 1f
            binding.settingTitle.alpha = alpha
            binding.settingSubtitle.alpha = if (waiting) BLOCKED_ALPHA else 1f
            button.alpha = alpha
            binding.settingFold.alpha = alpha
            button.isEnabled = !blocked && !waiting
            binding.root.isEnabled = !blocked
        }

        // A triangle while there is something to open.
        private fun bindNest(nest: Nest?) {
            val expanded = nest?.takeIf { it.opens }?.expanded
            binding.settingFold.isVisible = expanded != null
            binding.root.bindFold(expanded)
        }
    }

    private class SliderHolder(
        private val binding: ItemSettingSliderBinding,
        private val previews: PreviewController,
        private val onShowRow: (Int) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        // The bound item's max: Big grid can raise it, and a value set while
        // it was on keeps its room after it goes off, so a step from there
        // moves from the real value rather than from a clamped bar.
        private var max = 0

        fun bind(item: SettingItem.Slider, prefs: LauncherPrefs) {
            binding.settingTitle.setText(item.title)
            val current = item.get(prefs)
            max = maxOf(item.maxFor(prefs), current)
            binding.settingSeek.max = max - item.min
            if (!binding.settingSeek.isPressed) {
                binding.settingSeek.progress = current - item.min
            }
            binding.settingValue.text = item.display(current)
            val note = item.note?.invoke(prefs)
            binding.settingNote.text = note
            binding.settingNote.visibility = if (note == null) View.GONE else View.VISIBLE
            bindWaiting(item.waitingOn(prefs))
            // Named, and its value read as the row shows it (not a percent).
            val title = binding.root.context.getString(item.title)
            binding.settingSeek.contentDescription = title
            androidx.core.view.ViewCompat.setStateDescription(binding.settingSeek, item.display(current))
            binding.stepDown.contentDescription = binding.root.context.getString(R.string.a11y_decrease, title)
            binding.stepUp.contentDescription = binding.root.context.getString(R.string.a11y_increase, title)
            binding.settingSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    val value = item.min + progress
                    binding.settingValue.text = item.display(value)
                    androidx.core.view.ViewCompat.setStateDescription(seekBar, item.display(value))
                    if (fromUser) previews.onTick(item, value)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) {
                    previews.isTracking = true
                }

                // Committing on release keeps a drag from writing a value (and
                // rebuilding the workspace) on every tick.
                override fun onStopTrackingTouch(seekBar: SeekBar) {
                    previews.isTracking = false
                    item.set(item.min + seekBar.progress)
                }
            })
            val waitsFor = item.waitingOn(prefs)
            if (waitsFor != null) {
                Steppers.tap(binding.stepDown) { onShowRow(waitsFor) }
                Steppers.tap(binding.stepUp) { onShowRow(waitsFor) }
            } else {
                val commit = { item.set(item.min + binding.settingSeek.progress) }
                Steppers.hold(binding.stepDown, { step(item, -item.step) }, commit)
                Steppers.hold(binding.stepUp, { step(item, item.step) }, commit)
            }
        }

        // Waiting on another row: all of it fades, the bar ignores touches
        // (a disabled SeekBar passes them on) and any tap leads to that row.
        private fun bindWaiting(waitsFor: Int?) {
            val alpha = if (waitsFor != null) BLOCKED_ALPHA else 1f
            for (view in listOf(binding.settingTitle, binding.settingValue, binding.settingSeek, binding.settingNote)) {
                view.alpha = alpha
            }
            binding.stepDown.alpha = alpha
            binding.stepUp.alpha = alpha
            binding.settingSeek.isEnabled = waitsFor == null
            if (waitsFor != null) {
                binding.root.setOnClickListener { onShowRow(waitsFor) }
            } else {
                binding.root.setOnClickListener(null)
                binding.root.isClickable = false
            }
        }

        // The bar, the label and the preview move on every step; the value is
        // written when the press ends, so a hold saves once. Says whether it
        // moved, which stops a hold at the end of the range.
        private fun step(item: SettingItem.Slider, delta: Int): Boolean {
            val current = item.min + binding.settingSeek.progress
            val raw = current + delta
            // Snap onto the step grid so a value that drifted off it (e.g.
            // old float-truncation writes) recovers instead of staying offset.
            val snapped = item.min + (raw - item.min + item.step / 2) / item.step * item.step
            val target = snapped.coerceIn(item.min, max)
            if (target == current) return false
            binding.settingSeek.progress = target - item.min
            binding.settingValue.text = item.display(target)
            previews.onTick(item, target)
            return true
        }
    }

    // A Row in a card: its icon tile, the title, and its value on the right
    // (with the swatch dot before it) - or, too long for there, under the
    // title. With no icon on a tiled page, the text lines up with the tiled
    // rows' text.
    private class GroupRowHolder(
        private val binding: ItemSettingGroupRowBinding,
        private val onShowRow: (Int) -> Unit,
        private val onTap: (View) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        // The layout's accent tint, which a warning's amber replaces.
        private val accentTint = binding.groupRowIcon.imageTintList

        fun bind(item: SettingItem.Row, prefs: LauncherPrefs, tiled: Boolean) {
            if (item.titleText != null) {
                binding.settingTitle.text = item.titleText
            } else {
                binding.settingTitle.setText(item.title)
            }
            val density = binding.root.resources.displayMetrics.density
            bindTile(item.look)
            bindEnd(item.look)
            val twoLines = bindValue(item, prefs)
            // Two lines get the taller row's padding: 64dp, as on the root list.
            val vertical = ((if (twoLines) TWO_LINE_PADDING_DP else ONE_LINE_PADDING_DP) * density).toInt()
            val start = if (item.look.icon == 0 && tiled) GROUP_TEXT_START_DP else GROUP_SIDE_DP
            binding.root.setPaddingRelative((start * density).toInt(), vertical, binding.root.paddingEnd, vertical)
            val blocked = item.blockedBy(prefs)
            if (blocked != null) {
                // Greyed: the reason stands in for the value, under the title.
                binding.settingSubtitle.setText(blocked)
                binding.settingSubtitle.setTextColor(binding.root.context.getColor(R.color.settingsTextSecondary))
                binding.settingSubtitle.visibility = View.VISIBLE
                binding.groupRowValue.visibility = View.GONE
                binding.groupRowSwatch.visibility = View.GONE
                binding.root.setPaddingRelative(
                    binding.root.paddingStart, (TWO_LINE_PADDING_DP * density).toInt(),
                    binding.root.paddingEnd, (TWO_LINE_PADDING_DP * density).toInt()
                )
            }
            val waitsFor = item.waitingOn(prefs)
            val alpha = if (blocked != null || waitsFor != null) BLOCKED_ALPHA else 1f
            binding.settingTitle.alpha = alpha
            binding.groupRowTile.alpha = alpha
            binding.groupRowChevron.alpha = alpha
            // Waiting on another row: the value fades too, and the tap leads there.
            val valueAlpha = if (waitsFor != null) BLOCKED_ALPHA else 1f
            binding.settingSubtitle.alpha = valueAlpha
            binding.groupRowValue.alpha = valueAlpha
            binding.groupRowSwatch.alpha = valueAlpha
            binding.root.isEnabled = blocked == null
            if (waitsFor != null) {
                binding.root.setOnClickListener { onShowRow(waitsFor) }
            } else if (item.look.tappable) {
                binding.root.setOnClickListener {
                    onTap(it)
                    item.onClick()
                }
            } else {
                binding.root.setOnClickListener(null)
                binding.root.isClickable = false
            }
            val longPress = item.onLongClick
            if (longPress != null) {
                binding.root.setOnLongClickListener {
                    it.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    longPress()
                    true
                }
            } else {
                binding.root.setOnLongClickListener(null)
                binding.root.isLongClickable = false
            }
        }

        // The accent tile, or the warning's amber one.
        private fun bindEnd(look: SettingItem.RowLook) {
            val shows = look.end != 0 && look.tappable
            if (shows) binding.groupRowChevron.setImageResource(look.end)
            binding.groupRowChevron.visibility = if (shows) View.VISIBLE else View.INVISIBLE
        }

        private fun bindTile(look: SettingItem.RowLook) {
            binding.groupRowTile.visibility = if (look.icon != 0) View.VISIBLE else View.GONE
            if (look.icon == 0) return
            binding.groupRowIcon.setImageResource(look.icon)
            val context = binding.root.context
            binding.groupRowTile.setBackgroundResource(
                if (look.warn) R.drawable.bg_settings_tile_warn else R.drawable.bg_settings_tile
            )
            binding.groupRowIcon.imageTintList =
                if (look.warn) ColorStateList.valueOf(context.getColor(R.color.settingsWarn)) else accentTint
        }

        // The value on the right, with its swatch, or under the title when
        // it is too long for there. True when it went under the title.
        private fun bindValue(item: SettingItem.Row, prefs: LauncherPrefs): Boolean {
            val value = item.subtitle(prefs)
            val trailing = value != null && fitsBeside(value)
            binding.groupRowValue.text = if (trailing) value else null
            binding.groupRowValue.visibility = if (trailing) View.VISIBLE else View.GONE
            val below = value != null && !trailing
            binding.settingSubtitle.text = if (below) value else null
            binding.settingSubtitle.visibility = if (below) View.VISIBLE else View.GONE
            val context = binding.root.context
            binding.settingSubtitle.setTextColor(
                context.getColor(
                    if (item.look.positive?.invoke() == true) R.color.settingsOk else R.color.settingsTextSecondary
                )
            )
            val swatch = item.look.swatch?.invoke(prefs)
            binding.groupRowSwatch.visibility = if (swatch != null && trailing) View.VISIBLE else View.GONE
            if (swatch != null) binding.groupRowSwatch.backgroundTintList = ColorStateList.valueOf(swatch)
            return below
        }

        // Measured too: as many letters take more room in some languages,
        // and at a larger font size, and would be cut off.
        private fun fitsBeside(value: CharSequence): Boolean {
            val view = binding.groupRowValue
            return value.length <= TRAILING_VALUE_MAX && '\n' !in value &&
                view.paint.measureText(value, 0, value.length) <= view.maxWidth
        }
    }

    private class GroupLabelHolder(private val binding: ItemSettingGroupLabelBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SettingItem.Header) {
            binding.settingHeader.setText(item.title)
        }
    }

    private class SectionHolder(
        private val binding: ItemSettingSectionBinding,
        private val onTap: (View) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SettingItem.SectionLink, prefs: LauncherPrefs) {
            binding.sectionTitle.setText(item.title)
            binding.sectionTag.isVisible = item.prime
            binding.sectionTile.setBackgroundResource(
                if (item.prime) R.drawable.bg_prime_rounded else R.drawable.bg_settings_tile
            )
            binding.root.setBackgroundResource(if (item.prime) R.drawable.bg_prime_row else 0)
            binding.sectionIcon.imageTintList = ColorStateList.valueOf(
                if (item.prime) Color.WHITE
                else MaterialColors.getColor(binding.root, androidx.appcompat.R.attr.colorAccent)
            )
            if (item.icon != 0) {
                binding.sectionIcon.setImageResource(item.icon)
            } else {
                binding.sectionIcon.setImageDrawable(null)
            }
            val subtitle = item.subtitle(prefs)
            binding.sectionSubtitle.text = subtitle
            binding.sectionSubtitle.visibility = if (subtitle.isNullOrEmpty()) View.GONE else View.VISIBLE
            binding.root.setOnClickListener {
                onTap(it)
                item.onClick()
            }
        }
    }

    private class PreviewHolder(
        private val binding: ItemSettingPreviewBinding,
        private val previews: PreviewController
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SettingItem.Preview) {
            // Mirrors the isPressed seekbar guard: a prefs emission mid-drag
            // must not rebuild the preview out from under the tick stream.
            if (previews.isTracking) return
            previews.attach(binding.root, item.kind)
        }
    }

    private class StyleTargetHolder(
        private val binding: ItemSettingStyleTargetBinding,
        private val onShowRow: (Int) -> Unit,
        private val onTap: (View) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SettingItem.StyleTarget, prefs: LauncherPrefs) {
            binding.settingTitle.setText(item.title)
            val resolved = com.supernova.launcher.ui.theme.Styles
                .resolve(binding.root.context, prefs).of(item.surface)
            val density = binding.root.resources.displayMetrics.density
            binding.styleStrip.background = com.supernova.launcher.ui.theme.SurfaceShapes.background(
                resolved.surface,
                resolved.cornerRadiiDp?.let { dpArr -> FloatArray(4) { dpArr[it] * density } },
                12f * density
            )
            binding.styleStripText.setTextColor(resolved.text)
            binding.styleStripAccent.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(resolved.accent)
            }
            val waitsFor = item.waitingOn(prefs)
            val alpha = if (waitsFor != null) BLOCKED_ALPHA else 1f
            binding.settingTitle.alpha = alpha
            binding.styleStrip.alpha = alpha
            binding.styleTargetChevron.alpha = alpha
            binding.root.setOnClickListener {
                if (waitsFor != null) {
                    onShowRow(waitsFor)
                } else {
                    onTap(it)
                    item.onClick()
                }
            }
        }
    }

    private class AccordionHolder(
        private val binding: ItemSettingAccordionBinding,
        private val onToggle: (Int) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SettingItem.Accordion, expanded: Boolean) {
            binding.settingTitle.setText(item.title)
            binding.root.setOnClickListener { onToggle(item.title) }
            binding.root.bindFold(expanded)
        }
    }

    private companion object {
        const val TYPE_TOGGLE = 0
        const val TYPE_SLIDER = 1
        const val TYPE_ROW = 2
        const val TYPE_PREVIEW = 3
        const val TYPE_HEADER = 4
        const val TYPE_ACCORDION = 5
        const val TYPE_STYLE_TARGET = 6
        const val TYPE_SECTION = 8
        const val TYPE_LABEL_GROUP = 9

        // A card's rows start 16dp in from its edge; on a tiled page an
        // untiled row's text starts 72dp in, past the 40dp tile.
        const val GROUP_SIDE_DP = 16
        const val GROUP_TEXT_START_DP = 72
        const val ROW_CORNER_DP = 16f
        const val PANEL_INSET_DP = 4
        const val FLASH_HOLD_MS = 250L
        const val FLASH_FADE_MS = 750L
        // Values longer than this, or too wide for their view, go under the
        // title, not on the right.
        const val TRAILING_VALUE_MAX = 24
        // A card row's vertical padding: 56dp on one line, 64dp on two.
        const val ONE_LINE_PADDING_DP = 8
        const val TWO_LINE_PADDING_DP = 12
    }
}
