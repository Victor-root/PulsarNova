package com.supernova.launcher.ui.settings.preview

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import com.supernova.launcher.R
import com.supernova.launcher.data.DOCK_MARGIN_DEFAULT_DP
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.BadgeLook
import com.supernova.launcher.ui.IconShrink
import com.supernova.launcher.ui.allTabName
import com.supernova.launcher.ui.autoDrawerColumns
import com.supernova.launcher.ui.BottomChrome
import com.supernova.launcher.ui.DockBackgroundDrawable
import com.supernova.launcher.ui.DockBgStyle
import com.supernova.launcher.ui.FolderIconDrawable
import com.supernova.launcher.ui.folderCardShadow
import com.supernova.launcher.ui.IconFitRoom
import com.supernova.launcher.ui.FolderHead
import com.supernova.launcher.ui.FolderMeasures
import com.supernova.launcher.ui.LabelContext
import com.supernova.launcher.ui.LabelFont
import com.supernova.launcher.ui.LabelStyler
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.HomeBarButtons
import com.supernova.launcher.ui.SearchBarButtons
import com.supernova.launcher.ui.SearchBarLogo
import com.supernova.launcher.ui.SearchBarChip
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.SearchMarks
import com.supernova.launcher.ui.SearchBarView
import com.supernova.launcher.ui.TopShade
import com.supernova.launcher.ui.dp
import com.supernova.launcher.ui.settings.PreviewKind
import com.supernova.launcher.ui.settings.SurfaceOpacity
import com.supernova.launcher.ui.textSizeOf
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.SurfaceId

