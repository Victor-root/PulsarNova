package com.supernova.launcher.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val SLIDE_MS = 380
private const val FADE_MS = 300
private const val FADE_TOP = 40
private const val FADE_BOTTOM = 20
private const val CLIP_FADE = 12
private const val SLID = 0.5f
private const val ROW_BELOW = 90
private const val CLIP_ABOVE = 100
private const val CLIP_BELOW = 140
private const val RAIL_VIEW_H = TvLayout.STAGE_H - TvLayout.RAIL_VIEW_TOP

// The rail style of the TV home, an Android 8 style rail with PulsarNova's
// look: a row of cards for each source, an icon in the rail on its left
// that names it, and what is focused described above. The apps list slides
// over it (TvAppsPanel).
@Composable
internal fun TvRailHome(
    state: TvHomeState,
    posters: TvPosters,
    glow: () -> Color,
    onFocusBounds: (android.graphics.Rect) -> Unit
) {
    val rows = state.rows
    val tileW = state.store.tileSize.widthDp
    val tileH = TvLayout.cardHeight(tileW)
    val custom = state.customizeShown
    val heights = remember(rows, tileH, custom) {
        rows.map { TvLayout.rowHeight(it, tileH) } + if (custom) listOf(TvLayout.RAIL_BUTTON_H) else emptyList()
    }
    val tops = remember(heights) { TvLayout.railTops(heights) }
    // The focus is on a row, or on the button after the last.
    val focused = if (state.onCustomize) rows.size else state.row.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
    val shift = (tops.getOrElse(focused) { TvLayout.RAIL_FIRST_Y } - TvLayout.RAIL_FIRST_Y)
    val scroll = animateFloatAsState(-shift.toFloat(), TvTheme.move(SLIDE_MS), label = "scroll")
    // The rows slide right to make room for the controls of an app's row.
    val controls = state.onRail && state.rows.getOrNull(state.row)?.channel != null &&
        (state.railControl != RailControl.ICON || state.reordering)
    val aside by animateFloatAsState(
        if (controls) TvLayout.RAIL_CONTROLS_SHIFT.toFloat() else 0f, TvTheme.move(SLIDE_MS), label = "aside"
    )
    val now by rememberNow()
    Box(Modifier.size(TvLayout.STAGE_W.dp, TvLayout.STAGE_H.dp)) {
        RailTopBar(state, now)
        RailInfo(state, now)
        Box(
            Modifier.at(0, TvLayout.RAIL_VIEW_TOP)
                .size(TvLayout.STAGE_W.dp, RAIL_VIEW_H.dp)
                .fadeEdges(top = if (state.row >= 1) FADE_TOP else 0, bottom = FADE_BOTTOM)
        ) {
            val window = {
                Rect(0f, 0f, TvLayout.STAGE_W.toFloat(), RAIL_VIEW_H.toFloat()).translate(0f, -scroll.value)
            }
            Box(Modifier.graphicsLayer { translationY = scroll.value * density; translationX = aside * density }) {
                rows.forEachIndexed { index, row ->
                    val y = tops[index] - TvLayout.RAIL_VIEW_TOP
                    // Rows far off the stage are left out.
                    if (!near(tops[index] - shift, TvLayout.STAGE_H, reach = 1)) return@forEachIndexed
                    key(row.key) {
                        val alpha = rowAlpha(index, focused)
                        val inSight = near(tops[index] - shift, TvLayout.STAGE_H)
                        val seen = Modifier.within(rowExtent(y, heights[index]), window)
                        RailRow(
                            state, posters, index, row, y, tileW, heights[index], alpha,
                            glow, inSight, onFocusBounds, seen
                        )
                    }
                }
                if (custom) {
                    val index = rows.size
                    val y = tops[index] - TvLayout.RAIL_VIEW_TOP
                    CustomizeButton(
                        state.onCustomize,
                        Modifier.within(rowExtent(y, heights[index]), window).at(TvLayout.RAIL_CARDS_X, y)
                            .graphicsLayer { alpha = rowAlpha(index, focused) }
                    )
                }
            }
        }
    }
}

// What a row covers: its controls on the left, its cards with the halo of the
// focus, and the name that hangs under its icon.
private fun rowExtent(y: Int, height: Int) = Rect(
    -TvLayout.RAIL_CONTROLS_SHIFT.toFloat(), (y - HALO).toFloat(),
    TvLayout.STAGE_W.toFloat(), (y + height + ROW_BELOW).toFloat()
)

// The rows before the focused one are gone.
private fun rowAlpha(index: Int, focused: Int): Float = if (index < focused) 0f else 1f

