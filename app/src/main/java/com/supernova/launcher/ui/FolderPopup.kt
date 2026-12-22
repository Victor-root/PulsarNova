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
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.view.updatePaddingRelative
import com.supernova.launcher.data.LauncherItem

// Opens a folder in place over the workspace instead of in a modal dialog.
// WINDOW mode is the classic anchored card; IMMERSIVE fills the screen over a
// dimmed scrim. Content lives in a RecyclerView grid of whole pages, which go
// up or sideways per FolderScroll. Reveal: the card expands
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
        val sideways = scroll == FolderScroll.HORIZONTAL
        val measures = FolderMeasures(
            context, FolderLook(adapter.iconScale, adapter.labelLines, immersive, sideways)
        )
        val space = FolderSpace.around(anchor, keepAboveScreenY)
        val fitting = measures.grid(members.size, columnsOverride, space.height)
        // The full-screen card is as many rows tall as the setting says,
        // whatever the folder holds.
        val grid = if (immersive) {
            FolderGrid.of(members.size, fitting.columns, rows.coerceAtMost(measures.rowsWithin(space.height)))
        } else {
            fitting
        }
        // A full-screen card held to the bottom stays above the dock.
        val dockClearance = keepAboveScreenY?.let { space.below + context.dp(FULL_SCREEN_DOCK_GAP_DP).toInt() } ?: 0
        val cellWidth = measures.cellWidth(grid.columns)
        adapter.cellWidthPx = cellWidth
        adapter.cellHeightPx = measures.cellHeight
        val pages = PagedGridLayoutManager(grid.columns, grid.rows, vertical = !sideways, gap = pageGap(sideways))
        binding.folderGrid.layoutManager = pages
        // The full-screen card has the same room under its grid as above.
        if (immersive) binding.folderGrid.updatePadding(bottom = binding.folderGrid.paddingTop)
        binding.folderGrid.updateLayoutParams {
            width = grid.columns * cellWidth
            height = grid.rows * measures.cellHeight + binding.folderGrid.run { paddingTop + paddingBottom }
        }
        FolderPager(binding.folderGrid, pages, smooth = animate).attach()
        // The card's round corners cut the page that scrolls under them.
        binding.folderCard.clipToOutline = true
        // A window whose pages go up has their dots beside its columns.
        if (grid.paged && !sideways && !immersive) {
            binding.folderPages.minimumWidth = grid.columns * cellWidth + context.dp(DOTS_COLUMN_DP)
            binding.folderTitleRow.updatePaddingRelative(end = context.dp(DOTS_COLUMN_DP))
        }

        if (!shadow || (immersive && !cardBackground)) binding.folderCard.elevation = 0f
        if (immersive && !cardBackground) binding.folderCard.background = null
        binding.folderGrid.adapter = adapter
        adapter.submit(members)
        val dots = if (sideways) binding.folderRowDots else binding.folderSideDots
        dots.configure(
            upright = !sideways,
            surface = surfaceColor ?: context.getColor(com.supernova.launcher.R.color.drawerBackground),
            text = text,
            motion = if (animate) speed else 0f
        )
        dots.follow(binding.folderGrid, pages) { FolderGrid.of(it, grid.columns, grid.rows).pages }
        // The name makes room for the dots beside it.
        if (sideways && grid.paged) {
            binding.folderTitle.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            binding.folderTitle.updatePaddingRelative(
                start = context.resources.getDimensionPixelSize(com.supernova.launcher.R.dimen.folder_title_start)
            )
        }
        if (immersive) {
            val overScrim = if (cardBackground) android.graphics.Color.WHITE else text
            FolderHead(binding).lift(overScrim, adapter.labelFont)
        }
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
            // The full-screen card's name is over it.
            val nameBottom = card.top + restingY + if (immersive) 0 else card.height
            val cardBottom = nameBottom + context.dp(KEYBOARD_GAP_DP)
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
            val opening = FolderReveal(binding.folderCard, anchor, listOf(binding.folderPages, binding.folderTitleRow))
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
                // The folder expands in place, over its icon's cell. Positioned
                // via translation - a margin change here would need a second
                // layout pass, and requestLayout from inside a layout
                // listener is unreliable.
                val at = space.placed(card, binding.root, anchor)
                card.translationX = at.x.toFloat()
                restingY = at.y.toFloat()
                card.translationY = restingY
            }
            startExpand()
        }

        // A window taller than the room between the bars runs under them too.
        val nameHeight = if (showTitle) {
            context.resources.getDimensionPixelSize(com.supernova.launcher.R.dimen.folder_title_row)
        } else {
            0
        }
        val underBars = immersive || binding.folderGrid.layoutParams.height + nameHeight > space.height
        if (underBars) layOutInScreen(popup, binding.root)
        popup.showAtLocation(anchor, Gravity.CENTER, 0, 0)
        if (underBars) layOutBehindBars(binding.root)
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

    // Pages going up part a little more than their rows do.
    private fun pageGap(sideways: Boolean): Int = if (sideways) 0 else context.dp(PAGE_GAP_DP)

    companion object {
        private const val HINT_ALPHA = 0x80
        private const val COUNT_ALPHA = 0xB3

        // 37%-black dim behind the immersive card (#5E000000).
        private const val IMMERSIVE_SCRIM = 0x5E000000

        // A full-screen card's dimming comes in. The card's own motion is
        // FolderReveal's.
        private const val SCRIM_MS = 100L

        // How far into the close the card starts to fade.
        private const val FADE_AFTER = 0.45f

        private const val LIFT_MS = 200L

        // Room left between the card's title row and the keyboard's top.
        private const val KEYBOARD_GAP_DP = 12

        // The full-screen card's bottom edge sits just under the dock's top.
        private const val FULL_SCREEN_DOCK_GAP_DP = -2.33f

        // What the dots of a window's pages widen it by, and what parts a
        // page from the next under it.
        private const val DOTS_COLUMN_DP = 16
        private const val PAGE_GAP_DP = 16
    }
}
