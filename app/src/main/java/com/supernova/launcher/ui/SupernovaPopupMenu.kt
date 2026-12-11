package com.supernova.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.children
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.SettingEnumSerializer
import com.supernova.launcher.ui.theme.ResolvedSurface
import android.os.Build
import kotlin.math.abs

// The optional extra rows an item popup can carry, configured per surface by
// the popupItemsHome / popupItemsDrawer prefs.
enum class PopupExtraRow {
    HIDE,
    UNINSTALL,
    PLAY_STORE,
    CLOSE_APP,
    RELAUNCH,
    SAVE_APK;

    companion object {
        fun fromName(name: String): PopupExtraRow? =
            entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    }
}

// Codec for the popupItems* prefs: "" = surface defaults (today's behavior),
// "NONE" = explicitly nothing, else comma-joined PopupExtraRow names. The
// NONE token exists because "" already means "defaults", so an all-unchecked
// selection needs its own spelling.
object PopupRows {
    const val NONE_TOKEN = "NONE"

    // HIDE only makes sense in the drawer (the workspace has Remove).
    val homeChoices = listOf(
        PopupExtraRow.PLAY_STORE, PopupExtraRow.CLOSE_APP,
        PopupExtraRow.RELAUNCH, PopupExtraRow.SAVE_APK
    )
    // UNINSTALL is drawer-only too: the workspace menu removes the item, it
    // never uninstalls the app.
    val drawerChoices = listOf(PopupExtraRow.HIDE, PopupExtraRow.UNINSTALL) + homeChoices

    // Defaults reproduce the pre-phase-6 menus: the drawer had a Hide row,
    // the workspace menu had no extras.
    val homeDefaults: Set<PopupExtraRow> = emptySet()
    // Uninstall was an unconditional row before it became configurable, so it
    // has to be in the defaults for the menu to look unchanged.
    val drawerDefaults: Set<PopupExtraRow> = setOf(PopupExtraRow.HIDE, PopupExtraRow.UNINSTALL)

    fun decode(stored: String, defaults: Set<PopupExtraRow>): Set<PopupExtraRow> = when {
        stored.isEmpty() -> defaults
        stored.equals(NONE_TOKEN, ignoreCase = true) -> emptySet()
        else -> stored.split(',').mapNotNull(PopupExtraRow::fromName).toSet()
    }

    fun encode(rows: Set<PopupExtraRow>): String =
        if (rows.isEmpty()) NONE_TOKEN
        else PopupExtraRow.entries.filter { it in rows }.joinToString(",") { it.name }
}

// The launcher's own item context menu: a PopupWindow styled by the resolved
// POPUP surface, with leading icons, an optional notification-preview block
// on top and an app-shortcut block below, both divider-separated.
//
// Contract parity with android.widget.PopupMenu (the drag interplay in
// LauncherActivity depends on it): rows run their action and dismiss, and the
// dismiss listener fires exactly once on any dismissal path.
// Long-press menu layout (popupStyle pref, C4). BLOCK is the classic single
// slab; PILLS floats every row as a bubble of its own, the actions as a bar of
// icons in one more; ANDROID12 is the large-radius spaced look of the
// platform's 12-era menus; SHEET comes up from the bottom of the screen,
// the actions as labelled tiles over the shortcuts.
@kotlinx.serialization.Serializable(with = PopupMenuStyle.Names::class)
enum class PopupMenuStyle {
    BLOCK,
    PILLS,
    ANDROID12,
    SHEET;

    // "Visually group shortcuts" splits a group into tiles; bubbles are
    // one row each already, and the sheet keeps its shortcuts in a card of
    // its own, so there it has nothing to do.
    val canGroup: Boolean get() = this != PILLS && this != SHEET

    // The corners are the layout's own, not the slider's.
    val fixedCorners: Boolean get() = this == ANDROID12 || this == SHEET

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<PopupMenuStyle>("PopupMenuStyle", entries, BLOCK)

    companion object {
        fun fromName(name: String): PopupMenuStyle = Names.parse(name)
    }
}

// Where an action goes among a menu's actions, whatever order they are
// added in: what takes the item away (Remove, Uninstall) always ends them,
// with App info right before it.
enum class MenuPlace { ACTION, APP_INFO, REMOVE }

