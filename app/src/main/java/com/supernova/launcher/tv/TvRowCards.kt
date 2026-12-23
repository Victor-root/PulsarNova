package com.supernova.launcher.tv

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

internal const val ROW_SLIDE_MS = 340

// The cards of a row: apps (the last one, the card that opens the apps list)
// or programs, as wide as their pictures.
internal fun rowWidths(row: TvRow, tileW: Int, height: Int, add: Boolean): List<Int> =
    if (row.hasPrograms) {
        row.programs.map { TvLayout.programWidth(it, height) }
    } else {
        val last = if (row.seeAll || add) listOf(tileW) else emptyList()
        row.apps.map { if (it.banner != null) tileW else height } + last
    }

// How far a row slides left so the focused card shows, with one card still
// visible before it.
internal fun rowShift(xs: List<Int>, startX: Int, focusedCol: Int): Int =
    if (focusedCol >= 1) xs[(focusedCol - 1).coerceAtMost(xs.lastIndex)] - startX else 0

// All of the screen's width.
internal val ROW_WINDOW = Rect(0f, 0f, TvLayout.STAGE_W.toFloat(), TvLayout.STAGE_H.toFloat())

// Where a row's cards are: how wide each is, how far along the row, how far
// the row is to slide and how far it has, on its way there, and whether the
// row is on the screen.
@Immutable
internal data class RowTrack(
    val widths: List<Int>,
    val xs: List<Int>,
    val shift: Int,
    val slide: State<Float>,
    val inSight: Boolean
)

@Composable
internal fun RowCards(
    state: TvHomeState,
    posters: TvPosters,
    index: Int,
    row: TvRow,
    height: Int,
    glow: () -> Color,
    track: RowTrack,
    window: Rect,
    add: Boolean,
    onFocusBounds: (android.graphics.Rect) -> Unit
) {
    // The card with the focus, so a move elsewhere leaves this row alone.
    val focus by remember(index) {
        derivedStateOf { if (state.row == index && !state.onRail) state.col else -1 }
    }
    val (widths, xs) = track
    // The cards near the screen; the margin covers a slide still under way.
    val near = widths.indices.filter { near(xs[it] - track.shift, TvLayout.STAGE_W, reach = 1) }
    val ready = rememberReady(near) { track.inSight && near(xs[it] - track.shift, TvLayout.STAGE_W) }
    Box(Modifier.graphicsLayer { translationX = track.slide.value * density }) {
        ready.forEach { i ->
            val focused = focus == i
            val seen = Modifier.within(cardExtent(xs[i], 0, widths[i], height)) {
                 window.translate(-track.slide.value, 0f)
            }
            if (row.hasPrograms) {
                val program = row.programs[i]
                key(program.key) {
                    TvProgramCard(
                        program, state.appOf(program.packageName), posters, widths[i], height, focused, glow,
                        onFocusBounds,
                        seen.offset { IntOffset(xs[i].dp.roundToPx(), 0) }
                    )
                }
            } else {
                val app = row.apps.getOrNull(i)
                key(app?.packageName ?: "all") {
                    // A favourite being moved slides to its new place.
                    val x by animateIntAsState(xs[i], TvTheme.move(ROW_SLIDE_MS), label = "x")
                    TvCard(
                        app, widths[i], height, focused, glow, onFocusBounds,
                        seen.offset { IntOffset(x.dp.roundToPx(), 0) },
                        ringColor = if (focused && state.moving) TvTheme.accent else Color.White,
                        add = add
                    )
                }
            }
        }
    }
}
