package com.supernova.launcher.ui

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.PopupWindow
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.core.view.doOnPreDraw
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.GridLayoutManager
import com.supernova.launcher.data.LauncherItem
import kotlin.math.ceil
import kotlin.math.min

// Opens a folder in place over the workspace instead of in a modal dialog.
// WINDOW mode is the classic anchored card; IMMERSIVE fills the screen over a
// dimmed scrim. Content lives in a RecyclerView grid that scrolls vertically
// or pages horizontally per FolderScroll. Reveal: the card expands
// out of the folder icon that was tapped and collapses back into it,
// whatever closes it.
class FolderPopup(private val context: Context) {

    private val parts = FolderParts(context)

    // A folder of this many was touched, or let go of.
    fun onFolderTouched(count: Int, down: Boolean) = if (down) parts.prepare(count) else parts.stop()

    fun onScreenChanged() = parts.clear()

    fun show(
        anchor: View,
        title: String,
        members: List<LauncherItem>,
        adapter: FolderMemberAdapter,
        columnsOverride: Int = 0,
        mode: FolderMode = FolderMode.WINDOW,
        scroll: FolderScroll = FolderScroll.VERTICAL,
        // Resolved FOLDER surface; null keeps the drawable's default color.
        surfaceColor: Int? = null,
        // The resolved FOLDER text, for the name, its hint, the count and the
        // menu button; null keeps the theme's text color.
        textColor: Int? = null,
        // Style-engine radii/cuts for the card, in dp; null keeps bg_folder's
        // built-in 24dp round corners.
        cornerRadiiDp: FloatArray? = null,
        // folderShowName pref: hides the title row, its menu button too. The
        // folder's long-press menu still has what that menu held.
        showTitle: Boolean = true,
        // folderShowCount pref: the number of apps beside the name.
        showCount: Boolean = false,
        // folderShadow pref: the card's own elevation, not the window's - the
        // popup background is transparent, so the layout's 8dp is the shadow
        // anyone actually sees. Matches the menus; the window fills the screen,
        // so the only thing that could cut this shadow off is the card sitting
        // too close to the window's edge, which the margin below covers.
        shadow: Boolean = true,
        // The full-screen card's own settings: its background (off, the
        // whole screen takes the folder's colour), held to the bottom, and
        // the rows of its grid.
        cardBackground: Boolean = true,
        alignBottom: Boolean = false,
        rows: Int = 3,
        // What the full-screen card hides: the home screen's own views, which
        // fade out under it and come back as it closes.
        hideBehind: List<View> = emptyList(),
        // Animations.enabled: false skips the open/close transition.
        animate: Boolean = true,
        // Duration multiplier from the animation-speed pref.
        speed: Float = 1f,
        // False: the title is a name to read, not a field to rename in (the
        // private space card's).
        titleEditable: Boolean = true,
        // A text button on the title row, before the menu (the private space
        // card's Lock).
        actionLabel: CharSequence? = null,
        onAction: ((View) -> Unit)? = null,
        onRename: (String) -> Unit,
        // The title row's overflow button, handed over to anchor a menu on.
        onMenu: ((View) -> Unit)? = null,
        onDismiss: (() -> Unit)? = null,
        // The screen y the card stays above: the dock's top, so a folder
        // opened from the dock or the home grid never covers the dock's
        // icons. Null leaves the whole screen to it.
        keepAboveScreenY: Int? = null
    ): PopupWindow {
        // A drawer folder can be opened with the drawer's search keyboard up;
        // the card takes focus and would drop it a step late otherwise.
        anchor.hideKeyboardForWindow()

        parts.stop()
        val binding = parts.takeCard()
        adapter.newTile = parts::takeTile
        binding.folderTitle.setText(title)

        if (cornerRadiiDp != null) {
            // Style-engine corners replace the stock drawable outright.
            val density = context.resources.displayMetrics.density
            binding.folderCard.background = com.supernova.launcher.ui.theme.SurfaceShapes.background(
                surfaceColor ?: context.getColor(com.supernova.launcher.R.color.drawerBackground),
                FloatArray(4) { cornerRadiiDp[it] * density },
                context.dp(24).toFloat()
            )
        } else {
            surfaceColor?.let { color ->
                // The stock drawable's constant state is shared; mutate before
                // recoloring so only this card takes the color.
                (binding.folderCard.background?.mutate() as? GradientDrawable)?.setColor(color)
            }
        }
        // The title row reads on the card's own color: a fixed hint was white
        // on the light theme's white card. The hint only shows while the name
        // is being edited, as a cleared name shows nothing (#426). It is
        // clear the rest of the time, not gone, so the row keeps its height
        // and a screen reader still has words for the field.
        val text = textColor ?: context.getColor(com.supernova.launcher.R.color.textPrimary)
        binding.folderTitle.setTextColor(text)
        binding.folderTitle.setHintTextColor(
            android.content.res.ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
                intArrayOf(
                    androidx.core.graphics.ColorUtils.setAlphaComponent(text, HINT_ALPHA),
                    android.graphics.Color.TRANSPARENT
                )
            )
        )
        binding.folderCount.setTextColor(androidx.core.graphics.ColorUtils.setAlphaComponent(text, COUNT_ALPHA))
        binding.folderEditButton.imageTintList = android.content.res.ColorStateList.valueOf(text)
        binding.folderAction.setTextColor(text)
        binding.folderTitleRow.visibility = if (showTitle) View.VISIBLE else View.GONE
        if (!titleEditable) {
            binding.folderTitle.apply {
                isFocusable = false
                isFocusableInTouchMode = false
                isLongClickable = false
                isCursorVisible = false
                keyListener = null
            }
        }