class SupernovaPopupMenu(
    private val context: Context,
    surface: ResolvedSurface,
    // Animations.factor; 0 and the menu neither grows in nor shrinks away.
    private val speed: Float,
    // Its popup prefs: popupCardBg (app-shortcut rows render inside a
    // rounded inner card instead of behind a divider), popupStyle,
    // popupGroupShortcuts ("Visually group shortcuts": the shortcut and
    // notification groups leave the menu's slab for tile groups of their
    // own, newTileGroup) and popupCornerRadius (the slab's outer corners in
    // the classic layout, the bubbles' and the icon bar's in the bubble one;
    // the others keep their own).
    prefs: LauncherPrefs
) {

    private val style = prefs.popupStyle
    private val sheet = style == PopupMenuStyle.SHEET
    // The sheet's shortcuts always sit in a card.
    private val cardBackground = prefs.popupCardBg || sheet
    private val cornerRadiusDp = prefs.popupCornerRadius

    // popupActionIcons, or a menu that always has them: addRow's rows go
    // into a bar of icons instead. Set before any row is added.
    var actionIcons: Boolean = false

    // An item's menu on the home screen: it points at the icon it opens from
    // and opens above it when it fits. What is nearest the icon is its
    // shortcuts and, among the rows, the last one added, so the rows are
    // added in the order they read when the menu is above, and shown the
    // other way round when it is below. Set before show.
    var anchored: Boolean = false

    private val surfaceColor = surface.surface
    private val grouped = prefs.popupGroupShortcuts && style.canGroup

    private enum class Group { NOTIFICATION, MAIN, SHORTCUT }

    private val density = context.resources.displayMetrics.density
    private val textColor = surface.text
    private val subTextColor = (0xB3 shl 24) or (surface.text and 0xFFFFFF)
    private val dividerColor = (DIVIDER_ALPHA shl 24) or (surface.text and 0xFFFFFF)
    // The icon bar stands out from the surface by a faint wash of the text,
    // fainter on a card than between bubbles.
    private val barColor = ColorUtils.compositeColors(
        ColorUtils.setAlphaComponent(
            surface.text, if (style == PopupMenuStyle.PILLS) BAR_WASH_ALPHA else CARD_BAR_WASH_ALPHA
        ),
        surface.surface
    )
    private val bubbles = style == PopupMenuStyle.PILLS
    // The sheet stands on a dimmed screen, not on a shadow.
    private val elevation = (if (sheet) 0 else if (bubbles) BUBBLE_ELEVATION_DP else ELEVATION_DP) * density

    // The item's icon and name over the sheet's tiles; set when it opens.
    private var headerView: View? = null
    private var sheetTop: View? = null

    // The menu's three groups, each in a container of its own so that the
    // order they are shown in can follow where the menu opens (assemble).
    private val sections = Group.entries.associateWith {
        LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    }

    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        minimumWidth = context.dp(216)
        // Bubbles carry the surface per row; the container stays bare. The
        // classic slab runs its rows edge to edge, top to bottom.
        if (!bubbles) {
            val android12 = style == PopupMenuStyle.ANDROID12
            if (android12) setPadding(0, context.dp(ANDROID12_PAD_DP), 0, context.dp(ANDROID12_PAD_DP))
            background = com.supernova.launcher.ui.theme.SurfaceShapes.background(
                surface.surface,
                if (sheet) SheetParts.cornerRadii(context) else null,
                context.dp(if (android12) ANDROID12_CORNER_DP else cornerRadiusDp).toFloat()
            )
            clipToOutline = true
        }
    }

    // Menus stay short (<= ~12 rows) but notifications + shortcuts can push a
    // small screen past its height; the scroll container caps it.
    // BLOCK and ANDROID12 are one slab, so the lift belongs on the scroller
    // and the shadow follows the slab's rounded outline. Bubbles have no slab -
    // each is its own floating bubble - so those carry their own lift
    // instead, and a shadow here would draw a rectangle behind the gaps; the
    // scroller leaves them room to cast theirs.
    private val scroller = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        if (bubbles) {
            clipToPadding = false
            context.dp(BUBBLE_SHADOW_ROOM_DP).let { setPadding(it, it, it, it) }
        } else {
            background = content.background
            content.background = null
            clipToOutline = true
            elevation = this@SupernovaPopupMenu.elevation
        }
        addView(
            content,
            LinearLayout.LayoutParams(
                if (sheet) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
    }

    // A transparent gutter for the shadow to fall into. The popup window is
    // sized to its content, so without this the window ends at the menu's edge
    // and clips the shadow away - which is what elevation on the window itself
    // has been doing all along.
    private val shadowRoom = android.widget.FrameLayout(context).apply {
        clipToPadding = false
        clipChildren = false
        val room = if (sheet) 0 else context.dp(SHADOW_PAD_DP - if (bubbles) BUBBLE_SHADOW_ROOM_DP else 0)
        setPadding(room, room, room, room)
        addView(
            scroller,
            android.widget.FrameLayout.LayoutParams(
                if (sheet) android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                else android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
    }

    // Shown non-focusable and non-touch-modal: item menus appear DURING the
    // long-press gesture, and a touch-modal window would take over the still
    // -down stream - killing the lazy drag start that move-to-drag
    // depends on. makeModal() upgrades the window once the finger lifts.
    private val popup = PopupWindow(
        shadowRoom,
        LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
        false
    ).apply {
        setBackgroundDrawable(ColorDrawable(0))
        isOutsideTouchable = true
        // Lets the window extend past the screen edge so the menu can sit
        // where it was asked to with its shadow gutter hanging off; otherwise
        // the system pushes an oversized window back inside and drags the menu
        // off its mark by the gutter's width.
        isClippingEnabled = false
        // FLAG_NOT_FOCUSABLE already implies not-touch-modal, so the
        // still-down gesture keeps streaming on Android 9 too; setTouchModal
        // (API 29+) just makes it explicit.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) isTouchModal = false
    }

    // Whether the menu has been handed back to the user - finger up, no drag -
    // and should now behave like any other menu. The host reads it to decide
    // whether a touch landing outside belongs to the menu.
    var isModal: Boolean = false
        private set

    // The finger is up and no drag happened: behave like a normal menu again,
    // so back dismisses and an outside tap only closes it.
    //
    // Touch-modality cannot be turned back on here, though it reads as if it
    // can: PopupWindow.update() recomputes the window flags but never touches
    // FLAG_NOT_TOUCH_MODAL, so the window carries the value it was shown with
    // for life, and setTouchModal(true) now would silently do nothing. The
    // window therefore keeps letting outside touches through to the launcher,
    // and the host swallows them on this window's behalf.
    //
    // Which is why the window also stops watching for them itself: two owners
    // dismissing on the same tap is a race, and the tap that lost would fall
    // through and launch whatever it landed on.
    fun makeModal() {
        isModal = true
        popup.isFocusable = true
        popup.isOutsideTouchable = false
        popup.update()
    }

    val isShowing: Boolean get() = popup.isShowing

    private var lastGroup: Group? = null
    private var rowCount = 0

    val hasRows: Boolean get() = rowCount > 0

    fun setOnDismissListener(listener: (() -> Unit)?) {
        popup.setOnDismissListener(listener?.let { PopupWindow.OnDismissListener(it) })
    }

    // One "Title — text" line; tapping fires onClick (the notification's
    // contentIntent) and dismisses.
    fun addNotification(title: String, text: String, onClick: () -> Unit) {
        beginGroup(Group.NOTIFICATION)
        val label = SpannableStringBuilder().apply {
            if (title.isNotBlank()) {
                append(title)
                setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (title.isNotBlank() && text.isNotBlank()) append("  —  ")
            if (text.isNotBlank()) append(text)
        }
        val icon = MenuIcon.Glyph(R.drawable.ic_menu_notification, NOTIFICATION_ICON_DP)
        addGroupRow(buildRow(label, icon, sub = true, onClick), sections.getValue(Group.NOTIFICATION))
        rowCount++
    }

    // An action, a row or an icon, and where it goes among the others.
    private class Action(val view: View, val place: MenuPlace)

    private val actions = mutableListOf<Action>()

    // dimmed: greyed, for an action this item can't have. It still takes a
    // tap, for onClick to say why.
    fun addRow(
        label: CharSequence,
        @DrawableRes icon: Int,
        place: MenuPlace = MenuPlace.ACTION,
        dimmed: Boolean = false,
        onClick: () -> Unit
    ) {
        beginGroup(Group.MAIN)
        val view = if (sheet) {
            SheetParts.tile(context, label, icon, textColor) {
                dismiss()
                onClick()
            }.also { if (dimmed) dim(it, it.children.toList()) }
        } else if (actionIcons) {
            addActionIcon(label, icon, onClick).also { if (dimmed) dim(it, listOf(it)) }
        } else {
            buildRow(label, MenuIcon.Glyph(icon, solid = anchored), sub = false, onClick).also {
                if (dimmed) dim(it, it.children.toList())
            }
        }
        actions += Action(view, place)
        rowCount++
    }

    // Only what the action draws fades, not its pill; a screen reader says
    // it is disabled.
    private fun dim(action: View, drawn: List<View>) {
        drawn.forEach { it.alpha = DIMMED_ALPHA }
        ViewCompat.setAccessibilityDelegate(action, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.isEnabled = false
            }
        })
    }

    // The actions in the order they are shown: the order they were added in
    // for an anchored menu, else what takes the item away at the end.
    private fun orderedActions(): List<Action> =
        if (anchored) actions else actions.sortedBy { it.place }

    // The icons as a bar: rows of ACTION_ICON_COLUMNS, five when there are no
    // more than five of them, the last row full and the first the one that
    // is short, its icons at the end.
    private fun actionBar(buttons: List<View>): View {
        val columns = if (buttons.size <= ACTION_ICONS_IN_ONE_ROW) {
            maxOf(ACTION_ICON_COLUMNS, buttons.size)
        } else {
            ACTION_ICON_COLUMNS
        }
        // They come out of the bar of an earlier assembly.
        buttons.forEach { (it.parent as? ViewGroup)?.removeView(it) }
        val rows = buttons.asReversed().chunked(columns).map { it.asReversed() }.asReversed()
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, context.dp(ACTION_BAR_PAD_DP), 0, context.dp(ACTION_BAR_PAD_DP))
            background = if (bubbles) {
                GradientDrawable().apply {
                    setColor(barColor)
                    cornerRadius = context.dp(cornerRadiusDp).toFloat()
                }
            } else {
                ColorDrawable(barColor)
            }
            if (bubbles) elevation = this@SupernovaPopupMenu.elevation
            rows.forEach { row ->
                val places = ActionIconRow(context, columns)
                row.forEachIndexed { index, button -> places.place(columns - row.size + index, button) }
                addView(
                    places,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(ACTION_ICON_DP))
                )
            }
        }
    }

    // An action as an icon alone: its name is its tooltip (held) and what a
    // screen reader says.
    private fun addActionIcon(label: CharSequence, @DrawableRes icon: Int, onClick: () -> Unit): View =
        ImageView(context).apply {
            setImageResource(icon)
            scaleType = ImageView.ScaleType.CENTER
            imageTintList = ColorStateList.valueOf(textColor)
            foreground = rippleDrawable()
            contentDescription = label
            androidx.appcompat.widget.TooltipCompat.setTooltipText(this, label)
            setOnClickListener {
                dismiss()
                onClick()
            }
        }

    // App shortcuts render with their own badged icon, untinted (the
    // caller's stand-in for one without, or the system's). A held
    // shortcut can be dragged out onto the home screen: onLongPress arms that
    // with the row, and this menu's own window (window) carries the gesture;
    // the dots at the row's end say so.
    fun addShortcut(
        label: CharSequence,
        icon: Drawable?,
        onLongPress: ((View) -> Unit)? = null,
        onClick: () -> Unit
    ) {
        beginGroup(Group.SHORTCUT)
        val art = MenuIcon.Art(icon ?: context.packageManager.defaultActivityIcon)
        val row = buildRow(label, art, sub = false, onClick)
        if (onLongPress != null) {
            row.setOnLongClickListener { view ->
                view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                onLongPress(view)
                true
            }
            row.stretch = View(context).also { row.addView(it, LinearLayout.LayoutParams(0, 0, 0f)) }
            row.addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_menu_drag_handle)
                    scaleType = ImageView.ScaleType.CENTER
                    imageTintList = ColorStateList.valueOf(textColor)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },
                LinearLayout.LayoutParams(context.dp(MenuIcon.GLYPH_DP), context.dp(MenuIcon.GLYPH_DP))
            )
        }
        val parent = shortcutCard ?: sections.getValue(Group.SHORTCUT)
        if (onFlatCard() && parent.childCount > 0) parent.addView(rowDivider())
        addGroupRow(row, parent)
        rowCount++
    }

    // The menu's window, for a drag taken out of it: its touches can be handed
    // to the drag engine (setTouchInterceptor), and the engine keeps it open,
    // hidden, until the drop.
    val window: PopupWindow get() = popup

    // The tile group rows are going into while a grouped shortcut or
    // notification group is open; null otherwise.
    private var tileGroup: LinearLayout? = null

    // The cards and tile groups, which sit in from the slab's edges.
    private val insetGroups = mutableListOf<LinearLayout>()

    // The grouped look: each row a filled tile two dp from the next, and
    // the group's rounded outline clipping the outer corners of the first
    // and last. Inset like the shortcut card, and rounded to sit concentric
    // with the menu's corners.
    private fun newTileGroup(group: Group): LinearLayout = LinearLayout(context).apply {
        val section = sections.getValue(group)
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(0)
            cornerRadius = context.dp(if (style == PopupMenuStyle.ANDROID12) 20 else 12).toFloat()
        }
        clipToOutline = true
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            leftMargin = context.dp(GROUP_INSET_DP)
            rightMargin = context.dp(GROUP_INSET_DP)
            bottomMargin = context.dp(GROUP_GAP_DP)
        }
        section.addView(this)
        insetGroups += this
    }

    // A row inside the shortcut card or a tile group gives back the group's
    // inset, so its icon and label line up with the slab's own rows.
    private fun addGroupRow(row: View, parent: LinearLayout) {
        val tiles = tileGroup
        if (sheet) {
            row.setPaddingRelative(context.dp(SHEET_ROW_START_DP), row.paddingTop, row.paddingEnd, row.paddingBottom)
        } else if (tiles != null || parent === shortcutCard) {
            row.setPaddingRelative(
                row.paddingStart - context.dp(GROUP_INSET_DP), row.paddingTop, row.paddingEnd, row.paddingBottom
            )
        }
        if (bubbles) setBubbleGap(row, parent)
        if (tiles == null) {
            parent.addView(row)
            return
        }
        row.background = GradientDrawable().apply { setColor((0x1F shl 24) or (textColor and 0xFFFFFF)) }
        (row.layoutParams as LinearLayout.LayoutParams).topMargin = if (tiles.childCount > 0) context.dp(2) else 0
        tiles.addView(row)
    }

    // Bubbles stand BUBBLE_GAP_DP apart.
    private fun setBubbleGap(view: View, parent: ViewGroup) {
        val gap = if (parent.childCount > 0) context.dp(BUBBLE_GAP_DP) else 0
        (view.layoutParams as LinearLayout.LayoutParams).topMargin = gap
    }

    // The shortcut group's card (cardBackground mode), created on the first
    // shortcut row: a slightly text-tinted rounded slab inset from the edges.
    private var shortcutCard: LinearLayout? = null

    private fun ensureShortcutCard(): LinearLayout = shortcutCard ?: LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor((0x14 shl 24) or (textColor and 0xFFFFFF))
            cornerRadius = context.dp(12).toFloat()
        }
        clipToOutline = true
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            leftMargin = context.dp(GROUP_INSET_DP)
            rightMargin = context.dp(GROUP_INSET_DP)
            bottomMargin = context.dp(GROUP_GAP_DP)
        }
        sections.getValue(Group.SHORTCUT).addView(this)
        insetGroups += this
        shortcutCard = this
    }

    // The groups in the content, in the order the menu is read from the
    // icon outwards: an anchored menu below its icon has its shortcuts
    // before its actions, and its rows the other way round.
    private fun assemble(above: Boolean) {
        content.removeAllViews()
        fillActions(above)
        val order = if (anchored && !above) {
            listOf(Group.NOTIFICATION, Group.SHORTCUT, Group.MAIN)
        } else {
            listOf(Group.NOTIFICATION, Group.MAIN, Group.SHORTCUT)
        }
        var previous: Group? = null
        order.filter { sections.getValue(it).childCount > 0 }.forEach { group ->
            val section = sections.getValue(group)
            previous?.let { separator(it, group) }?.let(content::addView)
            section.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { if (bubbles && content.childCount > 0) topMargin = context.dp(BUBBLE_GAP_DP) }
            content.addView(section)
            previous = group
        }
        // A card or tiles stand off what is above them, unless nothing is.
        val first = (content.getChildAt(0) as? ViewGroup)?.getChildAt(0)
        insetGroups.forEach {
            (it.layoutParams as LinearLayout.LayoutParams).topMargin = if (it === first) 0 else context.dp(GROUP_GAP_DP)
        }
    }

    // The actions, as a bar or as rows.
    private fun fillActions(above: Boolean) {
        val main = sections.getValue(Group.MAIN)
        main.removeAllViews()
        val ordered = orderedActions().map { it.view }
        if (actionIcons) {
            if (ordered.isNotEmpty()) main.addView(actionBar(ordered))
            return
        }
        (if (anchored && !above) ordered.asReversed() else ordered).forEach {
            if (bubbles) setBubbleGap(it, main)
            main.addView(it)
        }
    }

    // What sets two groups apart: a divider in the slab, a space in the
    // Android 12 look, nothing between bubbles or around a card or tiles,
    // which carry margins of their own.
    private fun separator(before: Group, after: Group): View? {
        fun inSlab(group: Group) = !bubbles && !(grouped && group != Group.MAIN) &&
            !(cardBackground && group == Group.SHORTCUT)
        return when {
            againstBar(before, after) || !inSlab(before) || !inSlab(after) -> null
            style == PopupMenuStyle.ANDROID12 -> Rule(context).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(6))
            }
            else -> divider()
        }
    }

    // A card has no line between its shortcuts and the icon bar: the bar has its own tone.
    private fun againstBar(before: Group, after: Group) =
        style == PopupMenuStyle.BLOCK && actionIcons && (before == Group.MAIN || after == Group.MAIN)

    // The menu as built, never shown: the Icons & labels preview draws it
    // beside its icons.
    fun previewView(): View {
        if (sheet) assembleSheet(navInset = 0) else assemble(above = false)
        return shadowRoom
    }

    // touchX is where the finger went down, in window coordinates. An icon is
    // small enough that its own edge is the same answer, but a drawer row in
    // list style runs the full width of the screen, and a menu pinned to that
    // row's leading edge opens nowhere near the finger that opened it. Callers
    // with no touch to point at pass nothing and get the anchor's edge. An
    // anchored menu places itself by its icon instead.
    fun show(anchor: View, touchX: Float? = null): SupernovaPopupMenu =
        if (sheet) showSheet(anchor) else showMenu(anchor, touchX)

    private fun showMenu(anchor: View, touchX: Float?): SupernovaPopupMenu {
        // Before measuring: a menu long-pressed out of the drawer or the
        // search overlay opens with the keyboard up otherwise.
        anchor.hideKeyboardForWindow()
        assemble(above = false)

        // Placed absolutely rather than as a drop-down: showAsDropDown only
        // slides a too-tall popup, it doesn't flip it, so an anchor near the
        // screen bottom pushes rows under the nav bar - and its offsets mirror
        // themselves under a right-to-left layout, where one measured from a
        // touch must not.
        val window = anchor.rootView
        val pad = context.dp(SHADOW_PAD_DP)
        val root = popup.contentView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(window.width, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(window.height, View.MeasureSpec.AT_MOST)
        )
        // The measurement includes the shadow gutter; the menu people see is
        // what sits inside it.
        val cardWidth = root.measuredWidth - pad * 2
        val cardHeight = root.measuredHeight - pad * 2

        // The icon the menu points at, when it is anchored: the picture, not
        // the cell with its label.
        val target = if (anchored) anchor.findViewById<View>(R.id.icon) ?: anchor else anchor
        val location = IntArray(2)
        target.getLocationInWindow(location)
        // Centred on the cell, as its label and badge are, not on the icon view.
        val cell = IntArray(2)
        anchor.getLocationInWindow(cell)
        val anchorX = cell[0] + anchor.width / 2f
        // Positions are the popup window's, and the window is the menu plus
        // its shadow gutter on every side - so what is clamped to the screen is
        // the menu, and the offsets handed to the window are the menu's minus
        // the gutter. The gutter is allowed off-screen (isClippingEnabled),
        // which is what lets the menu land exactly where it was asked to.
        popup.width = cardWidth + pad * 2
        popup.height = cardHeight + pad * 2

        val edge = context.dp(8)
        // The window runs under the navigation bar, whose buttons draw over
        // anything there: a menu reaching into it (one off the drawer's
        // bottom tab bar) had its last row under them.
        val insets = androidx.core.view.ViewCompat.getRootWindowInsets(anchor)
        val navBar = insets?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        val statusBar = insets?.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars())?.top ?: 0
        val originX = if (anchored) anchorX else touchX ?: (location[0] + target.width / 2f)
        val cardLeft: Int
        val cardTop: Int
        val above: Boolean
        if (anchored) {
            val gap = context.dp(ANCHOR_GAP_DP)
            above = location[1] - gap - cardHeight >= statusBar + edge
            cardTop = (if (above) location[1] - gap - cardHeight else location[1] + target.height + gap)
                .coerceIn(edge, maxOf(edge, window.height - navBar - cardHeight - edge))
            cardLeft = anchoredLeft(originX, cardWidth, window.width)
        } else {
            val spaceBelow = window.height - navBar - (location[1] + target.height)
            val gap = context.dp(2)
            above = spaceBelow < cardHeight + gap
            cardTop = (if (above) location[1] - cardHeight - gap else location[1] + target.height + gap)
                .coerceAtLeast(edge)
            cardLeft = (touchX?.toInt() ?: location[0])
                .coerceIn(edge, maxOf(edge, window.width - cardWidth - edge))
        }
        if (anchored) {
            assemble(above)
            showArrow(originX - cardLeft, above)
        }
        // The application window's token, never the anchor's own: a folder
        // card is itself a panel window, and the window manager refuses a
        // panel whose parent is another panel (BadTokenException on a member
        // long-press). The card fills the window, so its coordinates are the
        // window's too.
        val appWindow = (context as? android.app.Activity)?.window?.decorView ?: anchor
        // Out of the touch, or the anchor's middle, along the edge it faces.
        val pivotX = pad + (originX - cardLeft).coerceIn(0f, cardWidth.toFloat())
        val pivotY = pad + if (above) cardHeight.toFloat() else 0f
        MenuMotion.show(popup, MenuMotion.Origin(pivotX, pivotY), speed, folds = true) {
            popup.showAtLocation(appWindow, Gravity.NO_GRAVITY, cardLeft - pad, cardTop - pad)
        }
        return this
    }

    // The sheet: notifications, then the actions as tiles, then the shortcuts,
    // under the item's own icon and name.
    private fun assembleSheet(navInset: Int) {
        content.removeAllViews()
        val side = context.dp(SHEET_SIDE_DP)
        content.setPadding(side, context.dp(SHEET_TOP_DP), side, context.dp(SHEET_BOTTOM_DP) + navInset)
        // What the finger takes to pull the sheet down: the handle and the header.
        sheetTop = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(SheetParts.grab(context, textColor))
            headerView?.let(::addView)
        }
        content.addView(sheetTop)
        val tiles = orderedActions().map { it.view }
        val blocks = listOfNotNull(
            sections.getValue(Group.NOTIFICATION),
            tiles.takeIf { it.isNotEmpty() }?.let { SheetParts.grid(context, it) },
            sections.getValue(Group.SHORTCUT)
        ).filter { it !is ViewGroup || it.childCount > 0 }
        var first = true
        blocks.forEach {
            it.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { if (!first) topMargin = context.dp(GROUP_GAP_DP + 2) }
            content.addView(it)
            first = false
        }
    }

    // The icon and name of the item the menu was opened from, where the anchor has them.
    private fun sheetHeader(anchor: View): View? {
        val icon = anchor.findViewById<ImageView>(R.id.icon)?.drawable
        val label = anchor.findViewById<TextView>(R.id.label)?.text
        return if (icon == null || label == null) null else SheetParts.header(context, icon, label, textColor)
    }

    // The sheet's window covers the screen: what is above the sheet is its
    // scrim, and a tap on it closes the menu. (A dim behind a window that lets
    // touches through would block them: the system treats the dim as
    // another app's overlay.)
    private fun showSheet(anchor: View): SupernovaPopupMenu {
        anchor.hideKeyboardForWindow()
        // The activity's window, never the anchor's own: an app in a folder is
        // pressed in the folder card's smaller window, and a sheet sized to it
        // would stop short of the screen's bottom.
        val appWindow = (context as? android.app.Activity)?.window?.decorView ?: anchor.rootView
        val navBar = ViewCompat.getRootWindowInsets(appWindow)
            ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        headerView = sheetHeader(anchor)
        assembleSheet(navBar)
        shadowRoom.isClickable = true
        val scrim = android.widget.FrameLayout(context).apply {
            setBackgroundColor(SheetParts.SCRIM)
            setOnClickListener { dismiss() }
            addView(
                shadowRoom,
                android.widget.FrameLayout.LayoutParams(
                    minOf(appWindow.width, context.dp(SHEET_MAX_WIDTH_DP)),
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                )
            )
        }
        sheetTop?.let { SheetParts.dragToClose(it, shadowRoom, scrim) { popup.dismiss() } }
        popup.contentView = scrim
        popup.width = appWindow.width
        popup.height = appWindow.height
        popup.animationStyle = if (speed > 0f) R.style.Animation_Supernova_BottomSheet else 0
        popup.showAtLocation(appWindow, Gravity.NO_GRAVITY, 0, 0)
        return this
    }

    // Centred on its icon in the middle of the screen; else on the side the
    // icon is nearer to, with the arrow ARROW_INSET_DP from the menu's edge.
    private fun anchoredLeft(iconCenter: Float, cardWidth: Int, windowWidth: Int): Int {
        val margin = context.dp(SCREEN_MARGIN_DP)
        val middle = windowWidth / 2f
        val left = when {
            abs(iconCenter - middle) < context.dp(MIDDLE_DP) -> iconCenter - cardWidth / 2f
            iconCenter < middle -> iconCenter - context.dp(ARROW_INSET_DP)
            else -> iconCenter + context.dp(ARROW_INSET_DP) - cardWidth
        }
        return left.toInt().coerceIn(margin, maxOf(margin, windowWidth - cardWidth - margin))
    }

    // The arrow on the menu's edge facing its icon, in the surface's colour
    // and at the lift the menu has, so that it draws over the menu's shadow.
    private fun showArrow(centerX: Float, above: Boolean) {
        val width = context.dp(ARROW_WIDTH_DP)
        val height = context.dp(ARROW_HEIGHT_DP)
        val arrow = object : View(context) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = surfaceColor
                pathEffect = CornerPathEffect(context.dp(ARROW_ROUNDING_DP).toFloat())
            }
            private val shape = Path()

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                shape.rewind()
                if (above) {
                    shape.moveTo(0f, 0f)
                    shape.lineTo(w, 0f)
                    shape.lineTo(w / 2f, h)
                } else {
                    shape.moveTo(0f, h)
                    shape.lineTo(w, h)
                    shape.lineTo(w / 2f, 0f)
                }
                shape.close()
                canvas.drawPath(shape, paint)
            }
        }.apply {
            elevation = this@SupernovaPopupMenu.elevation
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        shadowRoom.addView(
            arrow,
            android.widget.FrameLayout.LayoutParams(
                width, height, Gravity.START or if (above) Gravity.BOTTOM else Gravity.TOP
            ).apply {
                // The menu's edge is the scroller's padding in from the window's.
                val inset = if (bubbles) context.dp(BUBBLE_SHADOW_ROOM_DP) else 0
                marginStart = inset + (centerX - width / 2f).toInt()
                if (above) bottomMargin = inset - height else topMargin = inset - height
            }
        )
    }

    fun dismiss() = popup.dismiss()

    private fun beginGroup(group: Group) {
        // Bubbles separate rows by their own margins; no dividers or cards.
        if (bubbles) return
        // A tile group stands apart by its own margins: no divider or card.
        if (grouped && group != Group.MAIN) {
            if (lastGroup != group) tileGroup = newTileGroup(group)
            lastGroup = group
            return
        }
        tileGroup = null
        // Card mode replaces the shortcut group's divider with the card slab.
        if (cardBackground && group == Group.SHORTCUT && lastGroup != group) ensureShortcutCard()
        lastGroup = group
    }

    private fun buildRow(
        label: CharSequence,
        icon: MenuIcon,
        sub: Boolean,
        onClick: () -> Unit
    ): MenuRow {
        val iconView = MenuIcon.view(context, icon, textColor)
        val row = MenuRow(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // A notification line is as tall as its text; the other rows
            // are a full-size touch target.
            val vPad = if (!sub) 0 else if (style == PopupMenuStyle.ANDROID12) 13 else 11
            minimumHeight = if (sub) 0 else context.dp(ROW_HEIGHT_DP)
            setPaddingRelative(
                MenuIcon.rowStart(icon, iconView), context.dp(vPad),
                context.dp(MenuIcon.ROW_END_DP), context.dp(vPad)
            )
            if (bubbles) {
                background = GradientDrawable().apply {
                    setColor(surfaceColor)
                    cornerRadius = context.dp(cornerRadiusDp).toFloat()
                }
                clipToOutline = true
                elevation = this@SupernovaPopupMenu.elevation
            }
            foreground = rippleDrawable()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                dismiss()
                onClick()
            }
        }
        row.addView(iconView)
        row.addView(
            FadingTextView(context).apply {
                text = label
                maxLines = 1
                maxWidth = context.dp(220)
                setTextColor(if (sub) subTextColor else textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (sub) 13f else 14f)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        return row
    }

    private fun onFlatCard() = style == PopupMenuStyle.BLOCK && tileGroup == null && shortcutCard == null

    // Between two shortcuts of a flat card: a thin line from the labels' start to the edge.
    private fun rowDivider(): View = Rule(context).apply {
        setBackgroundColor(dividerColor)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, context.dp(ROW_DIVIDER_DP).toInt().coerceAtLeast(1)
        ).apply { marginStart = context.dp(ROW_DIVIDER_START_DP) }
    }

    private fun divider(): View = Rule(context).apply {
        setBackgroundColor(dividerColor)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, context.dp(1)
        ).apply {
            topMargin = context.dp(6)
            bottomMargin = context.dp(6)
            marginStart = context.dp(14)
            marginEnd = context.dp(14)
        }
    }

    private fun rippleDrawable(): Drawable? {
        val value = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
        return if (value.resourceId != 0) context.getDrawable(value.resourceId) else null
    }

    // A line or a gap across the menu: as wide as the room it is given and no
    // wider on its own, which a plain View under a loose limit is, so a menu
    // with a divider in it came out as wide as the screen allows.
    private class Rule(context: Context) : View(context) {
        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val exact = MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY
            setMeasuredDimension(if (exact) MeasureSpec.getSize(widthSpec) else 0, getDefaultSize(0, heightSpec))
        }
    }

    // A row of the menu. Its stretch, a view between its label and what ends
    // it, takes the room the row is given beyond what it needs: a weight does
    // not wait for the row to be given any, and would have the menu as wide as
    // the screen.
    private class MenuRow(context: Context) : LinearLayout(context) {
        var stretch: View? = null

        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val room = MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY
            (stretch?.layoutParams as? LayoutParams)?.weight = if (room) 1f else 0f
            super.onMeasure(widthSpec, heightSpec)
        }
    }

    // A row of the icon bar: COLUMNS places from the first icon's centre to
    // the last's, ICON_CENTER_DP in from each edge, an icon in some of them.
    // A place is as wide as the icons are apart, up to a full touch target.
    private class ActionIconRow(context: Context, private val columns: Int) : ViewGroup(context) {
        private val places = arrayOfNulls<View>(columns)

        fun place(column: Int, button: View) {
            places[column] = button
            addView(button)
        }

        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val width = resolveSize(context.dp(ACTION_ROW_MIN_WIDTH_DP), widthSpec)
            val height = context.dp(ACTION_ICON_DP)
            val touch = minOf(context.dp(ACTION_ICON_DP), step(width).toInt())
            children.forEach {
                it.measure(
                    MeasureSpec.makeMeasureSpec(touch, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
                )
            }
            setMeasuredDimension(width, height)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val first = context.dp(ACTION_ICON_CENTER_DP).toFloat()
            val step = step(r - l)
            places.forEachIndexed { column, button ->
                button ?: return@forEachIndexed
                val center = first + column * step
                button.layout(
                    (center - button.measuredWidth / 2f).toInt(), 0,
                    (center + button.measuredWidth / 2f).toInt(), button.measuredHeight
                )
            }
        }

        private fun step(width: Int): Float =
            if (columns > 1) (width - 2f * context.dp(ACTION_ICON_CENTER_DP)) / (columns - 1) else 0f
    }

    companion object {
        // The menu's lift, and the room the window leaves around it for the
        // shadow that lift casts.
        // The gutter is generous against the lift on purpose: a material
        // shadow reaches about twice its elevation below the card, and a
        // gutter that merely looks roomy cuts the gradient off mid-fade,
        // leaving a hard line under the menu. Overshooting is free - the
        // gutter is transparent and may hang off the screen.
        private const val ELEVATION_DP = 8
        private const val SHADOW_PAD_DP = 22
        // A bubble's, and the room its scroller leaves for it inside the gutter.
        private const val BUBBLE_ELEVATION_DP = 3
        private const val BUBBLE_SHADOW_ROOM_DP = 6
        private const val BUBBLE_GAP_DP = 4
        // A row, and the bar of action icons: 56dp tall with one row of them.
        private const val ROW_HEIGHT_DP = 56
        private const val ANDROID12_PAD_DP = 10
        // The sheet's padding round its content, and the widest it opens.
        private const val SHEET_SIDE_DP = 14
        private const val SHEET_ROW_START_DP = 14
        private const val SHEET_TOP_DP = 8
        private const val SHEET_BOTTOM_DP = 18
        private const val SHEET_MAX_WIDTH_DP = 560
        private const val ANDROID12_CORNER_DP = 28
        // The action icons: a touch target 48dp tall round a 24dp glyph, in
        // places 4 or, up to five of them, as many as there are across the
        // bar; the bar's own padding above and below.
        private const val ACTION_ICON_DP = 48
        private const val ACTION_ICON_COLUMNS = 4
        private const val ACTION_ICONS_IN_ONE_ROW = 5
        private const val ACTION_BAR_PAD_DP = 4
        private const val ACTION_ICON_CENTER_DP = 28
        private const val ACTION_ROW_MIN_WIDTH_DP = 216
        private const val BAR_WASH_ALPHA = 0x22
        private const val CARD_BAR_WASH_ALPHA = 0x14
        private const val DIVIDER_ALPHA = 0x1C
        // The line between two shortcuts on a card, starting under the label.
        private const val ROW_DIVIDER_DP = 0.67f
        private const val ROW_DIVIDER_START_DP = 42
        private const val NOTIFICATION_ICON_DP = 18
        private const val DIMMED_ALPHA = 0.38f
        // How far the shortcut card and tile groups sit in from the edge.
        private const val GROUP_INSET_DP = 8
        // The room above and below a card or tile group of the slab.
        private const val GROUP_GAP_DP = 6
        // An anchored menu: its distance from the icon, the arrow that bridges
        // it, how far the arrow sits from the menu's edge when the icon is not in
        // the screen's middle (MIDDLE_DP either side), and the margin the menu
        // keeps from the screen's.
        private const val ANCHOR_GAP_DP = 16
        private const val ARROW_WIDTH_DP = 11
        private const val ARROW_HEIGHT_DP = 7
        private const val ARROW_ROUNDING_DP = 2
        private const val ARROW_INSET_DP = 26
        private const val SCREEN_MARGIN_DP = 10
        private const val MIDDLE_DP = 8
    }
}
