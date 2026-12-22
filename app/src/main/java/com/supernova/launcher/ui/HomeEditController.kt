package com.supernova.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.color.MaterialColors
import com.supernova.launcher.R
import com.supernova.launcher.data.Pref
import com.supernova.launcher.databinding.ActivityLauncherBinding
import com.supernova.launcher.databinding.ViewEditModeBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Long-press edit mode: the page zooms out under a home-page marker,
// Wallpapers/Themes/Settings float as chips, and an add sheet peeks from the bottom
// (widgets and shortcuts per app; swipe up to browse, swipe down to leave).
// The workspace stays live so pages can still be swiped while editing, and
// past the last page an add-page slot rides along: an empty page with a "+"
// that opens a real page there and leaves edit mode on it.
class HomeEditController(
    private val activity: AppCompatActivity,
    private val binding: ActivityLauncherBinding,
    private val viewModel: LauncherViewModel,
    private val host: Host
) {
    interface Host {
        fun currentPage(): Int
        fun defaultPage(): Int
        fun setDefaultPage(page: Int)
        fun openWallpapers()
        fun openThemes()
        fun openSettings()
        fun pickWidget(info: AppWidgetProviderInfo)
        // A widget long-pressed in the sheet; true picks it up for a drag.
        fun dragWidget(info: AppWidgetProviderInfo, preview: View): Boolean
        // A shortcut row long-pressed in the sheet; true picks it up.
        fun dragShortcut(target: ShortcutTarget, icon: View): Boolean
        fun pickShortcut(target: ShortcutTarget)
        fun cellSizePx(): Pair<Int, Int>
        fun grid(): Pair<Int, Int>
        fun cancelPageDrag()

        // The add-page slot past the last page shows and the wallpaper is
        // zoomed out for the length of edit mode; onAddPage while the pager
        // sits on the slot. addPageFromSlot asks for the page it stands for,
        // and runs `then` once edit mode has closed on that page.
        fun onOpenChanged(open: Boolean)
        // Remove page, beside the marker: offered while there is another
        // page to fall back on; a page with content goes with an Undo bar.
        fun canRemoveCurrentPage(): Boolean
        fun removeCurrentPage()
        fun onAddPage(): Boolean
        fun addPageFromSlot(then: (() -> Unit)?)
    }

    var isOpen = false
        private set

    // Inflated on first use; the overlay carries the marker and the chips.
    private var overlay: ViewEditModeBinding? = null
    private var lockPanel: EditLockPanel? = null

    // Resting, the sheet is collapsed to nothing and invisible: it shows by
    // taking its peek in one frame, and leaves by sliding down (hideSheet).
    private val behavior: BottomSheetBehavior<*> =
        BottomSheetBehavior.from(binding.editWidgetSheet).apply {
            isHideable = true
            skipCollapsed = false
            peekHeight = 0
            state = BottomSheetBehavior.STATE_COLLAPSED
        }

    private val adapter = WidgetPickerAdapter(
        onPickWidget = { info -> leaveFor { host.pickWidget(info) } },
        onPickShortcut = { target -> leaveFor { host.pickShortcut(target) } },
        // Edit mode stays open while the finger rests; the drag itself (in
        // the activity) closes the sheet once the widget actually moves.
        onDragWidget = { info, preview -> host.dragWidget(info, preview) },
        onDragShortcut = { target, icon -> host.dragShortcut(target, icon) }
    )

    // Edge-to-edge: the widget sheet runs under the navigation bar (enter()
    // paints the bar with the sheet's own surface), so only its list pads out.
    // The overlay's marker takes the status bar inset when edit mode opens.
    private var barInsets: androidx.core.graphics.Insets = androidx.core.graphics.Insets.NONE
    private val chromeRect = android.graphics.Rect()

    init {
        ViewCompat.setOnApplyWindowInsetsListener(binding.editWidgetSheet) { view, insets ->
            barInsets = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            // The window doesn't resize for the keyboard (adjustNothing), so
            // the list ends above it by itself.
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val density = view.resources.displayMetrics.density
            binding.editWidgetRecycler.setPadding(
                0, binding.editWidgetRecycler.paddingTop, 0, (24 * density).toInt() + maxOf(barInsets.bottom, keyboard)
            )
            fitSheetHeight()
            overlay?.let(::applyOverlayInsets)
            insets
        }
        // The parent's height can change after the insets land (first layout,
        // rotation, split screen); the sheet's height follows it.
        binding.root.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) binding.root.post { fitSheetHeight() }
        }
        binding.editWidgetRecycler.layoutManager = LinearLayoutManager(activity)
        binding.editWidgetRecycler.adapter = adapter
        binding.editWidgetRecycler.itemAnimator = null
        binding.editWidgetFastScroller.attach(binding.editWidgetRecycler, letterBubble = null)
        binding.editWidgetSearch.doAfterTextChanged { adapter.filter(it?.toString().orEmpty()) }
        adapter.onNoMatches = { none ->
            binding.editWidgetNoMatches.text = activity.getString(
                R.string.widget_search_no_matches, binding.editWidgetSearch.text.toString().trim()
            )
            binding.editWidgetNoMatches.visibility = if (none) View.VISIBLE else View.GONE
        }
        // Searching opens the sheet fully: at its peek the keyboard covered
        // both the field and the list.
        binding.editWidgetSearch.setOnFocusChangeListener { _, focused ->
            if (focused && isOpen) behavior.state = BottomSheetBehavior.STATE_EXPANDED
        }
        behavior.addBottomSheetCallback(object : BottomSheetBehavior.BottomSheetCallback() {
            override fun onStateChanged(bottomSheet: View, newState: Int) {
                // Swiping the sheet away leaves edit mode as a whole.
                if (newState == BottomSheetBehavior.STATE_HIDDEN && isOpen) exit()
                // Back at its peek, the field is out of sight under the
                // keyboard: the keyboard goes.
                if (newState == BottomSheetBehavior.STATE_COLLAPSED && binding.editWidgetSearch.hasFocus()) {
                    activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                        ?.hideSoftInputFromWindow(binding.editWidgetSearch.windowToken, 0)
                    binding.editWidgetSearch.clearFocus()
                }
            }

            override fun onSlide(bottomSheet: View, slideOffset: Float) =
                binding.showWidgetSearch(slideOffset > SEARCH_FROM)
        })
    }

    // A pick from the sheet lands on the current page. On the add-page slot
    // that page doesn't exist yet: it is asked for first, the way the "+"
    // asks, and the pick runs once edit mode has closed on it.
    private fun leaveFor(action: () -> Unit) {
        if (host.onAddPage()) {
            host.addPageFromSlot(action)
        } else {
            exit()
            action()
        }
    }

    // Expanded, the sheet stops a little under the status bar rather than running
    // its handle up into it: a sheet opens to its own height, so it is the
    // parent's height less the bar and that gap. Not a top margin: the behaviour adds a margin to
    // the collapsed sheet when it lays it out but not when it settles after a
    // drag, so the sheet came back a status bar higher, over the chips (#161).
    private fun fitSheetHeight() {
        val sheet = binding.editWidgetSheet
        val parentHeight = binding.root.height
        if (parentHeight <= 0) return
        val height = parentHeight - barInsets.top - activity.dp(SHEET_TOP_GAP_DP)
        val params = sheet.layoutParams
        if (params.height != height) {
            params.height = height
            sheet.layoutParams = params
        }
    }

    private fun applyOverlayInsets(ov: ViewEditModeBinding) {
        (ov.editPageButtons.layoutParams as FrameLayout.LayoutParams).topMargin = barInsets.top + activity.dp(8)
        ov.editPageButtons.requestLayout()
    }

    fun enter() {
        if (isOpen) return
        isOpen = true
        binding.editWidgetSheet.animate().cancel()
        val ov = overlay ?: ViewEditModeBinding.bind(binding.editModeStub.inflate()).also { inflated ->
            overlay = inflated
            listOf(
                inflated.editHomeMarker, inflated.editRemovePage, inflated.editChipWallpapers, inflated.editChipSettings
            ).forEach(PressScale::attach)
            inflated.root.alpha = 0f
            lockPanel = EditLockPanel(inflated) { panel ->
                viewModel.set(Pref.desktopLocked, false)
                refreshMarker()
                val ms = Animations.duration(viewModel.state.value.prefs, SHEET_OUT_MS)
                panel.view.slideOut(panel.view.height, ms) {
                    panel.hide()
                    behavior.rise(binding.editWidgetSheet, panel.sheetPeek, ms)
                }
            }
            inflated.editHomeMarker.onTapWhen(::isOpen) {
                // The slot isn't a page to make home.
                if (host.onAddPage()) return@onTapWhen
                if (DesktopLock.refused(activity, viewModel)) return@onTapWhen
                host.setDefaultPage(host.currentPage())
                it.announceForAccessibility(activity.getString(R.string.edit_home_page_set))
                // Saved in the background, so the stored home page is still
                // the old one here: the marker fills in for the page just set,
                // where before it stayed a ring until a swipe away and back.
                showMarker(isDefault = true)
            }
            inflated.editRemovePage.onTapWhen(::isOpen) {
                if (!host.onAddPage() && host.canRemoveCurrentPage()) host.removeCurrentPage()
            }
            inflated.editChipWallpapers.onTapWhen(::isOpen) {
                exit()
                host.openWallpapers()
            }
            inflated.editChipThemes.onTapWhen(::isOpen) {
                exit()
                host.openThemes()
            }
            inflated.editChipSettings.onTapWhen(::isOpen) {
                exit()
                host.openSettings()
            }
        }
        applyOverlayInsets(ov)
        // Named as the icons on the page are.
        val font = LabelStyler.typefaceFor(viewModel.state.value.prefs.labelFont)
        listOf(ov.editLabelWallpapers, ov.editLabelThemes, ov.editLabelSettings).forEach { it.typeface = font }
        // It fades in from where it is: clear, or part way through fading out.
        ov.root.visibility = View.VISIBLE
        host.onOpenChanged(true)

        // Layout, bottom up: the sheet peeks, the chips sit just above it, and
        // the page shrinks toward the top until its bottom clears the chips.
        val rootHeight = binding.root.height
        // The sheet runs under the navigation bar, so the bar's height is
        // added: what shows above it is the same on gesture and 3-button nav.
        val peek = (rootHeight * PEEK_FRACTION).toInt() + barInsets.bottom
        fitSheetHeight()
        behavior.show(binding.editWidgetSheet, peek, lockPanel.takeIf { locked })
        val chips = ov.editChips
        (chips.layoutParams as FrameLayout.LayoutParams).bottomMargin = peek + activity.dp(CHIPS_GAP_DP)
        chips.requestLayout()
        chips.measure(
            View.MeasureSpec.makeMeasureSpec(binding.root.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val chipHeight = chips.measuredHeight.takeIf { it > 0 } ?: activity.dp(100)
        refreshMarker()

        val pager = binding.workspacePager
        pager.showNeighbours(true)
        // The page's top edge sits level with the marker's centre; its bottom
        // must clear the chips, which fixes the scale.
        val markerCentre = (ov.editPageButtons.layoutParams as FrameLayout.LayoutParams).topMargin +
            ov.editHomeMarker.layoutParams.height / 2
        val shift = (markerCentre - pager.top).coerceAtLeast(0)
        val chipsTop = rootHeight - peek - activity.dp(CHIPS_GAP_DP) - chipHeight
        val available = chipsTop - activity.dp(PAGE_CHIPS_GAP_DP) - (pager.top + shift)
        val scale = (available.toFloat() / pager.height.coerceAtLeast(1)).coerceIn(MIN_SCALE, MAX_SCALE)

        val prefs = viewModel.state.value.prefs
        val duration = Animations.duration(prefs, ZOOM_MS)
        pager.pivotX = pager.width / 2f
        pager.pivotY = 0f
        pager.animate().cancel()
        pager.animate().scaleX(scale).scaleY(scale).translationY(shift.toFloat()).setDuration(duration)
            .setInterpolator(Motion.OUT).start()
        val fadeMs = Animations.duration(prefs, FADE_MS)
        fadeHomeChrome(0f, fadeMs)
        ov.root.fade(1f, fadeMs)

        // The nav bar takes the sheet's color so the sheet reads as running
        // under it; the window's normal nav color comes back once it has left.
        val surface = activity.getColor(R.color.widgetSheet)
        // Contrast scrim control is Android 10+; Android 9 keeps its default.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            activity.window.isNavigationBarContrastEnforced = false
        }
        activity.window.navigationBarColor = surface
        binding.navBarBand.setBackgroundColor(surface)
        // Buttons that read on the sheet's colour, whatever the home choice.
        androidx.core.view.WindowInsetsControllerCompat(activity.window, binding.root)
            .isAppearanceLightNavigationBars =
            androidx.core.graphics.ColorUtils.calculateLuminance(surface) > LIGHT_SURFACE
        paintWidgetSheetInk(binding, adapter, WidgetPickerSheet.readableContext(activity, surface))

        binding.editWidgetSearch.setText("")
        binding.showWidgetSearch(false)

        activity.lifecycleScope.launch {
            val (cellWidth, cellHeight) = host.cellSizePx()
            val (cols, rows) = host.grid()
            val icons = WidgetPickerIcons.of(viewModel.appCatalog())
            // The launcher's own row heads the list and is all that shows
            // as the sheet rises, so the first time it goes in at once; the
            // apps follow. Later the last list stays until the new one is
            // ready: cut to one row, the sheet lost its place and came back
            // at the top every time.
            val own = withContext(Dispatchers.Default) { WidgetPickerGroups.launcherGroup(activity, icons) }
            if (isOpen && adapter.isEmpty) adapter.submit(listOf(own), expandAll = false)
            val apps = withContext(Dispatchers.Default) {
                WidgetPickerGroups.build(activity, cellWidth, cellHeight, cols, rows, icons = icons)
            }
            if (isOpen) adapter.submit(listOf(own) + apps, expandAll = false)
        }
    }

    // The home screen's own chrome, which makes way for edit mode's.
    private fun fadeHomeChrome(alpha: Float, durationMs: Long) =
        listOf(
            binding.dockPlate, binding.dockBar, binding.dockSwipeIndicator, binding.desktopSearchBar,
            binding.pageIndicator
        ).forEach { it.fade(alpha, durationMs) }

    // The sheet slides away first, then the page zooms back with the home
    // chrome. animate = false: all at once, for a reset nobody sees.
    fun exit(animate: Boolean = true) {
        if (!isOpen) return
        isOpen = false
        host.cancelPageDrag()
        // The search field would keep the window's focus on the home screen,
        // and the keyboard would come back with it on every return home.
        if (binding.editWidgetSearch.hasFocus()) {
            activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(binding.editWidgetSearch.windowToken, 0)
            binding.editWidgetSearch.clearFocus()
        }
        host.onOpenChanged(false)
        val sheet = binding.editWidgetSheet
        val prefs = viewModel.state.value.prefs
        val fadeMs = Animations.duration(prefs, FADE_MS)
        fun zoomBack() {
            behavior.rest(sheet)
            lockPanel?.hide()
            overlay?.root?.let { root ->
                root.fade(0f, if (animate) fadeMs else 0L) { if (!isOpen) root.visibility = View.GONE }
            }
            binding.workspacePager.animate().scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(Animations.duration(prefs, ZOOM_MS)).setInterpolator(Motion.OUT)
                .withEndAction { if (!isOpen) binding.workspacePager.showNeighbours(false) }.start()
            fadeHomeChrome(1f, fadeMs)
            // Mirror applySystemChrome's resting nav-bar state.
            activity.window.navigationBarColor =
                if (prefs.transparentNav) android.graphics.Color.TRANSPARENT else android.graphics.Color.BLACK
            binding.navBarBand.setBackgroundColor(android.graphics.Color.BLACK)
            androidx.core.view.WindowInsetsControllerCompat(activity.window, binding.root)
                .isAppearanceLightNavigationBars = SystemBarIcons.lightNavBar(activity, prefs)
            // Contrast scrim control is Android 10+; Android 9 keeps its default.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                activity.window.isNavigationBarContrastEnforced = !prefs.transparentNav
            }
        }
        val sheetMs = if (animate) Animations.duration(prefs, SHEET_OUT_MS) else 0L
        // Swiped away, the sheet is gone already.
        val leaving = behavior.standing(sheet, lockPanel)
        if (sheetMs > 0 && leaving != null) {
            leaving.slideOut(binding.root.height - leaving.top, sheetMs, ::zoomBack)
        } else {
            zoomBack()
        }
    }

    // Whether a touch is the press of a gesture on the marker, the chips or the
    // sheet, rather than on the page under them.
    fun pressOnChrome(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked != android.view.MotionEvent.ACTION_DOWN) return false
        val chrome = listOfNotNull(
            binding.editWidgetSheet, overlay?.editLockPanel, overlay?.editChips, overlay?.editHomeMarker,
            overlay?.editRemovePage
        )
        return chrome.any { view ->
            view.isShown && view.getGlobalVisibleRect(chromeRect) &&
                chromeRect.contains(ev.rawX.toInt(), ev.rawY.toInt())
        }
    }

    // The marker reflects whether the page under it is the home page.
    fun onPageChanged() {
        if (isOpen) refreshMarker()
    }

    private val locked: Boolean
        get() = viewModel.state.value.prefs.desktopLocked

    private fun refreshMarker() {
        showMarker(!host.onAddPage() && host.currentPage() == host.defaultPage())
        overlay?.editRemovePage?.visibility =
            if (!locked && !host.onAddPage() && host.canRemoveCurrentPage()) View.VISIBLE else View.GONE
    }

    private fun showMarker(isDefault: Boolean) {
        val marker = overlay?.editHomeMarker ?: return
        marker.isActivated = isDefault
        // Said as well as shown: a ring and a disc sound the same to a screen reader.
        marker.contentDescription = activity.getString(
            if (isDefault) R.string.edit_home_page else R.string.edit_make_home_page
        )
    }


    private companion object {
        const val MIN_SCALE = 0.5f
        const val MAX_SCALE = 0.84f
        const val PEEK_FRACTION = 0.172f
        // How far up the sheet's pull the search takes the title's place.
        const val SEARCH_FROM = 0.5f
        // The chips' room above the sheet, and the page's above the chips.
        const val CHIPS_GAP_DP = 32
        const val PAGE_CHIPS_GAP_DP = 8
        // The expanded sheet's gap under the status bar.
        const val SHEET_TOP_GAP_DP = 9
        const val ZOOM_MS = 130L
        const val SHEET_OUT_MS = 250L
        const val FADE_MS = 100L
        const val LIGHT_SURFACE = 0.5
    }
}

