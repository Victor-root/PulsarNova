package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val ITEM_MS = 180
private const val SCROLL_MS = 220
private const val ITEM_GROW = 0.03f
private const val DISABLED = 0.4f

// The menu's panel: its paddings, its head, and what is left on the screen
// for its rows.
internal const val MENU_TOP = 18
internal const val MENU_BOTTOM = 14
private const val MENU_HEAD = 66
private const val MENU_MARGIN = 24
private const val ROOM = TvLayout.STAGE_H - 2 * MENU_MARGIN - MENU_TOP - MENU_BOTTOM - MENU_HEAD

// A row and the gap under it, and closer rows for a menu too long otherwise.
private const val ROW_STEP = 54
private const val CLOSE_STEP = 46
private const val ROW_GAP = 2
// The line between the app's shortcuts and what the home does with the app.
private const val LINE_ROOM = 13
private const val FADE = 28
private const val ICON = 22
private const val SHORTCUT_ICON = 28
private const val GLYPH = 18

// Where the rows stand, in dp.
private class MenuPlan(rows: Int, private val shortcuts: Int) {
    val line = if (shortcuts in 1 until rows) LINE_ROOM else 0
    val step = if (rows * ROW_STEP + line <= ROOM) ROW_STEP else CLOSE_STEP
    private val total = rows * step + line
    // Of a menu longer than the screen, the last row in sight is half shown:
    // it says there are more.
    val room = if (total <= ROOM) total else ROOM - (ROOM - line - step / 2) % step
    val hidden = total - room

    // How far the list goes up for the focus on [index].
    fun scroll(index: Int): Int {
        val top = index * step + if (index >= shortcuts) line else 0
        return (top + (step - room) / 2).coerceIn(0, hidden)
    }
}

// The rows of the menu. Those of an app with shortcuts can be more than the
// screen holds: the list then follows the focus.
@Composable
internal fun MenuRows(items: List<TvMenuItem>, index: Int, appName: String) {
    val shortcuts = items.count { it is TvMenuItem.Shortcut }
    val plan = remember(items) { MenuPlan(items.size, shortcuts) }
    val target = plan.scroll(index)
    val scroll by animateFloatAsState(target.toFloat(), TvTheme.move(SCROLL_MS), label = "menuScroll")
    val fades = if (plan.hidden > 0) {
        Modifier.fadeEdges(top = if (target > 0) FADE else 0, bottom = if (target < plan.hidden) FADE else 0)
    } else {
        Modifier
    }
    Box(Modifier.fillMaxWidth().height(plan.room.dp).then(fades)) {
        Column(
            Modifier.wrapContentHeight(align = Alignment.Top, unbounded = true)
                .graphicsLayer { translationY = -scroll * density }
                .padding(horizontal = 16.dp)
        ) {
            items.forEachIndexed { i, item ->
                if (i == shortcuts && plan.line > 0) MenuLine()
                MenuRow(item, appName, i == index, plan.step - ROW_GAP)
            }
        }
    }
}

@Composable
private fun MenuLine() = Box(
    Modifier.height(LINE_ROOM.dp).padding(start = 14.dp, end = 14.dp, top = 5.dp, bottom = 7.dp)
        .fillMaxWidth().background(TvTheme.text.copy(alpha = 0.12f))
)

@Composable
private fun MenuRow(item: TvMenuItem, appName: String, focused: Boolean, height: Int) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(ITEM_MS), label = "item")
    val fill by animateColorAsState(if (focused) TvTheme.focusFill else Color.Transparent, label = "itemFill")
    val ink by animateColorAsState(if (focused) TvTheme.focusInk else TvTheme.text, label = "itemInk")
    val off = item is TvMenuItem.Action && !item.enabled
    Row(
        Modifier.padding(bottom = ROW_GAP.dp).fillMaxWidth().height(height.dp)
            .graphicsLayer {
                val s = 1f + ITEM_GROW * lift
                scaleX = s
                scaleY = s
                alpha = if (off) DISABLED else 1f
            }
            .background(fill, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Centred on the actions' icons, whatever its own size.
        Box(Modifier.padding(end = 14.dp).size(ICON.dp), contentAlignment = Alignment.Center) {
            when (item) {
                is TvMenuItem.Action -> TvIcon(item.action.icon, ICON.dp, ink)
                is TvMenuItem.Shortcut -> ShortcutPicture(item.shortcut)
            }
        }
        TvText(
            when (item) {
                is TvMenuItem.Action -> stringResource(item.action.label, appName)
                is TvMenuItem.Shortcut -> item.shortcut.label
            },
            style = TvTheme.menuItem.copy(color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

// A shortcut's own picture, round as an app's badge. It comes a moment after
// the menu, in the place kept for it.
@Composable
private fun ShortcutPicture(shortcut: TvShortcut) {
    val context = LocalContext.current
    val size = with(LocalDensity.current) { SHORTCUT_ICON.dp.roundToPx() }
    val icon by produceState<TvShortcutIcon?>(null, shortcut) { value = TvShortcuts.icon(context, shortcut, size) }
    icon?.let {
        Box(
            Modifier.requiredSize(SHORTCUT_ICON.dp).clip(CircleShape)
                .background(if (it.fills) Color.Transparent else Color.White),
            contentAlignment = Alignment.Center
        ) { Image(it.image, null, Modifier.size((if (it.fills) SHORTCUT_ICON else GLYPH).dp)) }
    }
}
