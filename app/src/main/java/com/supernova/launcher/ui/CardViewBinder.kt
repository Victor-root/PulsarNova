package com.supernova.launcher.ui

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ItemFeedCustomBinding
import com.supernova.launcher.widget.SupernovaWidgetHostView
import com.supernova.launcher.feed.FeaturedType
import com.supernova.launcher.feed.FeedCard

// Renders a custom card into item_feed_custom: its name and menu button
// (none for an unnamed card), a large featured tile (or hosted widget), then
// wrapping chips. The menu is a long-press too. One binder per
// surface (feed, drawer, search, editor preview) so each can route launches
// and the menu its own way; the look is identical everywhere.
class CardViewBinder(
    private val callbacks: Callbacks,
    // Whether a long-press on the card opens its menu. The feed says no:
    // there a long-press picks the card up to move it, and the menu opens
    // when it is let go where it was (FeedCardOrder).
    private val longPressMenu: Boolean = true
) {

    class Callbacks(
        // type APP/SHORTCUT; target uses the gesture payload encodings.
        val onLaunchTarget: (FeaturedType, String, View) -> Unit,
        // Hosted widget view for a WIDGET featured card, or null when the id
        // is unbound (post-restore) - the card then shows nothing featured.
        val widgetView: (Int) -> View?,
        val iconForTarget: (String) -> Drawable?,
        // App / shortcut label for a target, used for the featured tile and
        // as the header fallback for an unnamed card.
        val labelForTarget: (String) -> String?,
        // The long-press menu; null for none (the previews).
        // The card's menu, at the point it was asked for (window
        // coordinates), or null for a surface that has none.
        val onMenu: ((FeedCard, View, android.graphics.PointF) -> Unit)?
    )

    // The room one card has on this surface (the list's whole box and its
    // padding), for a "Fullscreen" widget card. Only the feed sets it;
    // everywhere else such a card keeps its stepper height. Null or empty
    // (not laid out yet) also means the stepper height; the feed binds again
    // once it has a size.
    var fillSpace: (() -> com.supernova.launcher.feed.CardFill.Box?)? = null

    private var cardColor: Int = 0xF0202124.toInt()
    private var textColor: Int = Color.WHITE
    private var accentColor: Int = Color.WHITE

    fun setAppearance(card: Int, text: Int, accent: Int) {
        cardColor = card
        textColor = text
        accentColor = accent
    }

    fun bind(binding: ItemFeedCustomBinding, card: FeedCard) {
        val context = binding.root.context
        val featuredLabel = card.featuredTarget?.let { target ->
            if (FeaturedType.fromName(card.featuredType) == FeaturedType.WIDGET) null
            else callbacks.labelForTarget(target)
        }
        bindHeader(binding, card)
        val hasFeatured = bindFeatured(binding, card, featuredLabel)
        bindLongPress(binding, card)
        val hasActions = bindActions(binding, card)
        binding.customActions.visibility = if (hasActions) View.VISIBLE else View.GONE
        spaceBlocks(binding, card, hasFeatured, hasActions)
        applyFill(binding, card)
    }

    // The room around each block. An app's or a shortcut's icon stands in a
    // box taller than itself, so it takes less above it than the chips do;
    // the hairline is between the two only.
    private fun spaceBlocks(binding: ItemFeedCustomBinding, card: FeedCard, featured: Boolean, actions: Boolean) {
        val context = binding.root.context
        val named = binding.cardHeader.root.isVisible
        val framed = card.showFrame
        fun gap(view: View, top: Int, bottom: Int) = view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = context.dp(top)
            bottomMargin = context.dp(bottom)
        }
        val side = if (framed && FeaturedType.fromName(card.featuredType) == FeaturedType.WIDGET) SIDE_DP else 0
        binding.customFeatured.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = context.dp(side)
            marginEnd = context.dp(side)
        }
        val edge = if (framed) SIDE_DP else 0
        gap(binding.customFeatured, if (named) FEATURED_TOP_DP else edge, edge)
        gap(
            binding.customActions,
            when {
                featured -> CHIPS_UNDER_RULE_DP
                named -> CHIPS_TOP_DP
                else -> SIDE_DP
            },
            edge
        )
        binding.cardRule.visibility = if (featured && actions && framed) View.VISIBLE else View.GONE
        binding.cardRule.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, RULE_ALPHA))
    }

    // "Fullscreen": the widget is the whole screen. The row drops its
    // plate, its header and its gaps, reaches back over the list's
    // horizontal padding and takes the list's whole height, and the
    // featured box takes whatever is left of the row - so the widget is
    // the screen, the list's padding and the system bars under it
    // included. A row reused by a normal card gets its own size back.
    private fun applyFill(binding: ItemFeedCustomBinding, card: FeedCard) {
        val root = binding.root
        val margins = root.layoutParams as? ViewGroup.MarginLayoutParams
        val featured = binding.customFeatured
        val hosted = featured.getChildAt(0) as? android.appwidget.AppWidgetHostView
        val box = fillSpace?.takeIf { card.fillPage }?.invoke()?.takeIf { it.width > 0 && it.height > 0 }
        (hosted as? SupernovaWidgetHostView)?.let {
            it.squareCorners = box != null
            // Whatever the pull left on it: the feed sets it again on the
            // next layout if this card is still the fullscreen one.
            it.cardInset = SupernovaWidgetHostView.CardInset()
        }
        if (hosted == null || box == null) {
            val gap = root.resources.getDimensionPixelSize(R.dimen.feed_card_gap)
            margins?.setMargins(0, gap, 0, gap)
            margins?.height = ViewGroup.LayoutParams.WRAP_CONTENT
            root.layoutParams = margins ?: root.layoutParams
            (featured.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.height = ViewGroup.LayoutParams.WRAP_CONTENT
                it.weight = 0f
                featured.layoutParams = it
            }
            return
        }
        (root.background?.mutate() as? GradientDrawable)?.setColor(Color.TRANSPARENT)
        binding.cardHeader.root.visibility = View.GONE
        binding.cardRule.visibility = View.GONE
        featured.updateLayoutParams<ViewGroup.MarginLayoutParams> { setMargins(0, 0, 0, 0) }
        // Nothing but the widget: shortcuts a card kept from before it
        // went fullscreen are not drawn over the page.
        binding.customActions.visibility = View.GONE
        margins?.let {
            it.setMargins(-box.left, 0, -box.right, 0)
            // The list's own height. MATCH_PARENT would not do: a row's
            // match is the list less its decorations, and the first row's
            // decoration is the room it leaves for the search pill.
            // FeedFillPages keeps this true through every later layout.
            it.height = box.height
            root.layoutParams = it
        }
        (featured.layoutParams as? LinearLayout.LayoutParams)?.let {
            it.height = 0
            it.weight = 1f
            featured.layoutParams = it
        }
        hosted.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    // The card's menu, against the card. False when this surface has none.
    // `at` is where the press that asked for the menu landed, in window
    // coordinates; without one the last press on this card is used, which
    // is what a long-press on another surface leaves behind.
    fun openMenu(
        binding: ItemFeedCustomBinding,
        card: FeedCard,
        at: android.graphics.PointF? = null
    ): Boolean {
        val menu = callbacks.onMenu ?: return false
        menu(card, binding.root, at ?: press)
        return true
    }

    // Where the card was last pressed, in window coordinates.
    private val press = android.graphics.PointF()

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun trackPress(view: View) {
        view.setOnTouchListener { pressed, event ->
            if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                val location = IntArray(2).also(pressed::getLocationInWindow)
                press.set(location[0] + event.x, location[1] + event.y)
            }
            false
        }
    }

    // A long-press opens the menu where this surface wants it to. A hosted
    // widget performs the long-click itself, not the card, so it gets the
    // card's too; one widget view serves the feed and search in turn, so it
    // is set (or cleared) on every bind.
    private fun bindLongPress(binding: ItemFeedCustomBinding, card: FeedCard) {
        val longPress = if (longPressMenu && callbacks.onMenu != null) {
            View.OnLongClickListener { openMenu(binding, card) }
        } else {
            null
        }
        val hosted = binding.customFeatured.getChildAt(0) as? android.appwidget.AppWidgetHostView
        for (view in listOfNotNull(binding.root, hosted)) {
            view.setOnLongClickListener(longPress)
            if (longPress == null) view.isLongClickable = false
            trackPress(view)
        }
    }

    // The plate, and a header only for a named card (its name).
    // A card with its background off is its content alone, edge to edge,
    // like a widget on the home screen. Set both ways on every bind, since
    // rows are reused.
    private fun bindHeader(binding: ItemFeedCustomBinding, card: FeedCard) {
        val framed = card.showFrame
        (binding.root.background?.mutate() as? GradientDrawable)
            ?.setColor(if (framed) cardColor else Color.TRANSPARENT)
        val name = card.name.trim().takeIf { framed && it.isNotEmpty() }
        binding.cardHeader.root.visibility = if (name != null) View.VISIBLE else View.GONE
        CardHeader.fill(binding.cardHeader, name.orEmpty(), R.drawable.ic_card_star, textColor) { at ->
            openMenu(binding, card, at)
        }
        if (callbacks.onMenu == null) binding.cardHeader.cardMenu.visibility = View.GONE
    }

    private fun bindFeatured(
        binding: ItemFeedCustomBinding,
        card: FeedCard,
        featuredLabel: String?
    ): Boolean {
        val container = binding.customFeatured
        container.removeAllViews()
        val context = container.context
        val type = FeaturedType.fromName(card.featuredType)
        val shown: Boolean = when (type) {
            FeaturedType.APP, FeaturedType.SHORTCUT -> {
                val target = card.featuredTarget
                if (target == null) {
                    false
                } else {
                    val label = featuredLabel
                        ?: com.supernova.launcher.data.LaunchTarget.split(target).first.substringBefore('/')
                    val chip = ShortcutChip(label, copied(callbacks.iconForTarget(target))) { view ->
                        callbacks.onLaunchTarget(type, target, view)
                    }
                    val tile = FeaturedTile.view(context, chip, iconFirst = type == FeaturedType.APP, textColor)
                    container.clipChildren = false
                    container.addView(
                        tile,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    )
                    true
                }
            }
            FeaturedType.WIDGET -> {
                val hosted = card.appWidgetId?.let(callbacks.widgetView)
                if (hosted == null) {
                    // The stand-in where the widget can't be hosted: the
                    // settings rendering, or an id left unbound by a restore.
                    container.addView(
                        TextView(context).apply {
                            setText(R.string.card_widget_unavailable)
                            setTextColor((0xB3 shl 24) or (textColor and 0xFFFFFF))
                            textSizeOf(R.dimen.text_body)
                            setPadding(0, context.dp(14), 0, context.dp(14))
                        },
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    )
                    true
                } else {
                    (hosted.parent as? ViewGroup)?.removeView(hosted)
                    container.addView(
                        hosted,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, context.dp(card.widgetHeight)
                        )
                    )
                    true
                }
            }
            null -> false
        }
        container.visibility = if (shown) View.VISIBLE else View.GONE
        return shown
    }

    private fun bindActions(binding: ItemFeedCustomBinding, card: FeedCard): Boolean {
        val flow = binding.customActions
        flow.removeAllViews()
        flow.horizontalGap = flow.context.dp(ShortcutChip.GAP_DP)
        val context = flow.context
        var count = 0
        card.actions.take(FeedCard.MAX_ACTIONS).forEach { action ->
            val type = FeaturedType.fromName(action.type) ?: return@forEach
            if (type == FeaturedType.WIDGET) return@forEach
            val label = action.label.ifBlank {
                callbacks.labelForTarget(action.target)
                    ?: com.supernova.launcher.data.LaunchTarget.split(action.target).first.substringBefore('/')
            }
            val chip = ShortcutChip(label, callbacks.iconForTarget(action.target)) { view ->
                callbacks.onLaunchTarget(type, action.target, view)
            }
            flow.addView(ShortcutChip.view(context, chip, ShortcutChip.fill(cardColor, accentColor), textColor))
            count++
        }
        return count > 0
    }

    companion object {
        // As measured on the reference.
        private const val SIDE_DP = 16
        private const val FEATURED_TOP_DP = 4
        private const val CHIPS_TOP_DP = 8
        private const val CHIPS_UNDER_RULE_DP = 20
        private const val RULE_ALPHA = 0x33
    }
}

// Cached drawables share their bounds: a view gets a copy of its own.
private fun copied(icon: Drawable?): Drawable? = icon?.constantState?.newDrawable()?.mutate() ?: icon