        val immersive = mode == FolderMode.IMMERSIVE
        val hidden = if (immersive) hideBehind else emptyList()
        val metrics = context.resources.displayMetrics
        val columns = columnsFor(context, members.size, columnsOverride, immersive, adapter.iconScale)

        // The grid width is fixed so GridLayoutManager centres each tile in
        // its span instead of packing wrap_content tiles against the left edge.
        val gridWidth = gridWidthPx(context, columns, adapter.iconScale, immersive)
        val rowsNeeded = ceil(members.size / columns.toFloat()).toInt().coerceAtLeast(1)
        // Window folders cap at ~60% of the screen so long folders scroll;
        // immersive gets most of the height. Over the dock, no more than
        // the room above it (less the title row and the card's padding,
        // estimated: the card isn't measured yet).
        val screenTop = IntArray(2).also(anchor.rootView::getLocationOnScreen)[1]
        val roomAboveDock = keepAboveScreenY?.let { y ->
            y - screenTop - context.dp(STATUS_ROOM_DP) - context.dp(DOCK_GAP_DP) - 2 * context.dp(CARD_MARGIN_DP) -
                context.dp(if (showTitle) CARD_CHROME_DP else CARD_PADDING_DP)
        }
        val maxGridHeight = minOf(
            (metrics.heightPixels * if (immersive) 0.72f else 0.6f).toInt(),
            roomAboveDock ?: Int.MAX_VALUE
        ).coerceAtLeast(context.dp(MIN_GRID_DP))
        // A full-screen card held to the bottom stays above the dock.
        val dockClearance = keepAboveScreenY?.let { y ->
            screenTop + anchor.rootView.height - y + context.dp(FULL_SCREEN_DOCK_GAP_DP).toInt()
        } ?: 0
        adapter.cellWidthPx = gridWidth / columns
        adapter.cellHeightPx = cellHeightPx(context, adapter.iconScale, adapter.labelLines)
        // The full-screen card is as many rows tall as the setting says,
        // whatever the folder holds.
        val fittingRows = (maxGridHeight / adapter.cellHeightPx).coerceAtLeast(1)
        val fixedRows = rows.coerceAtMost(fittingRows)

        when (scroll) {
            FolderScroll.VERTICAL -> {
                binding.folderGrid.layoutManager = GridLayoutManager(context, columns)
                // Content-sized up to the cap, scrolling beyond it.
                binding.folderGrid.maxHeight = maxGridHeight
                binding.folderGrid.layoutParams = binding.folderGrid.layoutParams.apply {
                    width = gridWidth
                    if (immersive) height = fixedRows * adapter.cellHeightPx
                }
            }
            FolderScroll.HORIZONTAL -> {
                val cellHeight = adapter.cellHeightPx
                val visibleRows = if (immersive) fixedRows else rowsNeeded.coerceAtMost(fittingRows)
                // Pages filled row by row, the order the preview reads.
                binding.folderGrid.layoutManager = PagedGridLayoutManager(columns, visibleRows)
                // Fixed viewport so paging has a page to snap to.
                binding.folderGrid.layoutParams = binding.folderGrid.layoutParams.apply {
                    width = gridWidth
                    height = visibleRows * cellHeight
                }
                attachColumnPaging(binding.folderGrid, gridWidth, smooth = animate)
            }
        }

