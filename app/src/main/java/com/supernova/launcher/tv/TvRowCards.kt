package com.supernova.launcher.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

private const val ROW_SLIDE_MS = 340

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

// [xs] are the cards' positions, [shift] how far the row has slid.
@Composable
internal fun RowCards(
    state: TvHomeState,
    posters: TvPosters,
    index: Int,
    row: TvRow,
    height: Int,
    glow: Color,
    widths: List<Int>,
    xs: List<Int>,
    shift: Int,
    add: Boolean,
    onFocusBounds: (android.graphics.Rect) -> Unit
) {
    val slide by animateFloatAsState(-shift.toFloat(), TvTheme.move(ROW_SLIDE_MS), label = "slide")
    Box(Modifier.graphicsLayer { translationX = slide * density }) {
        // Only the cards near the screen are composed; the margin covers a
        // slide still under way.
        widths.indices.filter { xs[it] - shift in -TvLayout.STAGE_W..2 * TvLayout.STAGE_W }.forEach { i ->
            val focused = state.row == index && state.col == i && !state.onRail
            if (row.hasPrograms) {
                val program = row.programs[i]
                key(program.key) {
                    TvProgramCard(
                        program, state.appOf(program.packageName), posters, widths[i], height, focused, glow,
                        Modifier.offset { IntOffset(xs[i].dp.roundToPx(), 0) }.reportBounds(focused, onFocusBounds)
                    )
                }
            } else {
                val app = row.apps.getOrNull(i)
                key(app?.packageName ?: "all") {
                    // A favourite being moved slides to its new place.
                    val x by animateIntAsState(xs[i], TvTheme.move(ROW_SLIDE_MS), label = "x")
                    TvCard(
                        app, widths[i], height, focused, glow,
                        Modifier.offset { IntOffset(x.dp.roundToPx(), 0) }.reportBounds(focused, onFocusBounds),
                        ringColor = if (focused && state.moving) TvTheme.accent else Color.White,
                        add = add
                    )
                }
            }
        }
    }
}
