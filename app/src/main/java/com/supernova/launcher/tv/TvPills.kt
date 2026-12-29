package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

internal const val PILL_H = 34
internal const val PILL_ICON = 20
private const val PILL_ICON_W = 48
private const val PILL_GAP = 8

// A rounded button with words: white once focused.
@Composable
internal fun PillButton(label: String, focused: Boolean, modifier: Modifier) {
    val fill by animateColorAsState(if (focused) TvTheme.focusFill else TvTheme.faint8, label = "pillFill")
    val ink by animateColorAsState(if (focused) TvTheme.focusInk else TvTheme.text, label = "pillInk")
    Box(
        modifier.height(PILL_H.dp).background(fill, RoundedCornerShape((PILL_H / 2).dp))
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        TvText(label, style = TvTheme.search.copy(color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// The same with an icon alone, for a list of them too long for words.
@Composable
internal fun PillIcon(icon: ImageBitmap, label: String, focused: Boolean) {
    val fill by animateColorAsState(if (focused) TvTheme.focusFill else TvTheme.faint8, label = "pillFill")
    val ink by animateColorAsState(if (focused) TvTheme.focusInk else TvTheme.text, label = "pillInk")
    Box(
        Modifier.size(PILL_ICON_W.dp, PILL_H.dp).background(fill, RoundedCornerShape((PILL_H / 2).dp)),
        contentAlignment = Alignment.Center
    ) { Image(icon, label, Modifier.size(PILL_ICON.dp), colorFilter = ColorFilter.tint(ink)) }
}

// The buttons side by side; when they don't all fit, only the longest ones
// are cut, down to what the others leave them.
@Composable
internal fun FittedRow(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = PILL_GAP.dp.roundToPx()
        val wanted = measurables.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        val most = widest(wanted, constraints.maxWidth - gap * (wanted.size - 1).coerceAtLeast(0))
        val placed = measurables.mapIndexed { i, pill -> pill.measure(Constraints(maxWidth = minOf(wanted[i], most))) }
        layout(constraints.maxWidth, placed.maxOfOrNull { it.height } ?: 0) {
            var x = 0
            placed.forEach {
                it.placeRelative(x, 0)
                x += it.width + gap
            }
        }
    }
}

// The width to cut [wanted] to so that they all fit in [room].
internal fun widest(wanted: List<Int>, room: Int): Int {
    var left = room
    wanted.sorted().forEachIndexed { i, width ->
        val share = left / (wanted.size - i)
        if (width > share) return share.coerceAtLeast(0)
        left -= width
    }
    return wanted.maxOrNull() ?: 0
}
