package com.supernova.launcher.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val SCROLL_MS = 340
private const val SEARCH_Y = 32
private const val SEARCH_END = 30

// The apps list of the rail style: a panel that slides in from the right over
// the dimmed home, TV apps as banners then phone apps as square tiles, the
// search field at its top right.
@Composable
internal fun TvAppsPanel(state: TvHomeState, glow: () -> Color, onFocusBounds: (android.graphics.Rect) -> Unit) {
    val head = @Composable {
        if (state.picking) stringResource(R.string.tv_pick_title) to stringResource(R.string.tv_pick_hint)
        else stringResource(R.string.tv_row_all) to subtitle(state)
    }
    TvSidePanel(state.screen == TvScreen.APPS, state.store.grain, head) {
        SearchField(state, Modifier.align(Alignment.TopEnd).padding(top = SEARCH_Y.dp, end = SEARCH_END.dp))
        PanelGrid(state, glow, onFocusBounds)
    }
}

@Composable
private fun PanelGrid(state: TvHomeState, glow: () -> Color, onFocusBounds: (android.graphics.Rect) -> Unit) {
    val grid = state.grid
    val focus = grid.cells.getOrNull(state.gridIndex)
    val target = ((focus?.y ?: 0) - TvLayout.PANEL_FOCUS_Y).coerceAtLeast(0)
    val scroll = animateFloatAsState(-target.toFloat(), TvTheme.move(SCROLL_MS), label = "scroll")
    val height = TvLayout.STAGE_H - TvLayout.PANEL_TOP
    val near = grid.cells.indices.filter { near(grid.cells[it].y - target, height, reach = 1) }
    val ready = rememberReady(near, after = PANEL_SLIDE_MS) { near(grid.cells[it].y - target, height) }
    val window = {
        Rect(0f, 0f, TvLayout.PANEL_W.toFloat(), height.toFloat())
            .translate(0f, -scroll.value - TvLayout.PANEL_GRID_TOP_PAD)
    }
    TvPanelList {
        Box(Modifier.graphicsLayer { translationY = (scroll.value + TvLayout.PANEL_GRID_TOP_PAD) * density }) {
            grid.bannerTitleY?.let {
                TvText(
                    stringResource(R.string.tv_section_tv, grid.banners).uppercase(),
                    Modifier.within(headExtent(it), window).at(TvLayout.PANEL_PAD, it), style = TvTheme.section
                )
            }
            grid.squareTitleY?.let {
                TvText(
                    stringResource(R.string.tv_section_phone, grid.squares).uppercase(),
                    Modifier.within(headExtent(it), window).at(TvLayout.PANEL_PAD, it), style = TvTheme.section
                )
            }
            if (grid.cells.isEmpty() && state.picking) {
                val empty = stringResource(R.string.tv_pick_empty)
                TvText(empty, Modifier.at(TvLayout.PANEL_PAD, 0), style = TvTheme.screenSub)
            }
            ready.forEach { i ->
                val cell = grid.cells[i]
                val focused = i == state.gridIndex
                key(cell.app.packageName) {
                    TvCard(
                        cell.app, cell.w, cell.h, focused, glow, onFocusBounds,
                        Modifier.within(cell.extent, window).at(TvLayout.PANEL_PAD + cell.x, cell.y)
                    )
                }
            }
        }
    }
}