        // A window that pages sideways is a little wider than its columns.
        if (scroll == FolderScroll.HORIZONTAL && !immersive) {
            binding.folderCard.updatePadding(left = context.dp(PAGED_SIDE_DP), right = context.dp(PAGED_SIDE_DP))
        }
        if (!shadow || (immersive && !cardBackground)) binding.folderCard.elevation = 0f
        if (immersive && !cardBackground) binding.folderCard.background = null
        // Under a name the title row closes the card; without one the grid
        // gets the same room below as above.
        if (immersive && !showTitle) binding.folderCard.updatePadding(bottom = context.dp(CARD_END_DP))

        binding.folderGrid.adapter = adapter
        adapter.submit(members)
        if (showTitle && showCount) {
            // Kept to the folder's contents as apps leave or are added.
            fun showCount() {
                binding.folderCount.text = com.supernova.launcher.AppFormat.number(context, adapter.itemCount)
            }
            binding.folderCount.visibility = View.VISIBLE
            showCount()
            adapter.registerAdapterDataObserver(
                object : androidx.recyclerview.widget.RecyclerView.AdapterDataObserver() {
                    override fun onChanged() = showCount()
                }
            )
        }

        if (actionLabel != null && onAction != null && showTitle) {
            binding.folderAction.text = actionLabel
            binding.folderAction.visibility = View.VISIBLE
            binding.folderAction.setOnClickListener { onAction(it) }
        }

        if (onMenu != null && showTitle) {
            binding.folderEditButton.visibility = View.VISIBLE
            binding.folderEditButton.setOnClickListener { onMenu(it) }
        }