@Composable
private fun RailRow(
    state: TvHomeState,
    posters: TvPosters,
    index: Int,
    row: TvRow,
    y: Int,
    tileW: Int,
    height: Int,
    alpha: Float,
    glow: () -> Color,
    inSight: Boolean,
    onFocusBounds: (android.graphics.Rect) -> Unit,
    modifier: Modifier
) {
    val dim by animateFloatAsState(alpha, TvTheme.move(FADE_MS), label = "dim")
    val widths = remember(row, tileW, height) { rowWidths(row, tileW, height, add = true) }
    val xs = remember(widths) { widths.runningFold(TvLayout.RAIL_CARDS_X) { x, w -> x + w + TvLayout.GAP } }
    val col by remember(index) { derivedStateOf { state.rowCol(index) } }
    val shift = rowShift(xs, TvLayout.RAIL_CARDS_X, col)
    val slide = animateFloatAsState(-shift.toFloat(), TvTheme.move(ROW_SLIDE_MS), label = "slide")
    // Cards go under the rail's clip as long as the row is slid, also on its
    // way back.
    val slid by remember { derivedStateOf { slide.value < -SLID } }
    val left = if (slid) TvLayout.RAIL_CLIP_X else 0
    val window = ROW_WINDOW.copy(left = left.toFloat())
    Box(modifier.graphicsLayer { this.alpha = dim; compositingStrategy = CompositingStrategy.ModulateAlpha }) {
        RailItem(state, row, index, y, height)
        // Nothing cuts the halo and the ring of the cards: before the row has
        // slid there is no clip, after it the clip reaches far past the row
        // above and below, and its left edge fades under the rail.
        Box(
            Modifier.at(left, y - CLIP_ABOVE)
                .size((TvLayout.STAGE_W - left).dp, (height + CLIP_ABOVE + CLIP_BELOW).dp)
                .then(if (slid) Modifier.fadeEdges(left = CLIP_FADE) else Modifier)
        ) {
            Box(Modifier.at(-left, CLIP_ABOVE)) {
                val track = RowTrack(widths, xs, shift, slide, inSight)
                RowCards(state, posters, index, row, height, glow, track, window, add = true, onFocusBounds)
            }
        }
    }
}

@Composable
private fun RailTopBar(state: TvHomeState, now: Long) {
    Row(
        Modifier.at(TvLayout.RAIL_TEXT_X, TvLayout.TOP)
            .width((TvLayout.STAGE_W - TvLayout.RAIL_TEXT_X - TvLayout.RAIL_RIGHT).dp).height(40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(state.store.logo.drawable), null, Modifier.size(34.dp))
        Spacer(Modifier.width(12.dp))
        TvText(stringResource(R.string.tv_home_title), style = TvTheme.brand)
        Spacer(Modifier.weight(1f))
        TvTopButtons(state)
        if (state.store.clock) {
            Spacer(Modifier.width(12.dp))
            Clock(now, state.store.dateFull)
        }
    }
}

// What the focus is on, in a line of title and a line of details; on an
// icon of the rail, the row's name and what the keys do.
@Composable
private fun RailInfo(state: TvHomeState, now: Long) {
    val (title, meta) = railInfo(state, now)
    Column(Modifier.at(TvLayout.RAIL_TEXT_X, TvLayout.RAIL_INFO_Y).width(RAIL_INFO_W.dp)) {
        TvText(
            title, style = TvTheme.railTitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.heroLive()
        )
        TvText(
            meta, Modifier.padding(top = 2.dp), style = TvTheme.railMeta, maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private const val RAIL_INFO_W = 760

@Composable
private fun railInfo(state: TvHomeState, now: Long): Pair<String, String> {
    val program = state.focusedProgram
    val app = state.focusedApp
    val railRow = state.railRow
    val current = state.rows.getOrNull(state.row)
    val top = state.focusedTopButton
    return when {
        state.onCustomize -> stringResource(R.string.tv_custom_button) to stringResource(R.string.tv_custom_button_hint)
        top != null -> stringResource(top.title) to stringResource(top.note)
        railRow != null -> rowTitle(railRow, state) to stringResource(railHint(railRow, state))
        program != null -> program.title to programDetails(program, state.appOf(program.packageName), ownerFirst = true)
        app != null -> app.label to appMeta(state, app, now)
        current != null -> stringResource(R.string.tv_add_app) to stringResource(R.string.tv_hint_open_apps)
        else -> "" to ""
    }
}

// What the keys do on a row's icon or controls.
private fun railHint(row: TvRow, state: TvHomeState): Int = when {
    state.reordering -> R.string.tv_hint_moving
    state.railControl == RailControl.REORDER -> R.string.tv_hint_reorder
    state.railControl == RailControl.REMOVE -> R.string.tv_hint_remove
    row.section == TvStore.Section.FAVOURITES -> R.string.tv_hint_open_apps
    else -> R.string.tv_hint_browse_row
}

@Composable
private fun rowTitle(row: TvRow, state: TvHomeState): String {
    val channel = row.channel
    return if (channel != null) {
        listOfNotNull(state.appOf(channel.packageName)?.label, channel.name).joinToString(" · ")
    } else {
        stringResource(row.section?.title ?: R.string.tv_rail_apps)
    }
}
