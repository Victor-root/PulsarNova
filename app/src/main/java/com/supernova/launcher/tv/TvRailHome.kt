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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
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
private const val CLIP_ABOVE = 100
private const val CLIP_BELOW = 140

// The rail style of the TV home, an Android 8 style rail with PulsarNova's
// look: a row of cards for each source, an icon in the rail on its left
// that names it, and what is focused described above. The apps list slides
// over it (TvAppsPanel).
@Composable
internal fun TvRailHome(
    state: TvHomeState,
    posters: TvPosters,
    glow: Color,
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
    val scroll by animateFloatAsState(-shift.toFloat(), TvTheme.move(SLIDE_MS), label = "scroll")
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
                .size(TvLayout.STAGE_W.dp, (TvLayout.STAGE_H - TvLayout.RAIL_VIEW_TOP).dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen, clip = true)
                .fadeEdges(top = if (state.row >= 1) FADE_TOP else 0, bottom = FADE_BOTTOM)
        ) {
            Box(Modifier.graphicsLayer { translationY = scroll * density; translationX = aside * density }) {
                rows.forEachIndexed { index, row ->
                    val y = tops[index] - TvLayout.RAIL_VIEW_TOP
                    // Rows far off the stage are left out.
                    if (tops[index] - shift !in -TvLayout.STAGE_H..2 * TvLayout.STAGE_H) return@forEachIndexed
                    key(row.key) {
                        val alpha = rowAlpha(index, focused)
                        RailRow(state, posters, index, row, y, tileW, heights[index], alpha, glow, onFocusBounds)
                    }
                }
                if (custom) {
                    val index = rows.size
                    CustomizeButton(
                        state.onCustomize,
                        Modifier.at(TvLayout.RAIL_CARDS_X, tops[index] - TvLayout.RAIL_VIEW_TOP)
                            .graphicsLayer { alpha = rowAlpha(index, focused) }
                    )
                }
            }
        }
    }
}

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
    glow: Color,
    onFocusBounds: (android.graphics.Rect) -> Unit
) {
    val dim by animateFloatAsState(alpha, TvTheme.move(FADE_MS), label = "dim")
    val widths = remember(row, tileW, height) { rowWidths(row, tileW, height, add = true) }
    val xs = remember(widths) { widths.runningFold(TvLayout.RAIL_CARDS_X) { x, w -> x + w + TvLayout.GAP } }
    val shift = rowShift(xs, TvLayout.RAIL_CARDS_X, state.rowCol(index))
    val slide by animateFloatAsState(-shift.toFloat(), TvTheme.move(ROW_SLIDE_MS), label = "slide")
    // Cards go under the rail's clip as long as the row is slid, also on its
    // way back.
    val slid = slide < -SLID
    val left = if (slid) TvLayout.RAIL_CLIP_X else 0
    Box(Modifier.graphicsLayer { this.alpha = dim; compositingStrategy = CompositingStrategy.ModulateAlpha }) {
        RailItem(state, row, index, y, height)
        // Nothing cuts the halo and the ring of the cards: before the row has
        // slid there is no clip, after it the clip reaches far past the row
        // above and below, and its left edge fades under the rail.
        Box(
            Modifier.at(left, y - CLIP_ABOVE)
                .size((TvLayout.STAGE_W - left).dp, (height + CLIP_ABOVE + CLIP_BELOW).dp)
                .then(if (slid) Modifier.fadeLeft(CLIP_FADE).clipToBounds() else Modifier)
        ) {
            Box(Modifier.at(-left, CLIP_ABOVE)) {
                RowCards(state, posters, index, row, height, glow, widths, xs, shift, slide, add = true, onFocusBounds)
            }
        }
    }
}

// Masks the content so it fades in over [width] dp from its left edge.
private fun Modifier.fadeLeft(width: Int): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val stop = width.dp.toPx() / size.width
        drawRect(
            Brush.horizontalGradient(0f to Color.Transparent, stop to Color.Black, 1f to Color.Black),
            blendMode = BlendMode.DstIn
        )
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
        TvRoundButton(
            R.drawable.ic_tv_search, state.row < 0 && state.topButton == 0, stringResource(R.string.tv_search_hint)
        )
        Spacer(Modifier.width(10.dp))
        TvRoundButton(
            R.drawable.ic_tv_tune, state.row < 0 && state.topButton == 1, stringResource(R.string.tv_settings_title)
        )
        Spacer(Modifier.width(10.dp))
        TvRoundButton(
            R.drawable.ic_tv_settings, state.row < 0 && state.topButton == 2,
            stringResource(R.string.tv_action_android_settings)
        )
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
    return when {
        state.onCustomize -> stringResource(R.string.tv_custom_button) to stringResource(R.string.tv_custom_button_hint)
        state.row < 0 -> when (state.topButton) {
            0 -> stringResource(R.string.tv_search_title) to stringResource(R.string.tv_search_note)
            1 -> stringResource(R.string.tv_settings_title) to stringResource(R.string.tv_settings_note)
            else ->
                stringResource(R.string.tv_action_android_settings) to stringResource(R.string.tv_android_settings_note)
        }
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
