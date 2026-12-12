package com.supernova.launcher.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val DIM = 0.62f
private const val SLIDE_MS = 320
private const val DIM_MS = 250
private const val SCROLL_MS = 340
private const val FADE_BOTTOM = 28
private const val SHADOW_ALPHA = 0.45f
private const val TITLE_Y = 34
private const val SEARCH_Y = 32
private const val SEARCH_END = 30

// The apps list of the rail style: a panel that slides in from the right over
// the dimmed home, TV apps as banners then phone apps as square tiles, the
// search field at its top right.
@Composable
internal fun TvAppsPanel(state: TvHomeState, glow: Color, onFocusBounds: (android.graphics.Rect) -> Unit) {
    val open = state.screen == TvScreen.APPS
    val dim by animateFloatAsState(if (open) DIM else 0f, TvTheme.move(DIM_MS), label = "dim")
    val hidden = TvLayout.PANEL_W.toFloat()
    val slide by animateFloatAsState(if (open) 0f else hidden, TvTheme.move(SLIDE_MS), label = "slide")
    if (!open && slide >= hidden - 1) return
    Box(Modifier.fillMaxSize().background(Color(0xFF050304).copy(alpha = dim)))
    Box(
        Modifier.size(TvLayout.PANEL_W.dp, TvLayout.STAGE_H.dp)
            .graphicsLayer { translationX = (TvLayout.STAGE_W - TvLayout.PANEL_W + slide) * density }
            .dropShadow(androidx.compose.ui.graphics.RectangleShape) {
                radius = 60.dp.toPx()
                offset = Offset(-30.dp.toPx(), 0f)
                color = Color.Black
                alpha = SHADOW_ALPHA
            }
            .background(TvTheme.panel)
    ) {
        val title = stringResource(if (state.picking) R.string.tv_pick_title else R.string.tv_row_all)
        val sub = if (state.picking) stringResource(R.string.tv_pick_hint) else subtitle(state)
        TvText(title, Modifier.at(TvLayout.PANEL_PAD, TITLE_Y), style = TvTheme.panelTitle)
        TvText(sub, Modifier.at(TvLayout.PANEL_PAD, TITLE_Y + PANEL_SUB_GAP), style = TvTheme.screenSub)
        SearchField(state, Modifier.align(Alignment.TopEnd).padding(top = SEARCH_Y.dp, end = SEARCH_END.dp))
        PanelGrid(state, glow, onFocusBounds)
    }
}

private const val PANEL_SUB_GAP = 34

@Composable
private fun PanelGrid(state: TvHomeState, glow: Color, onFocusBounds: (android.graphics.Rect) -> Unit) {
    val grid = state.grid
    val focus = grid.cells.getOrNull(state.gridIndex)
    val target = ((focus?.y ?: 0) - TvLayout.PANEL_FOCUS_Y).coerceAtLeast(0)
    val scroll by animateFloatAsState(-target.toFloat(), TvTheme.move(SCROLL_MS), label = "scroll")
    val height = TvLayout.STAGE_H - TvLayout.PANEL_TOP
    // The clip is the panel's width: the first column's ring and halo reach
    // past the grid's own corner.
    Box(
        Modifier.at(0, TvLayout.PANEL_TOP).size(TvLayout.PANEL_W.dp, height.dp)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen, clip = true)
            .fadeEdges(top = 0, bottom = FADE_BOTTOM)
    ) {
        Box(Modifier.graphicsLayer { translationY = (scroll + TvLayout.PANEL_GRID_TOP_PAD) * density }) {
            grid.bannerTitleY?.let {
                TvText(
                    stringResource(R.string.tv_section_tv, grid.banners).uppercase(),
                    Modifier.at(TvLayout.PANEL_PAD, it), style = TvTheme.section
                )
            }
            grid.squareTitleY?.let {
                TvText(
                    stringResource(R.string.tv_section_phone, grid.squares).uppercase(),
                    Modifier.at(TvLayout.PANEL_PAD, it), style = TvTheme.section
                )
            }
            if (grid.cells.isEmpty() && state.picking) {
                val empty = stringResource(R.string.tv_pick_empty)
                TvText(empty, Modifier.at(TvLayout.PANEL_PAD, 0), style = TvTheme.screenSub)
            }
            grid.cells.forEachIndexed { i, cell ->
                if (cell.y - target !in -height..2 * height) return@forEachIndexed
                val focused = i == state.gridIndex
                key(cell.app.packageName) {
                    TvCard(
                        cell.app, cell.w, cell.h, focused, glow,
                        Modifier.at(TvLayout.PANEL_PAD + cell.x, cell.y).reportBounds(focused, onFocusBounds)
                    )
                }
            }
        }
    }
}