// The sheet appears at its peek in one frame: it rests collapsed to nothing,
// and only shows when given a peek. lockPanel: what stands in its place on a
// locked layout.
private fun BottomSheetBehavior<*>.show(sheet: View, peek: Int, lockPanel: EditLockPanel? = null) {
    if (lockPanel != null) {
        lockPanel.show(peek)
        return
    }
    if (state != BottomSheetBehavior.STATE_COLLAPSED) state = BottomSheetBehavior.STATE_COLLAPSED
    setPeekHeight(peek, false)
    sheet.translationY = 0f
    sheet.visibility = View.VISIBLE
}

// The same, up from under the screen's edge.
private fun BottomSheetBehavior<*>.rise(sheet: View, peek: Int, durationMs: Long) {
    show(sheet, peek)
    sheet.translationY = peek.toFloat()
    sheet.animate().translationY(0f).setDuration(durationMs).setInterpolator(Motion.OUT).start()
}

// The panel or the sheet, whichever is there to slide away.
private fun BottomSheetBehavior<*>.standing(sheet: View, lockPanel: EditLockPanel?): View? =
    lockPanel?.view?.takeIf { it.isShown }
        ?: sheet.takeIf { it.isShown && state != BottomSheetBehavior.STATE_HIDDEN }

private fun BottomSheetBehavior<*>.rest(sheet: View) {
    sheet.animate().cancel()
    sheet.translationY = 0f
    sheet.visibility = View.INVISIBLE
    peekHeight = 0
    state = BottomSheetBehavior.STATE_COLLAPSED
}