        val popup = PopupWindow(
            binding.root,
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            true
        ).apply {
            setBackgroundDrawable(ColorDrawable(0))
            elevation = 16f
            isOutsideTouchable = true
            // Both ways are animated in-view below, the close as the
            // window's exit transition. 0, not the -1 default, keeps the
            // system's own popup animation out of it.
            animationStyle = 0
            // Below Android 11 a resizing window is what reports the keyboard
            // at all; the card is lifted clear of it below either way. From
            // 11 the keyboard arrives as an inset, so the window keeps its
            // size: resized, it squeezed a long full-screen card into the
            // space above the keyboard, centred on the middle of its grid.
            softInputMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            } else {
                android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }
        }

        // The root always fills the window so the card can expand from the
        // icon underneath it; WINDOW mode just keeps the scrim transparent.
        if (immersive) {
            binding.folderScrim.setBackgroundColor(
                if (cardBackground) {
                    IMMERSIVE_SCRIM
                } else {
                    surfaceColor ?: context.getColor(com.supernova.launcher.R.color.drawerBackground)
                }
            )
        }
        binding.folderCard.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            when {
                !immersive -> Gravity.TOP or Gravity.START
                alignBottom -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                else -> Gravity.CENTER
            }
        )
        // The card swallows taps; only true outside taps reach the scrim.
        binding.folderCard.isClickable = true

        // Where the card rests once positioned: over its icon in WINDOW mode,
        // centred in IMMERSIVE.
        var restingY = 0f

        // Out of the folder icon and back into it, set once the card is laid
        // out. Closed before that, there is nothing to see go.
        var reveal: FolderReveal? = null
        var closing = false
        fun fadeBehind(alpha: Float, durationMs: Long) = hidden.forEach {
            it.animate().cancel()
            it.animate().alpha(alpha).setDuration(durationMs).start()
        }
        fun collapse(): Animator {
            binding.root.animate().cancel()
            binding.folderCard.animate().cancel()
            val closeMs = (FolderReveal.CLOSE_MS * speed).toLong()
            // A window card goes back into its icon whole. A full-screen
            // card's dimming fades with it, after most of the way.
            fadeBehind(1f, closeMs)
            val fade = ObjectAnimator.ofFloat(binding.root, View.ALPHA, 0f).apply {
                startDelay = (closeMs * FADE_AFTER).toLong()
                duration = closeMs - startDelay
            }
            return AnimatorSet().apply {
                val back = reveal?.close(closeMs)
                when {
                    back == null -> play(fade)
                    immersive -> playTogether(back, fade)
                    else -> play(back)
                }
            }
        }
        if (animate) popup.exitTransition = PopupExit(anchor, ::collapse)
        binding.folderScrim.setOnClickListener { popup.dismiss() }

        // Renaming in the title brings up the keyboard, which covered a card
        // opened low on the screen, title and all. While it is up the card
        // rises until its title row clears it, as a panned window would, and
        // it settles back when the keyboard goes.
        var imeBottom = 0
        fun clearKeyboard() {
            val card = binding.folderCard
            if (!card.isLaidOut || closing || reveal?.isRunning == true) return
            val keyboardTop = binding.root.height - imeBottom
            val cardBottom = card.top + restingY + card.height + context.dp(KEYBOARD_GAP_DP)
            val target = restingY - (cardBottom - keyboardTop).coerceAtLeast(0f)
            if (card.translationY == target) return
            if (animate) {
                card.animate().translationY(target)
                    .setDuration((LIFT_MS * speed).toLong()).setInterpolator(Motion.MOVE).start()
            } else {
                card.translationY = target
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            if (immersive) {
                // The scrim runs behind the bars (layOutBehindBars); the card
                // centres in what is left between them.
                val bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
                )
                // Centred, it sits at the screen's middle.
                val bottom = if (alignBottom) maxOf(bars.bottom, dockClearance) else maxOf(bars.top, bars.bottom)
                root.setPadding(bars.left, if (alignBottom) bars.top else bottom, bars.right, bottom)
            }
            clearKeyboard()
            insets
        }
        // A window the keyboard resized (below Android 11) reports no
        // overlap, only a shorter root.
        binding.root.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) clearKeyboard()
        }

        popup.setOnDismissListener {
            closing = true
            hidden.forEach {
                it.animate().cancel()
                it.alpha = 1f
            }
            // Touches elsewhere still reach the window while it collapses,
            // as outside ones; they are no business of a closed card's.
            popup.setTouchInterceptor(null)
            val newName = binding.folderTitle.text?.toString().orEmpty()
            // Blank too: the caller's onRename decides whether its name can
            // be cleared.
            if (newName != title) onRename(newName)
            onDismiss?.invoke()
        }

        // Start invisible either way: WINDOW mode can only be positioned once
        // the card has a measured size, and showing it centred for one frame
        // before that would flash.
        binding.root.alpha = 0f

        fun startExpand() {
            if (!animate) {
                binding.root.alpha = 1f
                hidden.forEach { it.alpha = 0f }
                return
            }
            val opening = FolderReveal(binding.folderCard, anchor, listOf(binding.folderGrid, binding.folderTitleRow))
            reveal = opening
            opening.prepare()
            // With its first frame, as the menus do: a new window takes a few
            // to come up, and most of the opening was over before it showed.
            binding.root.doOnPreDraw {
                if (closing) return@doOnPreDraw
                if (immersive) {
                    binding.root.animate().alpha(1f).setInterpolator(Motion.OUT)
                        .setDuration((SCRIM_MS * speed).toLong()).start()
                    fadeBehind(0f, (SCRIM_MS * speed).toLong())
                } else {
                    binding.root.alpha = 1f
                }
                opening.open((FolderReveal.OPEN_MS * speed).toLong(), ::clearKeyboard)
            }
        }

        binding.folderCard.doOnLayout { card ->
            if (!immersive) {
                // The folder expands in place: the card sits centred
                // over its icon's cell, clamped inside the screen with a
                // small margin. Positioned via translation - a margin change
                // here would need a second layout pass, and requestLayout
                // from inside a layout listener is unreliable.
                val anchorAt = IntArray(2).also(anchor::getLocationOnScreen)
                val rootAt = IntArray(2).also(binding.root::getLocationOnScreen)
                // Wide enough for the card's own shadow to fade out inside
                // the window rather than being cut off against its edge; a
                // material shadow reaches about twice the card's elevation.
                val margin = context.dp(CARD_MARGIN_DP)
                val left = (anchorAt[0] - rootAt[0] + (anchor.width - card.width) / 2)
                    .coerceIn(margin, (binding.root.width - card.width - margin).coerceAtLeast(margin))
                // Its bottom stays above the dock, when there is one.
                val bottom = keepAboveScreenY?.let { y -> y - rootAt[1] }
                    ?.coerceAtMost(binding.root.height - margin) ?: (binding.root.height - margin)
                val top = (cellCenterY(anchor) - rootAt[1] - card.height / 2)
                    .coerceIn(margin, (bottom - card.height).coerceAtLeast(margin))
                card.translationX = left.toFloat()
                restingY = top.toFloat()
                card.translationY = restingY
            }
            startExpand()
        }

        if (immersive) layOutInScreen(popup, binding.root)
        popup.showAtLocation(anchor, Gravity.CENTER, 0, 0)
        if (immersive) layOutBehindBars(binding.root)
        return popup
    }

    // A popup window fits inside the system bars by default, so the
    // full-screen scrim stopped at them and transparent bars showed the
    // undimmed wallpaper as two bright bands (#256). These let the window
    // run under the bars; the insets listener pads the card back clear.
    @Suppress("DEPRECATION")
    private fun layOutInScreen(popup: PopupWindow, root: View) {
        popup.isClippingEnabled = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) popup.setIsLaidOutInScreen(true)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            // Before insets types, the layout flags are what reach the nav bar.
            root.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    // From Android 11 the window's own fit-insets types decide, and
    // PopupWindow has no setter for them: clear them on the shown window's
    // params, which PopupWindow.update() edits in place and so keeps.
    private fun layOutBehindBars(root: View) {
        val decor = root.rootView
        val params = decor.layoutParams as? WindowManager.LayoutParams ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            params.setFitInsetsTypes(0)
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        context.getSystemService(WindowManager::class.java)?.updateViewLayout(decor, params)
    }


    // Horizontal folders page by the viewport: a whole page of columns per
    // swipe, settling with its columns square to the edges. PagerSnapHelper
    // centred a single column instead, so with an even column count the
    // tiles at both edges were cut in half after every swipe, and a fling
    // moved one column.
    private fun attachColumnPaging(
        grid: androidx.recyclerview.widget.RecyclerView,
        pageWidth: Int,
        smooth: Boolean
    ) {
        if (pageWidth <= 0) return
        // With animations off a page lands at once.
        fun scrollBy(rv: androidx.recyclerview.widget.RecyclerView, dx: Int) =
            if (smooth) rv.smoothScrollBy(dx, 0) else rv.scrollBy(dx, 0)
        fun maxOffset(rv: androidx.recyclerview.widget.RecyclerView) =
            (rv.computeHorizontalScrollRange() - rv.computeHorizontalScrollExtent()).coerceAtLeast(0)
        grid.onFlingListener = object : androidx.recyclerview.widget.RecyclerView.OnFlingListener() {
            override fun onFling(velocityX: Int, velocityY: Int): Boolean {
                val offset = grid.computeHorizontalScrollOffset()
                val page = offset / pageWidth
                val target = (if (velocityX > 0) page + 1 else page) * pageWidth
                scrollBy(grid, target.coerceIn(0, maxOffset(grid)) - offset)
                return true
            }
        }
        grid.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: androidx.recyclerview.widget.RecyclerView, newState: Int) {
                if (newState != androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_IDLE) return
                // A drag let go without a fling settles on the nearer page.
                val offset = rv.computeHorizontalScrollOffset()
                val target = (((offset + pageWidth / 2) / pageWidth) * pageWidth).coerceIn(0, maxOffset(rv))
                if (target != offset) scrollBy(rv, target - offset)
            }
        })
    }

    // The centre of the home cell the anchor's icon sits in: the icon's box
    // and the label's room under it, centred. An anchor without an icon is
    // its own cell.
    private fun cellCenterY(anchor: View): Int {
        val icon = anchor.findViewById<View>(com.supernova.launcher.R.id.icon)
            ?: return IntArray(2).also(anchor::getLocationOnScreen)[1] + anchor.height / 2
        val iconTop = IntArray(2).also(icon::getLocationOnScreen)[1]
        return iconTop + (icon.height + context.dp(CellGeometry.BLOCK_EXTRA_DP).toInt()) / 2
    }

    companion object {
        private const val HINT_ALPHA = 0x80
        private const val COUNT_ALPHA = 0xB3

        // A member's icon box grows with the folder's icon size
        // (FolderMemberAdapter), and its cell with the box: wider by
        // CELL_SIDE_DP up to CELL_WIDTH_CAP_DP, taller by the room for the
        // label and each line it may take, as measured beside the launcher this one copies.
        private fun iconBoxPx(context: Context, iconScale: Float): Int =
            (context.dp(ICON_BOX_DP) * iconScale).toInt()

        private fun cellWidthPx(context: Context, iconScale: Float, immersive: Boolean = false): Int {
            val wide = iconBoxPx(context, iconScale) + context.dp(CELL_SIDE_DP).toInt()
            return if (immersive) wide else min(wide, context.dp(CELL_WIDTH_CAP_DP))
        }

        fun cellHeightPx(context: Context, iconScale: Float, labelLines: Int): Int =
            iconBoxPx(context, iconScale) + context.dp(CELL_LABEL_BASE_DP + labelLines * CELL_LABEL_LINE_DP).toInt()

        // The member grid's width: a cell per column, as wide as the icon
        // size needs, held inside the screen. The settings preview draws
        // its window at this width too.
        fun gridWidthPx(context: Context, columns: Int, iconScale: Float, immersive: Boolean = false): Int =
            min(
                columns * cellWidthPx(context, iconScale, immersive),
                context.resources.displayMetrics.widthPixels -
                    2 * context.dp(if (immersive) FULL_SCREEN_MARGIN_DP else CARD_MARGIN_DP)
            )

        // How many columns a folder of `count` apps opens with. The preview
        // asks too, to show the window's top-left corner.
        fun columnsFor(context: Context, count: Int, columnsOverride: Int, immersive: Boolean, iconScale: Float): Int {
            if (columnsOverride > 0) return columnsOverride
            val portraitColumns = when {
                immersive -> 4
                count <= 4 -> 2
                count <= 9 -> 3
                else -> 4
            }
            // Landscape has width to spare and very little height: the same
            // column count there makes a tall card that has to scroll before
            // it has shown four apps, so the members lay out wider instead.
            // Capped by what the window can actually hold, and never wider
            // than the folder has members to fill.
            val metrics = context.resources.displayMetrics
            return if (metrics.widthPixels <= metrics.heightPixels) {
                portraitColumns
            } else {
                val roomPx = metrics.widthPixels - 2 * context.dp(CARD_MARGIN_DP)
                val fitsWidth = (roomPx / cellWidthPx(context, iconScale)).coerceAtLeast(2)
                (portraitColumns + LANDSCAPE_EXTRA_COLUMNS)
                    .coerceAtMost(fitsWidth)
                    .coerceAtMost(count.coerceAtLeast(2))
            }
        }

        // 37%-black dim behind the immersive card (#5E000000).
        private const val IMMERSIVE_SCRIM = 0x5E000000

        // item_icon's icon box, before the size setting scales it.
        private const val ICON_BOX_DP = 48
        private const val CELL_SIDE_DP = 29.33f
        private const val CELL_WIDTH_CAP_DP = 80
        private const val CELL_LABEL_BASE_DP = 19f
        private const val CELL_LABEL_LINE_DP = 18.33f

        // Columns a landscape folder gains over its portrait count, trading
        // the height it does not have for the width it does.
        private const val LANDSCAPE_EXTRA_COLUMNS = 2

        // A full-screen card's dimming comes in. The card's own motion is
        // FolderReveal's.
        private const val SCRIM_MS = 100L

        // How far into the close the card starts to fade.
        private const val FADE_AFTER = 0.45f

        private const val LIFT_MS = 200L

        // Room left between the card's title row and the keyboard's top.
        private const val KEYBOARD_GAP_DP = 12
        // A window card's distance from the screen's edges, and the full-screen card's.
        private const val CARD_MARGIN_DP = 8
        private const val FULL_SCREEN_MARGIN_DP = 28
        // What a paging window has beside its columns, each side.
        private const val PAGED_SIDE_DP = 2
        // What the full-screen card has under its grid when it has no name row.
        private const val CARD_END_DP = 8
        // Between a card and the dock it stays above; the full-screen card's
        // bottom edge sits just under the dock's top.
        private const val DOCK_GAP_DP = 8
        private const val FULL_SCREEN_DOCK_GAP_DP = -2.33f
        // Estimates for sizing the grid above the dock before the card is
        // measured: the status bar, the title row with the card's padding,
        // the padding alone, and the least grid left to scroll in.
        private const val STATUS_ROOM_DP = 48
        private const val CARD_CHROME_DP = 46
        private const val CARD_PADDING_DP = 8
        private const val MIN_GRID_DP = 96
    }
}