// Renders one PreviewKind from a LauncherPrefs snapshot. bind() rebuilds the
// tree and resolves surface colors (committed prefs only); tick() runs on
// every slider drag frame and may only mutate cheap view properties - no
// inflation, no Styles.resolve, no drawable construction.
class SettingsPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    // One stop for a screen reader: "Preview", not every sample label in
    // the fake home screen it draws.
    init {
        contentDescription = context.getString(com.supernova.launcher.R.string.a11y_preview)
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    private var kind: PreviewKind? = null

    // The home page runs to the card's edges, and the drawer's previews paint
    // the drawer's own surface to them, so the pinned card shows that one colour rather than a strip of it on
    // the card's (SettingsActivity sizes the card around them).
    val fillsPane: Boolean
        get() = kind == PreviewKind.HOME || kind == PreviewKind.DRAWER ||
            kind == PreviewKind.DRAWER_SEARCH_BAR || kind == PreviewKind.DOCK ||
            (kind == PreviewKind.SEARCH && searchFillsScreen)

    // The full-screen search window, which paints the whole card rather
    // than sitting in it with a band of the card above and below (#334).
    private var searchFillsScreen = false

    // The dock's card is as tall as the dock and a strip of wallpaper above
    // it, not the card's usual minimum, which left most of it empty (#334).
    val keepsPaneHeight: Boolean
        get() = fillsPane && kind != PreviewKind.DOCK

    private val iconViews = mutableListOf<PreviewIcon>()
    // The dock's icon size bar ticks this view as it moves
    // (see onMeasure).
    private var keepsLargestIconRoom = false
    private val labelViews = mutableListOf<com.supernova.launcher.ui.FadingTextView>()
    private val slotViews = mutableListOf<View>()
    private var surfaceBg: android.graphics.drawable.Drawable? = null
    // Folder preview: the open window's card, its background and its title, so
    // a tick can move radius, shadow and the name without rebuilding.
    private var folderCard: View? = null
    private var folderCardBg: android.graphics.drawable.Drawable? = null
    private var folderTitleView: TextView? = null
    // Search preview: the result rows keyed by the toggle that owns them, so a
    // tick can show and hide them without rebuilding the window.
    private val searchRows = mutableMapOf<String, View>()
    private var searchText = 0
    private var searchAppsSecondRow: View? = null
    // Desktop search bar preview: the bar itself, and the surface it wears,
    // resolved once at bind so a slider frame only re-applies the config.
    private var searchBar: SearchBarView? = null
    private var searchBarSurface: com.supernova.launcher.ui.theme.ResolvedSurface? = null
    // Drawer field preview: the field's pill and start icon, on the drawer's
    // own surface (searchBarSurface holds the DRAWER colours for it).
    private var drawerField: View? = null
    private var drawerFieldPill: GradientDrawable? = null
    private var drawerFieldIcon: ImageView? = null
    // App drawer preview: the top of the drawer's list.
    private var drawerList: DrawerListStrip? = null
    // The drawer's tab bar, null without one, and whether it sits below the
    // list: the vertical padding goes outside it (applyDrawerPadding).
    private var drawerTabsView: View? = null
    private var drawerTabsBelow = false
    // Home screen preview: a band of the user's own page. Kept from one bind
    // to the next, with the widgets it hosts.
    private var homeStrip: HomePageStrip? = null
    private var ownHome: OwnHome? = null
    // Dock: its bar, which the padding bars move, and how far its background
    // runs under the navigation bar.
    private var dockBar: View? = null
    private var dockUnderNav = 0
    // Folder window: its cells, re-sized as the icon size bar moves, the
    // column count they were laid out for, and the app count by the name.
    private val folderCells = mutableListOf<View>()
    private var folderColumnCount = 0
    private var folderNameRow: View? = null
    private var folderCountView: TextView? = null
    // Icons & labels: the badged icon, re-badged as the badge bars move,
    // and the icon that wears the swipe mark.
    private var badgeIcon: ImageView? = null
    private var badgeRaw: Drawable? = null
    private var badgeLetter = ""
    private var badgeIconColor: Int? = null
    private var swipeIcon: ImageView? = null

    // Base RGB, captured at bind so a tick can recombine the surface color
    // without re-resolving.
    private var surfaceRgb = 0

    fun bind(kind: PreviewKind, prefs: LauncherPrefs, viewModel: LauncherViewModel) {
        this.kind = kind
        removeAllViews()
        // The pinned card reuses this view across pages.
        background = null
        iconViews.clear()
        labelViews.clear()
        slotViews.clear()
        surfaceBg = null
        folderCard = null
        folderCardBg = null
        folderTitleView = null
        searchRows.clear()
        searchFillsScreen = false
        searchAppsSecondRow = null
        searchBar = null
        searchBarSurface = null
        drawerField = null
        drawerFieldPill = null
        drawerFieldIcon = null
        drawerList = null
        drawerTabsView = null
        dockBar = null
        dockUnderNav = 0
        folderCells.clear()
        folderColumnCount = 0
        folderNameRow = null
        folderCountView = null
        badgeIcon = null
        badgeRaw = null
        swipeIcon = null
        keepsLargestIconRoom = kind == PreviewKind.DOCK

        when (kind) {
            PreviewKind.ICON_ROW -> buildIconRow(prefs, viewModel)
            PreviewKind.HOME -> buildHome(prefs, viewModel)
            PreviewKind.DOCK -> buildDock(prefs, viewModel)
            PreviewKind.FOLDER -> buildFolder(prefs, viewModel)
            PreviewKind.DRAWER -> buildDrawer(prefs, viewModel)
            PreviewKind.SEARCH -> buildSearch(prefs, viewModel)
            PreviewKind.SEARCH_BAR -> buildSearchBar(prefs)
            PreviewKind.DRAWER_SEARCH_BAR -> buildDrawerField(prefs)
        }
        tick(prefs)
    }

    fun tick(prefs: LauncherPrefs) {
        when (kind) {
            PreviewKind.ICON_ROW -> {
                sizeIcons(prefs.iconScale)
                styleLabels(prefs, visible = prefs.showLabels)
                tickIconMarks(prefs)
            }
            PreviewKind.HOME -> homeStrip?.update(prefs)
            PreviewKind.DOCK -> tickDock(prefs)
            PreviewKind.FOLDER -> tickFolder(prefs)
            PreviewKind.DRAWER -> tickDrawer(prefs)
            PreviewKind.SEARCH -> tickSearch(prefs)
            PreviewKind.SEARCH_BAR -> searchBarSurface?.let { surface ->
                val config = SearchBarConfig.decode(prefs.searchBarConfig).desktop
                // None leaves the strip empty, as the drawer's Hidden does.
                searchBar?.visibility =
                    if (com.supernova.launcher.ui.SearchBarPlacement.fromName(config.placement) ==
                        com.supernova.launcher.ui.SearchBarPlacement.NONE
                    ) INVISIBLE else VISIBLE
                searchBar?.apply(config, surface)
            }
            PreviewKind.DRAWER_SEARCH_BAR -> styleDrawerField(prefs)
            null -> Unit
        }
    }

    // Every preview sizes its icon boxes, as the surfaces it shows do, so a
    // label sits below its icon at any size instead of over a scaled one.
    // That relays the preview out, which is still cheap enough for a tick: a
    // few views.
    private fun sizeIcons(scale: Float) {
        val box = (dp(ICON_BASE_DP) * scale).toInt()
        for (icon in iconViews) icon.box = box
    }

    // The dock's icon size bar ticks this view as it moves, and a sized box
    // relays the strip out. So this preview keeps the height the largest size
    // would take and centres its strip in it, as the Home and drawer strips
    // keep a fixed height: dragging a bar never moves the list under the
    // finger.
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (!keepsLargestIconRoom) return
        // The tallest icon sets the strip's height. Slots split the width
        // unevenly by a pixel, so boxes held inside them can differ by one.
        val shown = iconViews.filter { it.isShown }
        val side = shown.maxOfOrNull { it.measuredHeight } ?: return
        // The dock is drawn at the screen's width and shrunk into the card,
        // so the room its icons may still take shrinks too; unscaled, a bigger icon made the whole card shorter (#334).
        val shrink = shown.firstOrNull()?.let(::drawnScale) ?: 1f
        val growth = (((dp(ICON_BASE_DP) * MAX_ICON_SCALE).toInt() - side) * shrink).toInt().coerceAtLeast(0)
        if (growth > 0) {
            setMeasuredDimension(measuredWidth, resolveSize(measuredHeight + growth, heightMeasureSpec))
        }
    }

    // How much a view is shrunk on screen by the frames between it and
    // this preview.
    private fun drawnScale(view: View): Float {
        var scale = 1f
        var current: View? = view
        while (current != null && current !== this) {
            scale *= current.scaleY
            current = current.parent as? View
        }
        return scale
    }

    // Previews sit on the settings surface, so by default a label's color
    // follows the theme to stay legible; the Home screen's sits on the
    // wallpaper and takes the home screen's own light default. The drawer,
    // folder and dock previews draw their surface, so their labels take its
    // text color, as the real ones do (LabelStyler).
    private fun styleLabels(
        prefs: LauncherPrefs,
        visible: Boolean,
        onWallpaper: Boolean = false,
        context: LabelContext = LabelContext.DESKTOP
    ) {
        for (label in labelViews) {
            label.visibility = if (visible) VISIBLE else GONE
            LabelStyler.apply(label, prefs, onWallpaper, context)
        }
    }

    private fun tickDock(prefs: LauncherPrefs) {
        com.supernova.launcher.ui.theme.SurfaceShapes.setColor(
            surfaceBg, withAlpha(storedAlpha(prefs, SurfaceId.DOCK) ?: prefs.dockBgOpacity)
        )
        (surfaceBg as? DockBackgroundDrawable)?.setSpec(DockBackgroundDrawable.spec(prefs))
        dockBar?.let { bar ->
            padDock(bar, prefs)
            val lp = bar.layoutParams as MarginLayoutParams
            val bottom = dockBottom(prefs)
            if (lp.bottomMargin != bottom) {
                lp.topMargin = dockTop(prefs)
                lp.bottomMargin = bottom
                bar.layoutParams = lp
            }
        }
        slotViews.forEachIndexed { index, slot ->
            slot.visibility = if (index < prefs.dockCount) VISIBLE else GONE
        }
        sizeIcons(
            if (prefs.dockMatchDesktop) prefs.iconScale else prefs.dockIconScale
        )
        // The dock's own switch alone, as on the real dock, and its colour:
        // the background's text, else the wallpaper's light default.
        styleLabels(prefs, visible = prefs.dockLabels, onWallpaper = true, context = LabelContext.DOCK)
    }

    private fun tickFolder(prefs: LauncherPrefs) {
        val scale = if (prefs.folderMatchDesktop) prefs.iconScale else prefs.folderIconScale
        // The cells grow with the icon size as the window's do.
        if (folderColumnCount > 0) {
            val measures = FolderMeasures.of(context, prefs)
            val cell = measures.cellWidth(folderColumnCount)
            val height = measures.cellHeight
            folderCells.filter { it.layoutParams.width != cell || it.layoutParams.height != height }.forEach { view ->
                view.layoutParams.width = cell
                view.layoutParams.height = height
                view.requestLayout()
            }
        }
        sizeIcons(scale)
        styleLabels(prefs, visible = prefs.folderLabels, context = LabelContext.FOLDER)
        folderNameRow?.visibility = if (prefs.folderShowName) VISIBLE else GONE
        folderCountView?.visibility = if (prefs.folderShowCount) VISIBLE else GONE
        folderCard?.elevation = if (prefs.folderCardShadow) dp(FOLDER_ELEVATION_DP).toFloat() else 0f
        // Radius rides the style config, so the slider lands here too.
        val radius = StyleConfig.decode(prefs.styleConfig)
            .styleFor(SurfaceId.FOLDER).cornerRadii?.firstOrNull()
            ?: DEFAULT_FOLDER_RADIUS_DP
        (folderCardBg as? GradientDrawable)?.cornerRadius =
            radius * resources.displayMetrics.density
    }

    private fun tickSearch(prefs: LauncherPrefs) {
        searchAppsSecondRow?.visibility = if (prefs.searchAppsOneRow) GONE else VISIBLE
        searchRows["calc"]?.visibility = if (prefs.searchCalculator) VISIBLE else GONE
        searchRows["contact"]?.visibility =
            if (prefs.searchContacts && !prefs.searchContactCards) VISIBLE else GONE
        searchRows["contactCard"]?.visibility =
            if (prefs.searchContacts && prefs.searchContactCards) VISIBLE else GONE
        searchRows["shortcut"]?.visibility = if (prefs.searchShortcuts) VISIBLE else GONE
        searchRows["folder"]?.visibility = if (prefs.searchFolders) VISIBLE else GONE
        searchRows["card"]?.visibility = if (prefs.searchCards) VISIBLE else GONE
        // The window's tiles are the drawer's, in the window's own text.
        styleLabels(prefs, visible = true, context = LabelContext.SEARCH)
        labelViews.forEach { it.setTextColor(searchText) }
    }

    private fun tickDrawer(prefs: LauncherPrefs) {
        com.supernova.launcher.ui.theme.SurfaceShapes.setColor(
            surfaceBg, withAlpha(storedAlpha(prefs, SurfaceId.DRAWER) ?: prefs.drawerBgOpacity)
        )
        val scale = if (prefs.drawerMatchDesktop) prefs.iconScale else prefs.drawerIconScale
        applyDrawerPadding(prefs, scale)
        styleDrawerField(prefs)
    }

    // An alpha the Style sheet stored for the surface, read from the prefs
    // being drawn: the opacity bar's frames clear it (SurfaceOpacity.preview),
    // so one captured at bind would hold the bar still.
    private fun storedAlpha(prefs: LauncherPrefs, id: SurfaceId): Float? =
        SurfaceOpacity.stored(context, prefs, id)

    private fun withAlpha(alpha: Float): Int =
        ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24) or surfaceRgb

    // A few icons as the home screen draws them, one badged and one with a
    // swipe mark, beside the long-press menu with its notification, an app
    // shortcut and its rows, shrunk to fit: every setting on the page shows.
    private fun buildIconRow(prefs: LauncherPrefs, viewModel: LauncherViewModel) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
        }
        val icons = newRow()
        val apps = sampleApps(viewModel, ICON_ROW_APPS + 1)
        apps.take(ICON_ROW_APPS).forEachIndexed { index, (app, icon) ->
            val column = iconColumn(icon, app.label, keepInsideSlot = true)
            column.setPadding(dp(2), 0, dp(2), 0)
            icons.addView(column, slotParams())
            val image = iconViews.last()
            when (index) {
                1 -> {
                    badgeIcon = image
                    badgeRaw = icon
                    badgeLetter = app.label.take(1).toString()
                    badgeIconColor = dominantColor(viewModel, app)
                }
                2 -> swipeIcon = image
            }
        }
        row.addView(icons, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(
            FitWidthFrame(context, keepsHeight = false).apply { addView(popupPreview(prefs, apps)) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, ICON_ROW_POPUP_WEIGHT)
        )
        addView(row, stripParams())
    }

    // The long-press menu as the popup settings build it; inert.
    private fun popupPreview(prefs: LauncherPrefs, apps: List<Pair<LaunchableApp, Drawable>>): View {
        val menu = com.supernova.launcher.ui.SupernovaPopupMenu(
            context, Styles.resolve(context, prefs).of(SurfaceId.POPUP), speed = 0f, prefs = prefs
        )
        menu.actionIcons = prefs.popupActionIcons
        menu.anchored = true
        if (prefs.popupNotifications) {
            menu.addNotification(
                apps.firstOrNull()?.first?.label?.toString().orEmpty(),
                context.getString(R.string.preview_popup_notification)
            ) {}
        }
        menu.addShortcut(
            context.getString(R.string.search_demo_shortcut), apps.lastOrNull()?.second?.copied(resources)
        ) {}
        menu.addRow(context.getString(R.string.remove), R.drawable.ic_menu_remove) {}
        menu.addRow(context.getString(R.string.widgets_row), R.drawable.ic_menu_widgets) {}
        menu.addRow(context.getString(R.string.app_info), R.drawable.ic_menu_info) {}
        menu.addRow(context.getString(R.string.edit), R.drawable.ic_menu_edit) {}
        return menu.previewView().apply {
            isClickable = false
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
    }

    // The badge and the swipe mark, re-drawn as the badge bars move.
    private fun tickIconMarks(prefs: LauncherPrefs) {
        val raw = badgeRaw
        if (raw != null) {
            badgeIcon?.setImageDrawable(
                if (prefs.badges) {
                    val style = com.supernova.launcher.ui.BadgeStyle.effective(prefs)
                    val face = if (style == com.supernova.launcher.ui.BadgeStyle.DYNAMIC) {
                        BadgeLook.samplePicture(badgeLetter, SAMPLE_FACE_PX)
                    } else {
                        null
                    }
                    BadgeLook.of(context, prefs)
                        .wrap(raw.copied(resources), SAMPLE_COUNT, badgeIconColor, face)
                } else {
                    raw
                }
            )
        }
        swipeIcon?.foreground = if (prefs.iconSwipeIndicator) {
            com.supernova.launcher.ui.SwipeIndicatorDrawable(
                resources.displayMetrics.density, labelViews.firstOrNull()?.currentTextColor ?: 0
            )
        } else {
            null
        }
    }

    // one height whatever the settings, so dragging a bar never moves the
    // list under the finger.
    // The bar as the home screen shows it, over the wallpaper, at its real
    // height and side inset; its buttons stay inert here.
    private fun buildSearchBar(prefs: LauncherPrefs) {
        searchBarSurface = Styles.resolve(context, prefs).of(SurfaceId.SEARCH_BAR)
        val bar = SearchBarView(context).apply {
            interactive = false
            isClickable = false
            isLongClickable = false
        }
        searchBar = bar
        addView(
            bar,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(BottomChrome.SEARCH_BAR_HEIGHT_DP)).apply {
                val inset = dp(SEARCH_BAR_INSET_DP)
                val pad = dp(SEARCH_BAR_PAD_DP)
                setMargins(inset, pad, inset, pad)
            }
        )
    }

    // The drawer's search field as the drawer draws it (DrawerController's
    // field styling), on a strip of the drawer's surface.
    private fun buildDrawerField(prefs: LauncherPrefs) {
        val styles = Styles.resolve(context, prefs)
        val surface = styles.of(SurfaceId.DRAWER_SEARCH_BAR)
        // On the drawer's own background, as it sits there: over the wallpaper
        // where that lets it through.
        setBackgroundColor(styles.of(SurfaceId.DRAWER).surface)
        addView(
            newDrawerField(prefs, surface),
            LayoutParams(LayoutParams.MATCH_PARENT, dp(SEARCH_BAR_HEIGHT_DP), Gravity.CENTER_VERTICAL).apply {
                val inset = dp(SEARCH_BAR_INSET_DP)
                val pad = dp(SEARCH_BAR_PAD_DP)
                setMargins(inset, pad, inset, pad)
            }
        )
    }

    // The field itself: start icon, hint and the drawer's action buttons,
    // styled by styleDrawerField. The Drawer search bar page and the App
    // drawer's sheet both show it.
    private fun newDrawerField(
        prefs: LauncherPrefs,
        surface: com.supernova.launcher.ui.theme.ResolvedSurface
    ): View {
        searchBarSurface = surface
        val pill = GradientDrawable()
        val field = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(SEARCH_BAR_INSET_DP), 0, dp(SEARCH_BAR_INSET_DP), 0)
            background = pill
        }
        val icon = ImageView(context)
        val logo = SearchBarLogo.fromName(SearchBarConfig.decode(prefs.searchBarConfig).drawer.logo)
        val wide = if (logo == SearchBarLogo.APPS) DRAWER_APPS_LOGO_DP else DRAWER_ICON_DP
        field.addView(icon, LinearLayout.LayoutParams(dp(wide), dp(DRAWER_ICON_DP)).apply {
            marginEnd = dp(DRAWER_ICON_GAP_DP)
        })
        field.addView(TextView(context).apply {
            if (SearchBarConfig.decode(prefs.searchBarConfig).drawer.hint) setText(R.string.search_apps)
            textSize = DRAWER_HINT_SP
            maxLines = 1
            setTextColor((DRAWER_HINT_ALPHA shl 24) or (surface.text and 0xFFFFFF))
        }, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        // The drawer's action buttons, inside the field as the drawer has them.
        val buttons = SearchBarButtons.decode(prefs.drawerActionButtons)
        buttons.forEach { button ->
            val width = if (button == SearchBarChip.DATE) LayoutParams.WRAP_CONTENT else dp(DRAWER_BUTTON_DP)
            field.addView(
                SearchBarButtons.view(context, button, surface.text, onClick = null),
                LinearLayout.LayoutParams(width, dp(DRAWER_BUTTON_DP))
            )
        }
        if (buttons.isNotEmpty()) field.setPaddingRelative(dp(SEARCH_BAR_INSET_DP), 0, dp(DRAWER_BUTTON_END_DP), 0)
        drawerField = field
        drawerFieldPill = pill
        drawerFieldIcon = icon
        return field
    }

    private fun styleDrawerField(prefs: LauncherPrefs) {
        val surface = searchBarSurface ?: return
        val config = SearchBarConfig.decode(prefs.searchBarConfig).drawer
        // Hidden leaves the strip empty, as the drawer has no field then.
        drawerField?.visibility =
            if (com.supernova.launcher.ui.DrawerBarPlacement.fromConfig(config) ==
                com.supernova.launcher.ui.DrawerBarPlacement.HIDDEN
            ) INVISIBLE else VISIBLE
        val density = resources.displayMetrics.density
        val max = com.supernova.launcher.ui.DrawerSearchBarConfig.MAX_RADIUS
        val glass = com.supernova.launcher.data.IconGlass.fromName(config.glass)
        drawerField?.background = if (glass == com.supernova.launcher.data.IconGlass.OFF) {
            drawerFieldPill
        } else {
            com.supernova.launcher.ui.GlassPillDrawable(glass, (config.radius ?: max).coerceIn(0, max) * density)
        }
        drawerFieldPill?.apply {
            cornerRadius = (config.radius ?: max).coerceIn(0, max) * density
            if (config.filled) {
                setColor(surface.surface)
                setStroke(0, android.graphics.Color.TRANSPARENT)
            } else {
                setColor(android.graphics.Color.TRANSPARENT)
                setStroke(dp(2), (DRAWER_STROKE_ALPHA shl 24) or (surface.text and 0xFFFFFF))
            }
        }
        drawerFieldIcon?.let {
            HomeBarButtons.showLogo(it, SearchBarLogo.fromName(config.logo), surface, config.logoMonochrome)
        }
        drawerField?.elevation = if (config.shadow) dp(DRAWER_SHADOW_DP).toFloat() else 0f
    }

    private fun buildHome(prefs: LauncherPrefs, viewModel: LauncherViewModel) {
        // The shade behind the status bar, under everything else.
        if (prefs.showScrims) {
            addView(View(context).apply { background = TopShade.drawable() },
                LayoutParams(LayoutParams.MATCH_PARENT, dp(TopShade.HEIGHT_DP), Gravity.TOP))
        }
        // The page sits above the page indicator when there is one (#365).
        val indicated = prefs.pageIndicatorStyle != com.supernova.launcher.ui.IndicatorStyle.NONE
        val home = ownHome(viewModel)
        val strip = homeStrip
            ?: HomePageStrip(context, viewModel, home) { homeSampleApps(viewModel, it) }.also { homeStrip = it }
        strip.onPageShown = {}
        addView(View(context), LayoutParams(LayoutParams.MATCH_PARENT, dp(HOME_HEIGHT_DP)))
        addView(
            strip,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(HOME_HEIGHT_DP - if (indicated) HOME_INDICATOR_DP else 0))
        )
        // The page indicator under the icons, always shown here (auto-hide
        // would leave nothing to look at), on the page shown; a home screen
        // of one page has it on the first of a few.
        if (indicated) {
            val indicator = com.supernova.launcher.ui.PageIndicatorView(context)
            val pages = home.pageCount()
            indicator.configure(
                prefs.pageIndicatorStyle, if (pages > 1) pages else HOME_PREVIEW_PAGES, false,
                com.supernova.launcher.ui.PageIndicatorView.colorFor(context, prefs),
                0f
            )
            strip.onPageShown = { page -> indicator.onPageScrolled(page, 0f) }
            addView(indicator, LayoutParams(LayoutParams.MATCH_PARENT, dp(HOME_INDICATOR_DP), Gravity.BOTTOM))
        }
        strip.bind(prefs)
    }

    // Resolved once per view: how to recognise the app the phone uses for
    // each everyday role below.
    private var homeRoles: List<(LaunchableApp) -> Boolean>? = null

    // An empty home screen is shown with the same everyday apps on every
    // phone - its own entry, then Calculator, Clock, Messages and Settings -
    // so it reads as a home screen rather than the top of the alphabet. Any
    // the phone lacks or hides are filled in from the drawer's order.
    private fun homeSampleApps(viewModel: LauncherViewModel, count: Int): List<LaunchableApp> {
        val roles = homeRoles ?: resolveHomeRoles().also { homeRoles = it }
        val apps = viewModel.visibleApps()
        val picked = LinkedHashSet<LaunchableApp>()
        for (role in roles) apps.firstOrNull(role)?.let(picked::add)
        for (app in apps) {
            if (picked.size >= count) break
            picked.add(app)
        }
        return picked.take(count)
    }

    private fun resolveHomeRoles(): List<(LaunchableApp) -> Boolean> {
        val pm = context.packageManager
        // The default handler where there is one; with several and no
        // default the system answers with its chooser, so take the first.
        fun handler(intent: android.content.Intent): String? = runCatching {
            pm.resolveActivity(intent, 0)?.activityInfo?.packageName?.takeIf { it != "android" }
                ?: pm.queryIntentActivities(intent, 0).firstOrNull()?.activityInfo?.packageName
        }.getOrNull()
        // A phone's own app can leave its role undeclared (Samsung's
        // calculator doesn't claim the calculator category), so with no
        // handler the role falls back to an app whose package names it.
        fun role(intent: android.content.Intent, packageHint: String? = null): (LaunchableApp) -> Boolean {
            val handler = handler(intent)
            return { app ->
                if (handler != null) app.packageName == handler
                else packageHint != null && app.packageName.contains(packageHint)
            }
        }
        val main = android.content.Intent.ACTION_MAIN
        val own = context.packageName
        return listOf(
            { app -> app.packageName == own },
            role(android.content.Intent.makeMainSelectorActivity(main, android.content.Intent.CATEGORY_APP_CALCULATOR), "calculator"),
            role(android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS), "clock"),
            role(android.content.Intent.makeMainSelectorActivity(main, android.content.Intent.CATEGORY_APP_MESSAGING)),
            role(android.content.Intent(android.provider.Settings.ACTION_SETTINGS))
        )
    }

    // The dock as the home screen lays it out, at the screen's width and
    // shrunk into the card, at its foot over the wallpaper: its background
    // floating clear of the navigation bar, resting on it (not inset), or
    // running under it (behind nav), and the dock's own padding inside.
    private fun buildDock(prefs: LauncherPrefs, viewModel: LauncherViewModel) {
        val resolved = Styles.resolve(context, prefs).of(SurfaceId.DOCK)
        surfaceRgb = resolved.surface and 0xFFFFFF

        dockUnderNav = if (prefs.dockBgStyle != DockBgStyle.NONE && prefs.dockBgBehindNav) navBarInset() else 0
        val bar = newRow()
        padDock(bar, prefs)
        dockBackground(prefs, resolved)?.let { drawable ->
            surfaceBg = drawable
            bar.background = drawable
        }
        // Every slot the dock can have, Big grid's included; binding shows
        // dockCount of them.
        val slots = com.supernova.launcher.data.GridLimits.DOCK_BIG
        val own = ownDock(prefs, viewModel)
        val samples by lazy { sampleCells(viewModel, slots) }
        repeat(slots) { index ->
            // An empty slot where the dock has a gap.
            val cell =
                if (own != null) own[index] ?: EMPTY_CELL else samples.getOrNull(index % samples.size.coerceAtLeast(1))
            // A dock item's own padding, which its box stays inside, so a
            // big icon stops growing where the dock's does.
            val column = cellColumn(cell ?: return@repeat)
            val padV = dp(DOCK_SLOT_PADDING_V_DP + DOCK_ITEM_PADDING_V_DP)
            column.setPadding(dp(DOCK_ITEM_PADDING_H_DP), padV, dp(DOCK_ITEM_PADDING_H_DP), padV)
            slotViews += column
            bar.addView(column, slotParams())
        }
        dockBar = bar
        addDockContent(bar, dockTop(prefs), dockBottom(prefs))
    }

    // The dock's height margin over its default, signed.
    private fun dockLift(prefs: LauncherPrefs): Int = dp(prefs.dockPaddingV) - dp(DOCK_MARGIN_DEFAULT_DP)

    // A background's room over the icons and under them, as on the home screen
    // (BottomChrome.plateTop); none without one.
    private fun padDock(bar: View, prefs: LauncherPrefs) {
        val side = dp(prefs.dockPaddingH)
        val plate = prefs.dockBgStyle != DockBgStyle.NONE
        val lift = dockLift(prefs)
        val top = if (plate) (dp(DOCK_PLATE_TOP_DP) + lift).coerceAtLeast(0) else 0
        val bottom = if (plate) dp(DOCK_SIDE_MARGIN_DP) + lift + dockUnderNav else 0
        if (listOf(side, top, bottom) != listOf(bar.paddingLeft, bar.paddingTop, bar.paddingBottom)) {
            bar.setPadding(side, top, side, bottom)
        }
    }

    // The wallpaper over the dock's bar: what its highest place needs, so the
    // bar rises without moving the list under the finger. A background grows
    // at both ends.
    private fun dockTop(prefs: LauncherPrefs): Int {
        val rise = dp(DOCK_PADDING_MAX_DP - prefs.dockPaddingV)
        if (prefs.dockBgStyle == DockBgStyle.NONE) return dp(DOCK_WALLPAPER_ABOVE_DP) + rise
        val cut = (dp(DOCK_PLATE_TOP_DP) + dockLift(prefs)).coerceAtMost(0)
        return dp(DOCK_WALLPAPER_ABOVE_DP) + 2 * rise + cut
    }

    // The room under the dock's bar.
    private fun dockBottom(prefs: LauncherPrefs): Int = when {
        prefs.dockBgStyle == DockBgStyle.NONE -> navBarInset() + dp(DOCK_SIDE_MARGIN_DP) + dockLift(prefs)
        prefs.dockBgBehindNav -> 0
        else -> navBarInset()
    }

    // The first dock page's items by slot, drawn as the dock draws them;
    // null when it is empty.
    private fun ownDock(prefs: LauncherPrefs, viewModel: LauncherViewModel): Map<Int, Cell>? =
        viewModel.dockItems()
            .filter { it.rank in 0 until prefs.dockCount && it.itemType != ItemType.WIDGET }
            .associate { it.rank to ownCell(it, viewModel) }
            .ifEmpty { null }

    // An icon with its name, and what puts its picture in.
    private class Cell(val label: String, val show: (ImageView) -> Unit)

    private fun cellColumn(cell: Cell): LinearLayout =
        iconColumn(0.toDrawable(), cell.label, labelLines = 2, keepInsideSlot = true)
            .also { cell.show(iconViews.last()) }

    private fun sampleCells(viewModel: LauncherViewModel, count: Int): List<Cell> =
        sampleApps(viewModel, count).map { (app, icon) ->
            Cell(app.label) { it.setImageDrawable(icon.copied(resources)) }
        }

    private fun ownCell(item: LauncherItem, viewModel: LauncherViewModel): Cell {
        val home = ownHome(viewModel)
        return Cell(home.label(item)) { view ->
            view.setImageDrawable(home.icon(item) { view.setImageDrawable(home.icon(item) {}) })
        }
    }

    private fun ownHome(viewModel: LauncherViewModel): OwnHome =
        ownHome ?: OwnHome(context, viewModel).also { ownHome = it }

    // The dock at the screen's width, shrunk into the card at its foot.
    private fun addDockContent(bar: View, top: Int, bottom: Int) {
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
        }
        content.addView(bar, matchWidth().apply {
            topMargin = top
            bottomMargin = bottom
        })
        addView(
            FitWidthFrame(context, keepsHeight = false, childWidth = resources.displayMetrics.widthPixels)
                .apply { addView(content) },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        )
    }

    // The dock's background, its bottom corners square when it runs under the
    // navigation bar.
    private fun dockBackground(
        prefs: LauncherPrefs,
        resolved: com.supernova.launcher.ui.theme.ResolvedSurface
    ): Drawable? = if (prefs.dockBgStyle == DockBgStyle.NONE) {
        null
    } else {
        DockBackgroundDrawable.of(prefs, resolved.surface, resources.displayMetrics.density, dockUnderNav)
    }

    // The navigation bar's height, which the dock clears or runs under.
    private fun navBarInset(): Int =
        androidx.core.view.ViewCompat.getRootWindowInsets(this)
            ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())?.bottom
            ?.takeIf { it > 0 }
            ?: dp(DEFAULT_NAV_DP)

    // Demo: the closed icon next to the window it opens, so every
    // setting in the section - icon appearance, window chrome, member grid -
    // shows up here.
    private fun buildFolder(prefs: LauncherPrefs, viewModel: LauncherViewModel) {
        val resolved = Styles.resolve(context, prefs).of(SurfaceId.FOLDER)
        surfaceRgb = resolved.surface and 0xFFFFFF

        val own = ownHome(viewModel).folder()
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        row.addView(
            if (own != null) ownFolderIcon(own, prefs, viewModel) else folderIconView(prefs, viewModel),
            LinearLayout.LayoutParams(dp(64), dp(64)).apply {
                marginStart = dp(10)
                marginEnd = dp(14)
            }
        )
        row.addView(
            folderWindowView(prefs, viewModel, resolved, own),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
        )
        addView(
            row,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply {
                topMargin = dp(10)
                bottomMargin = dp(10)
            }
        )
    }

    // The user's own folder, with the count a badged one shows.
    private fun ownFolderIcon(folder: LauncherItem, prefs: LauncherPrefs, viewModel: LauncherViewModel): View {
        val home = ownHome(viewModel)
        val image = ImageView(context)
        fun badged(icon: Drawable?): Drawable? = if (icon != null && prefs.badges && prefs.folderBadges) {
            BadgeLook.of(context, prefs).wrap(icon, SAMPLE_COUNT)
        } else {
            icon
        }
        val icon = home.bareIcon(folder) { image.setImageDrawable(badged(home.bareIcon(folder) {})) }
        image.setImageDrawable(badged(icon))
        return image
    }

    // A folder of sample apps, for a home screen without one.
    private fun folderIconView(prefs: LauncherPrefs, viewModel: LauncherViewModel): View {
        val resolved = Styles.resolve(context, prefs).of(SurfaceId.FOLDER)
        val sample = sampleApps(viewModel, FOLDER_SAMPLE_APPS)
        val icons = sample.map { it.second }
        val image = ImageView(context)
        val folderIcon =
            FolderIconDrawable(
                icons, dp(64),
                style = prefs.folderPreviewStyle,
                plateColor = FolderIconDrawable.plateColor(
                    prefs.folderMatchWindowColor, prefs.folderPlateColor, resolved.surface
                ),
                shape = FolderIconDrawable.plateShape(prefs.folderIconShape, prefs),
                customSpec = com.supernova.launcher.data.CustomShapeSpec.decode(prefs.iconShapeCustom),
                outlineColor = if (prefs.folderIconOutline) resolved.accent else 0,
                outlineWidthPx = 2f * resources.displayMetrics.density,
                prioritizeFirst = prefs.folderPrioritizeFirst,
                glass = FolderIconDrawable.glassFor(prefs)
            ).apply { memberScale = IconShrink.inPreview(prefs, viewModel.appCatalog()) }
        // Badge folders: the members' count on the folder's icon.
        val first = sample.firstOrNull()?.first
        image.setImageDrawable(
            if (prefs.badges && prefs.folderBadges && first != null) {
                BadgeLook.of(context, prefs)
                    .wrap(folderIcon, SAMPLE_COUNT, dominantColor(viewModel, first), null)
            } else {
                folderIcon
            }
        )
        return image
    }

    private fun folderRow(members: List<Cell>, cellWidth: Int, cellHeight: Int): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
        }
        members.forEach { member ->
            val column = cellColumn(member)
            slotViews += column
            folderCells += column
            row.addView(column, LinearLayout.LayoutParams(cellWidth, cellHeight))
        }
        return row
    }

    private fun newFolderCard(
        prefs: LauncherPrefs,
        resolved: com.supernova.launcher.ui.theme.ResolvedSurface
    ): LinearLayout {
        val density = resources.displayMetrics.density
        val style = StyleConfig.decode(prefs.styleConfig).styleFor(SurfaceId.FOLDER)
        val radiiPx = resolved.cornerRadiiDp?.let { dpArr -> FloatArray(4) { dpArr[it] * density } }
        val surface = com.supernova.launcher.ui.theme.SurfaceShapes.background(
            resolved.surface,
            radiiPx,
            (style.cornerRadii?.firstOrNull() ?: DEFAULT_FOLDER_RADIUS_DP) * density
        )
        folderCardBg = surface
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = surface
            val pad = dp(FOLDER_CARD_PAD_DP)
            setPadding(pad, pad, pad, pad)
        }
    }

    // A miniature of the open folder: same surface, corner radius, shadow,
    // title and member grid the real window uses.
    private fun folderWindowView(
        prefs: LauncherPrefs,
        viewModel: LauncherViewModel,
        resolved: com.supernova.launcher.ui.theme.ResolvedSurface,
        own: LauncherItem?
    ): View {
        val members = own?.let { viewModel.folderMembers(it.id) }
        val memberCount = members?.size ?: FOLDER_SAMPLE_APPS
        val card = newFolderCard(prefs, resolved)
        folderCard = card

        // The grid the window opens with for a folder of this many apps, at
        // its real cell width, so icons sit as far apart as they will
        // (FolderPopup). Two rows of it: the window's top.
        val immersive = prefs.folderMode == com.supernova.launcher.ui.FolderMode.IMMERSIVE
        val measures = FolderMeasures.of(context, prefs)
        val columns = measures.grid(memberCount, prefs.folderColumns).columns
        val cell = measures.cellWidth(columns)
        folderColumnCount = columns
        val shown = columns * FOLDER_ROWS
        val apps = members?.take(shown)?.map { ownCell(it, viewModel) }
            ?: sampleCells(viewModel, minOf(shown, FOLDER_SAMPLE_APPS))
        apps.chunked(columns).forEach { card.addView(folderRow(it, cell, measures.cellHeight)) }

        val name = own?.let(ownHome(viewModel)::label)?.ifEmpty { null } ?: context.getString(R.string.folder)
        val nameRow = folderNameRow(resolved, name, memberCount)
        if (!immersive) {
            card.addView(nameRow, matchWidth())
            return FitWidthFrame(context).apply { addView(card) }
        }
        // IMMERSIVE fills the screen over a scrim, the name over the card; the
        // stage shows that rather than pretending the card just got wider.
        folderNameLook(prefs, android.graphics.Color.WHITE)
        val stage = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(IMMERSIVE_STAGE_SCRIM)
            val inset = dp(FOLDER_CARD_PAD_DP)
            setPadding(inset, inset, inset, inset)
            addView(nameRow, matchWidth())
            addView(card, matchWidth())
        }
        return FitWidthFrame(context).apply { addView(stage) }
    }

    // The full-screen folder's name (FolderHead).
    private fun folderNameLook(prefs: LauncherPrefs, color: Int) {
        folderTitleView?.apply {
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, FolderHead.TITLE_SP)
            setTypeface(LabelStyler.typefaceFor(prefs.labelFont), android.graphics.Typeface.BOLD)
            setTextColor(color)
            setPadding(paddingLeft, 0, paddingRight, dp(FOLDER_TITLE_PAD_DP))
        }
        folderCountView?.setTextColor(color)
    }

    // The name under the grid, as the window has it (popup_folder.xml),
    // with the app count beside it when asked for.
    private fun folderNameRow(
        resolved: com.supernova.launcher.ui.theme.ResolvedSurface,
        name: String,
        memberCount: Int
    ): View {
        val title = TextView(context).apply {
            text = name
            maxLines = 1
            setTextColor(resolved.text)
            gravity = Gravity.CENTER
            textSizeOf(R.dimen.text_secondary)
            typeface = LabelStyler.typefaceFor(LabelFont.MEDIUM)
            setPadding(dp(FOLDER_TITLE_PAD_DP), dp(FOLDER_TITLE_PAD_DP), dp(FOLDER_TITLE_PAD_DP), 0)
        }
        folderTitleView = title
        // The app count beside it, when asked for (popup_folder.xml).
        val count = TextView(context).apply {
            text = com.supernova.launcher.AppFormat.number(context, memberCount)
            maxLines = 1
            textSizeOf(R.dimen.text_secondary)
            setTextColor((FOLDER_COUNT_ALPHA shl 24) or (resolved.text and 0xFFFFFF))
            setPadding(dp(FOLDER_COUNT_PAD_DP), dp(FOLDER_TITLE_PAD_DP), dp(FOLDER_COUNT_PAD_DP), 0)
        }
        folderCountView = count
        val nameRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(count)
        }
        folderNameRow = nameRow
        return nameRow
    }

    // Search demo: the window as it opens, with a stock query and
    // the result kinds each provider toggle contributes.
    private fun buildSearch(prefs: LauncherPrefs, viewModel: LauncherViewModel) {
        // As SearchController styles it: a window on its own surface with the
        // field bare on it, or the drawer's surface with the search bar's on
        // the pill (#334).
        val styles = Styles.resolve(context, prefs)
        // Its window floats, an inset rounded card; the drawer's fills the screen.
        val windowMode = SearchBarConfig.searchesInWindow(prefs)
        val resolved = styles.of(if (windowMode) SurfaceId.SEARCH_WINDOW else SurfaceId.DRAWER)
        surfaceRgb = resolved.surface and 0xFFFFFF
        searchText = resolved.text
        val density = resources.displayMetrics.density
        searchFillsScreen = !windowMode

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = com.supernova.launcher.ui.theme.SurfaceShapes.background(
                resolved.surface,
                resolved.cornerRadiiDp?.takeIf { windowMode }
                    ?.let { radii -> FloatArray(radii.size) { radii[it] * density } },
                if (windowMode) SEARCH_WINDOW_CORNER_DP * density else 0f
            )
            val pad = dp(12)
            setPadding(pad, pad, pad, pad)
        }
        surfaceBg = panel.background

        panel.addView(if (windowMode) windowField(resolved) else searchField(prefs, styles.of(SurfaceId.SEARCH_BAR)))
        panel.addView(searchAppResults(viewModel))
        searchRows["calc"] = searchResultRow(
            resolved, R.drawable.ic_menu_info, context.getString(R.string.search_demo_calc)
        ).also { panel.addView(it) }
        searchRows["shortcut"] = searchResultRow(
            resolved, R.drawable.ic_menu_open, context.getString(R.string.search_demo_shortcut)
        ).also { panel.addView(it) }
        searchRows["contact"] = searchResultRow(
            resolved, R.drawable.ic_action_phone, context.getString(R.string.search_demo_contact)
        ).also { panel.addView(it) }
        searchRows["contactCard"] = searchContactCard(resolved).also { panel.addView(it) }
        searchRows["folder"] = searchResultRow(
            resolved, R.drawable.ic_folder, context.getString(R.string.search_demo_folder)
        ).also { panel.addView(it) }
        searchCardRow(viewModel, resolved)?.let { row ->
            searchRows["card"] = row
            panel.addView(row)
        }
        panel.addView(
            searchResultRow(
                resolved, R.drawable.ic_search,
                context.getString(R.string.search_query_row, SEARCH_DEMO_QUERY)
            )
        )
        searchMarks(prefs, resolved)?.let { panel.addView(it, matchWidth()) }

        addSearchStage(panel, windowMode)
    }

    // A window floats inset over the wallpaper; full screen runs edge to
    // edge, the preview itself wearing the surface so it fills the card at
    // any height.
    private fun addSearchStage(panel: View, windowMode: Boolean) {
        val stage = FrameLayout(context)
        val inset = if (windowMode) dp(8) else 0
        val side = if (windowMode) dp(14) else 0
        stage.addView(
            panel,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(side, inset, side, inset)
            }
        )
        if (!windowMode) {
            background = panel.background
            panel.background = null
        }
        addView(stage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
    }

    // One of the feed's own cards, when there is one to find.
    private fun searchCardRow(
        viewModel: LauncherViewModel,
        resolved: com.supernova.launcher.ui.theme.ResolvedSurface
    ): View? {
        val card = viewModel.feedCards().firstOrNull { it.enabled && it.name.isNotBlank() } ?: return null
        return searchResultRow(resolved, R.drawable.ic_action_feed, card.name)
    }

    // The providers' marks under the search row, when there are more than a
    // line holds.
    private fun searchMarks(prefs: LauncherPrefs, resolved: com.supernova.launcher.ui.theme.ResolvedSurface): View? {
        if (SearchMarks.chipsFor(prefs).size <= SearchMarks.LINE_MAX) return null
        val marks = com.supernova.launcher.ui.ProviderMarksView(context)
        marks.bind(
            SearchMarks.entries(
                context, prefs, com.supernova.launcher.data.IconRenderer(context), resolved.accent
            ) {}
        )
        return marks
    }

    // The window's field: the app search mark and the text, on the panel.
    private fun windowField(resolved: com.supernova.launcher.ui.theme.ResolvedSurface): View =
        LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(12))
            val logo = ImageView(context)
            HomeBarButtons.showLogo(logo, SearchBarLogo.APPS, resolved, monochrome = false)
            addView(logo, LinearLayout.LayoutParams(dp(DRAWER_APPS_LOGO_DP), dp(DRAWER_ICON_DP)).apply {
                marginEnd = dp(DRAWER_ICON_GAP_DP)
            })
            addView(TextView(context).apply {
                text = SEARCH_DEMO_QUERY
                setTextColor(resolved.text)
                maxLines = 1
            })
        }

    private fun searchField(prefs: LauncherPrefs, resolved: com.supernova.launcher.ui.theme.ResolvedSurface): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = dp(8)
            setPadding(pad, pad, pad, pad)
            // The window's pill: the desktop bar's radius, opacity and
            // outline (SearchController.windowBarBackground).
            val config = SearchBarConfig.decode(prefs.searchBarConfig).desktop
            val alpha = (config.alpha.coerceIn(0f, 1f) * OPAQUE).toInt()
            background = GradientDrawable().apply {
                cornerRadius = dp(config.radius.coerceIn(0, MAX_PILL_RADIUS_DP)).toFloat()
                if (config.wireframe) {
                    setStroke(dp(2), (alpha shl 24) or (resolved.text and 0xFFFFFF))
                } else {
                    setColor((alpha shl 24) or (resolved.surface and 0xFFFFFF))
                }
            }
        }
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_search)
            imageTintList = android.content.res.ColorStateList.valueOf(SearchBarButtons.iconTint(resolved.text))
        }
        row.addView(icon, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) })
        val text = TextView(context).apply {
            text = SEARCH_DEMO_QUERY
            setTextColor(resolved.text)
            maxLines = 1
        }
        row.addView(text)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            )
        }
    }

    private fun searchAppResults(viewModel: LauncherViewModel): View {
        val holder = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val apps = sampleApps(viewModel, SEARCH_DEMO_COLS * 2)
        repeat(2) { rowIndex ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            repeat(SEARCH_DEMO_COLS) { col ->
                val (app, icon) = apps.getOrNull(rowIndex * SEARCH_DEMO_COLS + col) ?: return@repeat
                val tile = iconColumn(icon.copied(resources), app.label, labelLines = 2, keepInsideSlot = true)
                tile.setPadding(dp(2), 0, dp(2), 0)
                row.addView(tile, slotParams())
            }
            holder.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            if (rowIndex == 1) searchAppsSecondRow = row
        }
        return holder
    }

    // Contact card view: the same result drawn as a card with call/message
    // affordances instead of a plain row.
    private fun searchContactCard(resolved: com.supernova.launcher.ui.theme.ResolvedSurface): View {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = dp(8)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor((0x1F shl 24) or (resolved.text and 0xFFFFFF))
            }
        }
        val avatar = ImageView(context).apply {
            setImageResource(R.drawable.ic_action_phone)
            imageTintList = android.content.res.ColorStateList.valueOf(resolved.accent)
        }
        card.addView(avatar, LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(10) })
        val text = TextView(context).apply {
            text = context.getString(R.string.search_demo_contact)
            setTextColor(resolved.text)
            maxLines = 1
        }
        card.addView(
            text,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        repeat(2) {
            val action = View(context).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(9).toFloat()
                    setColor((0x40 shl 24) or (resolved.accent and 0xFFFFFF))
                }
            }
            card.addView(
                action,
                LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(6) }
            )
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(4))
            addView(
                card,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun searchResultRow(
        resolved: com.supernova.launcher.ui.theme.ResolvedSurface,
        iconRes: Int,
        label: String
    ): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = dp(6)
            setPadding(0, pad, 0, pad)
        }
        val icon = ImageView(context).apply {
            setImageResource(iconRes)
            imageTintList = android.content.res.ColorStateList.valueOf(resolved.text)
        }
        row.addView(icon, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(10) })
        val text = com.supernova.launcher.ui.FadingTextView(context).apply {
            this.text = label
            setTextColor(resolved.text)
            maxLines = 1
        }
        row.addView(text)
        return row
    }

    // The drawer's top as the drawer lays it out, at the screen's width and
    // shrunk as a whole into the card: its search row where the field sits,
    // and the start of its list. It shows on the real wallpaper, so the
    // background opacity reads as it will.
    private fun buildDrawer(prefs: LauncherPrefs, viewModel: LauncherViewModel) {
        val resolved = Styles.resolve(context, prefs).of(SurfaceId.DRAWER)
        surfaceRgb = resolved.surface and 0xFFFFFF
        // Square: the pinned card rounds it.
        background = surfaceDrawable(resolved, 0f)

        val screen = resources.displayMetrics.widthPixels
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
        }
        val list = DrawerListStrip(context, viewModel, screen)
        list.bind(
            prefs, drawerColumns(prefs, if (prefs.drawerMatchDesktop) prefs.iconScale else prefs.drawerIconScale),
            tabsOnTop = prefs.drawerTabBar == com.supernova.launcher.ui.DrawerTabBar.TOP
        )
        drawerList = list
        val listFrame = drawerListFrame(prefs, resolved, list)

        // Top to bottom as DrawerController stacks the sheet: the search row
        // and the tabs at whichever end they are set to, the sort button over
        // the list, which takes the room they leave.
        val placement = com.supernova.launcher.ui.DrawerBarPlacement.fromConfig(
            SearchBarConfig.decode(prefs.searchBarConfig).drawer
        )
        val searchTop = placement == com.supernova.launcher.ui.DrawerBarPlacement.TOP
        val searchRow = drawerSearchRow(prefs, searchTop)
            .takeIf { placement != com.supernova.launcher.ui.DrawerBarPlacement.HIDDEN }
        val tabs = drawerTabs(prefs, viewModel, resolved)
        val tabsBottom = prefs.drawerTabBar == com.supernova.launcher.ui.DrawerTabBar.BOTTOM
        drawerTabsView = tabs
        drawerTabsBelow = tabsBottom
        val sortBar = drawerSortBar(prefs, resolved)
        val parts = listOfNotNull(
            searchRow.takeIf { searchTop },
            list.rowOverTabs,
            tabs.takeIf { !tabsBottom },
            sortBar,
            listFrame,
            tabs.takeIf { tabsBottom },
            searchRow.takeIf { !searchTop }
        )
        parts.forEach { part ->
            val fills = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            content.addView(part, if (part === listFrame) fills else matchWidth())
        }
        addView(
            FitWidthFrame(context, childWidth = screen, fixedHeight = dp(DRAWER_HEIGHT_DP)).apply { addView(content) },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        )
    }

    // The list with its fast scrollbar at the end, as the drawer has it in
    // the scrolling styles.
    private fun drawerListFrame(
        prefs: LauncherPrefs,
        resolved: com.supernova.launcher.ui.theme.ResolvedSurface,
        items: View
    ): View {
        val frame = FrameLayout(context)
        frame.addView(items, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        if (prefs.drawerFastScroller && prefs.drawerStyle != com.supernova.launcher.ui.DrawerStyle.PAGED_GRID) {
            frame.addView(
                FastScrollPreview(
                    context,
                    thumb = LabelStyler.parseColor(prefs.drawerScrubberColor, resolved.accent),
                    track = (FAST_SCROLL_TRACK_ALPHA shl 24) or (resolved.text and 0xFFFFFF)
                ),
                LayoutParams(dp(FAST_SCROLL_WIDTH_DP), LayoutParams.MATCH_PARENT, Gravity.END)
            )
        }
        return frame
    }

    // The drawer's search row (activity_launcher.xml's drawerSearchRow),
    // styled as the Drawer search bar page sets it.
    private fun drawerSearchRow(prefs: LauncherPrefs, top: Boolean): View {
        val row = FrameLayout(context).apply {
            val side = dp(DRAWER_ROW_SIDE_DP)
            if (top) {
                setPadding(side, dp(DRAWER_ROW_SIDE_DP), side, dp(DRAWER_ROW_GAP_DP))
            } else {
                setPadding(side, dp(DRAWER_ROW_GAP_DP), side, dp(DRAWER_ROW_SIDE_DP))
            }
        }
        row.addView(
            newDrawerField(prefs, Styles.resolve(context, prefs).of(SurfaceId.DRAWER_SEARCH_BAR)),
            LayoutParams(LayoutParams.MATCH_PARENT, dp(SEARCH_BAR_HEIGHT_DP))
        )
        return row
    }

    // The tabs as DrawerController styles them, or none while the bar is off.
    private fun drawerTabs(
        prefs: LauncherPrefs,
        viewModel: LauncherViewModel,
        resolved: com.supernova.launcher.ui.theme.ResolvedSurface
    ): View? {
        val groups = viewModel.drawerTabGroups()
        val work = prefs.drawerWorkTab && viewModel.hasWorkApps()
        val off = prefs.drawerTabBar == com.supernova.launcher.ui.DrawerTabBar.NONE
        if (off) return null
        val tabs = android.view.LayoutInflater.from(context)
            .inflate(R.layout.preview_drawer_tabs, this, false) as com.google.android.material.tabs.TabLayout
        styleTabs(tabs, prefs, resolved)
        // All, Work and the group tabs, each with the group id it stands for.
        val all = !prefs.drawerHideAllTab || groups.isEmpty()
        val glyph = com.supernova.launcher.ui.TabIcons
        val entries = buildList {
            if (all) add(Triple(null, prefs.allTabName(context)) { glyph.glyph(context, glyph.ALL) })
            if (work) add(Triple(null, context.getString(R.string.drawer_work)) { glyph.glyph(context, glyph.WORK) })
            groups.forEach { group -> add(Triple(group.id, group.name) { glyph.groupGlyph(context, group.name) }) }
        }
        val content = prefs.drawerTabContent
        entries.forEach { (_, label, icon) ->
            val tab = tabs.newTab()
            tab.text = if (content.showsLabel) label else null
            if (content.showsIcon) tab.icon = icon()
            tabs.addTab(tab, false)
        }
        if (prefs.drawerTabStyle == com.supernova.launcher.ui.DrawerTabStyle.PILLS) {
            com.supernova.launcher.ui.DrawerTabPills.style(tabs, resolved.accent, resolved.text)
        }
        val selected = entries.indexOfFirst { it.first != null && it.first == prefs.drawerDefaultTab }.coerceAtLeast(0)
        tabs.getTabAt(selected)?.select()
        return tabs
    }

    // The bar's colours, alignment and selected-tab mark, as
    // DrawerController.applyStyle sets them.
    private fun styleTabs(
        tabs: com.google.android.material.tabs.TabLayout,
        prefs: LauncherPrefs,
        resolved: com.supernova.launcher.ui.theme.ResolvedSurface
    ) {
        val text = resolved.text
        val dim = androidx.core.graphics.ColorUtils.setAlphaComponent(text, TAB_TEXT_ALPHA)
        tabs.setTabTextColors(dim, text)
        tabs.tabIconTint = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()), intArrayOf(text, dim)
        )
        tabs.isInlineLabel = true
        tabs.tabGravity = when (prefs.drawerTabAlign) {
            com.supernova.launcher.ui.DrawerTabAlign.START -> com.google.android.material.tabs.TabLayout.GRAVITY_START
            com.supernova.launcher.ui.DrawerTabAlign.CENTER -> com.google.android.material.tabs.TabLayout.GRAVITY_CENTER
        }
        if (prefs.drawerTabStyle == com.supernova.launcher.ui.DrawerTabStyle.BUBBLE) {
            val pill = GradientDrawable().apply {
                cornerRadius = dp(TAB_BUBBLE_RADIUS_DP).toFloat()
                setColor(android.graphics.Color.WHITE)
            }
            val inset = dp(TAB_BUBBLE_INSET_DP)
            tabs.setSelectedTabIndicator(android.graphics.drawable.InsetDrawable(pill, 0, inset, 0, inset))
            tabs.setSelectedTabIndicatorGravity(com.google.android.material.tabs.TabLayout.INDICATOR_GRAVITY_STRETCH)
            tabs.isTabIndicatorFullWidth = true
            tabs.setSelectedTabIndicatorColor(
                androidx.core.graphics.ColorUtils.setAlphaComponent(resolved.accent, TAB_BUBBLE_ALPHA)
            )
        } else if (prefs.drawerTabStyle == com.supernova.launcher.ui.DrawerTabStyle.CLASSIC) {
            tabs.setSelectedTabIndicatorColor(resolved.accent)
        }
    }

    // The strip over the list (DrawerSortBars): the sort button at its end,
    // or nothing when it is off.
    private fun drawerSortBar(
        prefs: LauncherPrefs,
        resolved: com.supernova.launcher.ui.theme.ResolvedSurface
    ): View? {
        if (!prefs.drawerSortButtons) return null
        val bar = FrameLayout(context)
        bar.addView(
            ImageView(context).apply {
                setImageResource(R.drawable.glyph_sort)
                scaleType = ImageView.ScaleType.CENTER
                imageTintList = android.content.res.ColorStateList.valueOf(
                    androidx.core.graphics.ColorUtils.setAlphaComponent(resolved.text, TAB_TEXT_ALPHA)
                )
            },
            LayoutParams(
                dp(DRAWER_SORT_BUTTON_DP), dp(DRAWER_SORT_BUTTON_DP), Gravity.END or Gravity.CENTER_VERTICAL
            ).apply { marginEnd = dp(1) }
        )
        return bar
    }

    private fun matchWidth() =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    // The drawer's padding settings: the sides pull the columns in, the top
    // holds the rows off the field (DrawerController). A tab bar moves in
    // with the rows: the gap goes outside it, and the rows drop theirs on
    // that side (#353).
    private fun applyDrawerPadding(prefs: LauncherPrefs, iconScale: Float) {
        val end = dp(prefs.drawerPaddingV)
        val tabs = drawerTabsView
        drawerList?.update(prefs, iconScale, top = if (tabs != null && !drawerTabsBelow) 0 else end)
        (tabs?.layoutParams as? MarginLayoutParams)?.let { lp ->
            lp.topMargin = if (drawerTabsBelow) 0 else end
            lp.bottomMargin = if (drawerTabsBelow) end else 0
            tabs.layoutParams = lp
        }
    }

    // The drawer's own column count: the one set, or as many automatic
    // cells as the width holds (DrawerController.columnCount).
    private fun drawerColumns(prefs: LauncherPrefs, iconScale: Float): Int {
        if (prefs.drawerColumns > 0) return prefs.drawerColumns
        return autoDrawerColumns(context, resources.displayMetrics.widthPixels, iconScale)
    }

    private fun dominantColor(viewModel: LauncherViewModel, app: LaunchableApp): Int? =
        viewModel.appCatalog().dominantColorFor(app.userSerial, app.packageName, app.className)

    // The apps on the user's home screen, then the rest in the drawer's order.
    private fun sampleApps(viewModel: LauncherViewModel, count: Int): List<Pair<LaunchableApp, Drawable>> {
        val catalog = viewModel.appCatalog()
        return (ownHome(viewModel).apps() + viewModel.visibleApps()).asSequence().distinct()
            .mapNotNull { app -> catalog.iconFor(app)?.copied(resources)?.let { app to it } }
            .take(count)
            .toList()
    }

    // Icons share the row's top and a two-line label hangs below its icon,
    // as on the surfaces themselves (#346); centred, a one-line label's
    // icon sat lower than its two-line neighbour's.
    private fun newRow(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        clipChildren = false
    }

    // labelLines is the surface's own line limit, which the single-line
    // setting then narrows (LabelStyler remembers it per view).
    // keepInsideSlot stops the icon's box at the column's width, for the
    // surfaces whose own box stays inside its slot (the drawer, the dock and
    // the folder window, but not the desktop).
    private fun iconColumn(
        icon: Drawable,
        label: CharSequence,
        labelLines: Int = 1,
        keepInsideSlot: Boolean = false
    ): LinearLayout {
        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.CENTER_HORIZONTAL
        column.clipChildren = false
        val image = PreviewIcon(context, dp(ICON_BASE_DP), keepInsideSlot)
        image.setImageDrawable(icon)
        iconViews += image
        // The box is the surfaces' own (item_icon.xml and item_drawer_app.xml
        // declare 48dp), sized by tick, so the preview shows the size the
        // setting is about to produce. The width runs to the column so the
        // icon knows how much room its slot has.
        column.addView(
            image,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        val text = com.supernova.launcher.ui.FadingTextView(context)
        text.text = label
        text.maxLines = labelLines
        text.gravity = Gravity.CENTER_HORIZONTAL
        // The real labels' sides (item_icon.xml, item_drawer_app.xml).
        text.setPadding(dp(2), 0, dp(2), 0)
        labelViews += text
        column.addView(
            text,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = resources.getDimensionPixelSize(R.dimen.icon_label_gap) }
        )
        return column
    }

    private fun slotParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    // Centred, so a strip kept in the room its largest icons need (onMeasure)
    // sits in the middle of it.
    private fun stripParams(): LayoutParams =
        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL).apply {
            topMargin = dp(6)
            bottomMargin = dp(6)
        }

    private fun surfaceDrawable(
        resolved: com.supernova.launcher.ui.theme.ResolvedSurface,
        defaultRadius: Float
    ): android.graphics.drawable.Drawable {
        val density = resources.displayMetrics.density
        val drawable = com.supernova.launcher.ui.theme.SurfaceShapes.background(
            resolved.surface,
            resolved.cornerRadiiDp?.let { dpArr -> FloatArray(4) { dpArr[it] * density } },
            defaultRadius
        )
        surfaceBg = drawable
        return drawable
    }


    // The drawer's fast scrollbar at rest, the thumb at the top: its track
    // and thumb as FastScrollerView draws them.
    private class FastScrollPreview(context: Context, thumb: Int, track: Int) : View(context) {
        private val density = resources.displayMetrics.density
        private val trackPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = track }
        private val thumbPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = thumb }

        init {
            val pad = (TRACK_PAD_DP * density).toInt()
            setPadding(0, pad, 0, pad)
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            val top = paddingTop.toFloat()
            val bottom = (height - paddingBottom).toFloat()
            val thumbHeight = THUMB_HEIGHT_DP * density
            if (bottom - top < thumbHeight) return
            val centre = width - EDGE_INSET_DP * density
            val half = TRACK_WIDTH_DP * density / 2f
            canvas.drawRoundRect(centre - half, top, centre + half, bottom, half, half, trackPaint)
            val thumbHalf = half + THUMB_PAD_DP * density
            val bottomOfThumb = top + thumbHeight
            canvas.drawRoundRect(
                centre - thumbHalf, top, centre + thumbHalf, bottomOfThumb, thumbHalf, thumbHalf, thumbPaint
            )
        }

        private companion object {
            const val TRACK_PAD_DP = 12
            const val TRACK_WIDTH_DP = 6f
            const val THUMB_PAD_DP = 1f
            const val THUMB_HEIGHT_DP = 52f
            const val EDGE_INSET_DP = 3f
        }
    }

    // Lays its one child out at the width it asks for and, when that is
    // wider than the room here, draws it scaled down as a whole: a
    // miniature with the real proportions rather than a squeezed grid.
    // The frame keeps the child's unscaled height, so a change that only
    // widens it (more folder columns) never moves the list under the
    // finger tapping the columns bar.
    // childWidth lays the child out at exactly that width instead (the dock
    // and the drawer, at the screen's). Left to ask for its own, a row of
    // equal slots asks for its labels' full width, so a bigger label size
    // widened the row and shrank its icons (#390).
    // fixedHeight makes the frame that tall, and the child as tall as fills
    // it once shrunk.
    private class FitWidthFrame(
        context: Context,
        private val keepsHeight: Boolean = true,
        private val childWidth: Int = 0,
        private val fixedHeight: Int = 0
    ) : FrameLayout(context) {
        init {
            clipChildren = false
            clipToPadding = false
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val child = getChildAt(0) ?: return super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            val width =
                if (childWidth > 0) MeasureSpec.makeMeasureSpec(childWidth, MeasureSpec.EXACTLY) else unspecified
            val room = MeasureSpec.getSize(widthMeasureSpec)
            if (fixedHeight > 0) {
                val tall = (fixedHeight * maxOf(1f, childWidth / room.coerceAtLeast(1).toFloat())).toInt()
                child.measure(width, MeasureSpec.makeMeasureSpec(tall, MeasureSpec.EXACTLY))
            } else {
                child.measure(width, unspecified)
            }
            val fits = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED || child.measuredWidth <= room
            val scale = if (fits) 1f else room / child.measuredWidth.toFloat()
            child.pivotX = 0f
            child.pivotY = 0f
            child.scaleX = scale
            child.scaleY = scale
            val height = when {
                fixedHeight > 0 -> fixedHeight
                keepsHeight -> child.measuredHeight
                else -> (child.measuredHeight * scale).toInt()
            }
            setMeasuredDimension(
                resolveSize((child.measuredWidth * scale).toInt(), widthMeasureSpec),
                resolveSize(height, heightMeasureSpec)
            )
        }

        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            val child = getChildAt(0) ?: return
            // Centred in whatever room this frame was given.
            val x = ((width - child.measuredWidth * child.scaleX) / 2f).toInt()
            val y = ((height - child.measuredHeight * child.scaleY) / 2f).toInt()
            child.layout(x, y, x + child.measuredWidth, y + child.measuredHeight)
        }
    }

    // A preview's icon: a square box at the size its surface draws, set by
    // tick. keepInsideSlot stops it at the width its column gives it, as the
    // real box stops at its slot or tile; otherwise it may overhang, as a big
    // desktop icon overhangs its cell.
    private class PreviewIcon(context: Context, initialBox: Int, private val keepInsideSlot: Boolean) :
        androidx.appcompat.widget.AppCompatImageView(context) {
        var box = initialBox
            set(value) {
                if (field == value) return
                field = value
                requestLayout()
            }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val room = MeasureSpec.getSize(widthMeasureSpec)
            val limited = keepInsideSlot && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED
            val side = if (limited) minOf(box, room) else box
            setMeasuredDimension(side, side)
        }
    }

    private companion object {
        val EMPTY_CELL = Cell("") {}
        // The home bar's height and side inset, with room above and below.
        const val SEARCH_BAR_HEIGHT_DP = 44
        const val SEARCH_BAR_INSET_DP = 16
        const val SEARCH_BAR_PAD_DP = 28
        // The drawer field's start icon, hint and box, as the drawer has them.
        const val DRAWER_ICON_DP = 20
        const val DRAWER_APPS_LOGO_DP = 30
        const val DRAWER_SHADOW_DP = 1
        const val DRAWER_ICON_GAP_DP = 22
        const val DRAWER_HINT_SP = 18f
        const val DRAWER_HINT_ALPHA = 0x8A
        const val DRAWER_STROKE_ALPHA = 0x5A
        const val DRAWER_BUTTON_DP = 36
        const val DRAWER_BUTTON_END_DP = 4
        // The drawer's search row padding (activity_launcher.xml), its
        // automatic cell and fewest columns (DrawerController).
        const val DRAWER_ROW_SIDE_DP = 16
        const val DRAWER_ROW_GAP_DP = 12
        // The drawer's tab bar colours and bubble, its top row's rule, its
        // sort button and its fast scrollbar (DrawerController,
        // DrawerSortBars, activity_launcher.xml).
        const val TAB_TEXT_ALPHA = 0xB3
        const val TAB_BUBBLE_RADIUS_DP = 100
        const val TAB_BUBBLE_INSET_DP = 6
        const val TAB_BUBBLE_ALPHA = 0x3D
        const val DRAWER_SORT_BUTTON_DP = 48
        const val FAST_SCROLL_TRACK_ALPHA = 30
        const val FAST_SCROLL_WIDTH_DP = 32
        // The stand-in notification picture a Dynamic badge shows here, and
        // the count a Numeric one does.
        const val SAMPLE_FACE_PX = 96
        const val SAMPLE_COUNT = 3
        // The icon box item_icon.xml and item_drawer_app.xml declare, which
        // every surface's icon size scales, and the top of the icon size bars.
        const val ICON_BASE_DP = 48
        const val MAX_ICON_SCALE = 2f
        // A dock item's side padding (LauncherActivity.DOCK_ITEM_PADDING_H_DP).
        const val DOCK_ITEM_PADDING_H_DP = 2
        // The apps the closed icon shows, which the window's automatic
        // column count is worked out for.
        const val FOLDER_SAMPLE_APPS = 9
        // The window's top: as many rows of it.
        const val FOLDER_ROWS = 2
        // The window's padding, its name's padding and its shadow
        // (popup_folder.xml).
        const val FOLDER_CARD_PAD_DP = 12
        const val FOLDER_TITLE_PAD_DP = 8
        const val FOLDER_ELEVATION_DP = 8
        // bg_folder's built-in radius, the fallback the real window uses.
        const val DEFAULT_FOLDER_RADIUS_DP = 24f
        // SearchController's own corner for the window.
        const val SEARCH_WINDOW_CORNER_DP = 16f
        const val IMMERSIVE_STAGE_SCRIM = -0x4D000000
        const val SEARCH_DEMO_COLS = 5
        // The Home and drawer strips' heights.
        const val HOME_HEIGHT_DP = 212
        const val DRAWER_HEIGHT_DP = 236
        const val DOCK_WALLPAPER_ABOVE_DP = 12
        // The top of the dock's vertical padding bar.
        const val DOCK_PADDING_MAX_DP = 48
        const val OPAQUE = 255
        const val MAX_PILL_RADIUS_DP = com.supernova.launcher.ui.DesktopSearchBarConfig.MAX_RADIUS
        const val SEARCH_DEMO_QUERY = "cal"
        const val HOME_INDICATOR_DP = 24
        const val HOME_PREVIEW_PAGES = 3
        // The dock's background padding, its item and slot padding, and
        // its margin from the sides and the navigation bar
        // (LauncherActivity, BottomChrome); a navigation bar to stand in
        // before there are insets.
        const val DOCK_PLATE_TOP_DP = 2
        const val DOCK_ITEM_PADDING_V_DP = 4
        const val DOCK_SLOT_PADDING_V_DP = 2
        const val DOCK_SIDE_MARGIN_DP = 10
        const val DEFAULT_NAV_DP = 24
        // The folder window's app count (popup_folder.xml, FolderPopup).
        const val FOLDER_COUNT_ALPHA = 0xB3
        const val FOLDER_COUNT_PAD_DP = 4
        // Icons & labels: the icons beside the menu, and the menu's share
        // of the row.
        const val ICON_ROW_APPS = 3
        const val ICON_ROW_POPUP_WEIGHT = 1.2f
    }
}