// The sheet at its peek is titled; pulled up, the search takes the title's place.
private fun ActivityLauncherBinding.showWidgetSearch(search: Boolean) {
    editWidgetHeader.visibility = if (search) View.GONE else View.VISIBLE
    editWidgetSearch.visibility = if (search) View.VISIBLE else View.GONE
}

// Zoomed out, the pages on either side show at the screen's edges.
private fun ViewPager2.showNeighbours(shown: Boolean) {
    clipChildren = !shown
    (getChildAt(0) as? ViewGroup)?.clipChildren = !shown
}

// What comes and goes eases out, quicker than the page's zoom, which moves
// what is already there and keeps its own curve.
private fun View.fade(alpha: Float, durationMs: Long, end: () -> Unit = {}) {
    animate().cancel()
    if (durationMs <= 0L) {
        this.alpha = alpha
        end()
    } else {
        animate().alpha(alpha).setDuration(durationMs).setInterpolator(Motion.OUT).withEndAction(end).start()
    }
}

// Edit mode's buttons are still there to tap as they fade out with it
// closed, and do nothing then.
private fun View.onTapWhen(open: () -> Boolean, action: (View) -> Unit) = setOnClickListener {
    if (open()) action(it)
}

// The sheet's text and icons in the shade that reads on its color, as
// the standalone picker's (#498). Rows made for another shade are made
// again.
private fun paintWidgetSheetInk(binding: ActivityLauncherBinding, adapter: WidgetPickerAdapter, ink: Context) {
    val primary = ink.getColor(R.color.textPrimary)
    val secondary = ink.getColor(R.color.textSecondary)
    androidx.core.widget.ImageViewCompat.setImageTintList(binding.editWidgetIcon, ColorStateList.valueOf(primary))
    binding.editWidgetTitle.setTextColor(secondary)
    binding.editWidgetFastScroller.setColors(
        thumb = MaterialColors.getColor(binding.root, androidx.appcompat.R.attr.colorAccent),
        text = primary,
        bubbleText = primary
    )
    binding.editWidgetSearch.setTextColor(primary)
    binding.editWidgetSearch.setHintTextColor(secondary)
    androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(
        binding.editWidgetSearch, ColorStateList.valueOf(primary)
    )
    binding.editWidgetNoMatches.setTextColor(secondary)
    val uiMode = ink.resources.configuration.uiMode
    if (adapter.inflationContext?.resources?.configuration?.uiMode != uiMode) {
        adapter.inflationContext = ink
        val list = binding.editWidgetRecycler
        list.adapter = null
        list.recycledViewPool.clear()
        list.adapter = adapter
    }
}
