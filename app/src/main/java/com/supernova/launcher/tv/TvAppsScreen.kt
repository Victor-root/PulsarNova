package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val GRID_SCROLL_MS = 340
private const val GRID_FADE = 28
private const val SEARCH_MS = 200
private const val SEARCH_GROW = 0.05f

// Every app, TV ones as banners and phone ones as square tiles, with the
// search field at the top right.
@Composable
internal fun TvAppsScreen(state: TvHomeState, glow: Color, onFocusBounds: (android.graphics.Rect) -> Unit) {
    val grid = state.grid
    Box(Modifier.size(TvLayout.STAGE_W.dp, TvLayout.STAGE_H.dp)) {
        TvText(stringResource(R.string.tv_row_all), Modifier.at(TvLayout.SIDE, 34), style = TvTheme.screenTitle)
        TvText(subtitle(state), Modifier.at(TvLayout.SIDE, 68), style = TvTheme.screenSub)
        SearchField(state, Modifier.align(Alignment.TopEnd).padding(top = 32.dp, end = TvLayout.SIDE.dp))
        val focus = grid.cells.getOrNull(state.gridIndex)
        val target = ((focus?.y ?: 0) - TvLayout.GRID_FOCUS_Y).coerceAtLeast(0)
        val scroll by animateFloatAsState(-target.toFloat(), TvTheme.move(GRID_SCROLL_MS), label = "scroll")
        val height = TvLayout.STAGE_H - TvLayout.GRID_TOP
        Box(
            Modifier.at(0, TvLayout.GRID_TOP).size(TvLayout.STAGE_W.dp, height.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen, clip = true)
                .fadeEdges(top = 0, bottom = GRID_FADE)
        ) {
            Box(Modifier.graphicsLayer { translationY = scroll * density }) {
                grid.bannerTitleY?.let {
                    TvText(
                        stringResource(R.string.tv_section_tv, grid.banners).uppercase(),
                        Modifier.at(TvLayout.SIDE, it), style = TvTheme.section
                    )
                }
                grid.squareTitleY?.let {
                    TvText(
                        stringResource(R.string.tv_section_phone, grid.squares).uppercase(),
                        Modifier.at(TvLayout.SIDE, it), style = TvTheme.section
                    )
                }
                grid.cells.forEachIndexed { i, cell ->
                    if (cell.y - target !in -height..2 * height) return@forEachIndexed
                    val focused = i == state.gridIndex
                    key(cell.app.packageName) {
                        TvCard(
                            cell.app, cell.w, cell.h, focused, glow,
                            Modifier.at(cell.x, cell.y).then(
                                if (focused) Modifier.onGloballyPositioned { onFocusBounds(it.boundsInWindow().toRect()) }
                                else Modifier
                            )
                        )
                    }
                }
            }
            if (grid.cells.isEmpty() && state.query.isNotBlank()) {
                TvText(
                    stringResource(R.string.tv_no_match, state.query.trim()),
                    Modifier.at(TvLayout.SIDE, 0), style = TvTheme.screenSub
                )
            }
        }
    }
}

@Composable
private fun subtitle(state: TvHomeState): String {
    if (state.query.isNotBlank()) {
        val found = state.grid.cells.size
        return pluralStringResource(R.plurals.tv_results, found, found)
    }
    val shown = pluralStringResource(R.plurals.tv_apps_count, state.visibleCount, state.visibleCount)
    val hidden = state.hiddenCount
    return if (hidden == 0) shown
    else shown + " · " + pluralStringResource(R.plurals.tv_hidden_count, hidden, hidden)
}

// Masks the content so it fades out over [bottom] dp at the bottom (and
// [top] dp at the top). Needs an offscreen layer underneath.
internal fun Modifier.fadeEdges(top: Int, bottom: Int): Modifier = drawWithContent {
    drawContent()
    val h = size.height
    val topStop = top.dp.toPx() / h
    val bottomStop = 1f - bottom.dp.toPx() / h
    drawRect(
        Brush.verticalGradient(
            0f to (if (top > 0) Color.Transparent else Color.Black),
            topStop to Color.Black,
            bottomStop to Color.Black,
            1f to Color.Transparent
        ),
        blendMode = BlendMode.DstIn
    )
}

@Composable
private fun SearchField(state: TvHomeState, modifier: Modifier) {
    val focused = state.gridIndex < 0 || state.typing
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(SEARCH_MS), label = "search")
    val fill by animateColorAsState(if (focused) Color.White else TvTheme.faint8, label = "searchFill")
    val ink by animateColorAsState(if (focused) Color(0xFF111111) else TvTheme.muted, label = "searchInk")
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(state.typing) {
        if (state.typing) {
            requester.requestFocus()
            keyboard?.show()
        } else {
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    Row(
        modifier
            .height(40.dp)
            .widthIn(min = 230.dp)
            .graphicsLayer {
                val s = 1f + SEARCH_GROW * lift
                scaleX = s
                scaleY = s
            }
            .background(fill, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TvIcon(R.drawable.ic_tv_search, 24.dp, ink)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.width(SEARCH_TEXT_W.dp)) {
            if (state.query.isEmpty()) {
                TvText(
                    stringResource(R.string.tv_search_hint), style = TvTheme.search.copy(color = ink),
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = state.query,
                onValueChange = { state.query = it },
                singleLine = true,
                textStyle = TvTheme.search.copy(color = ink),
                cursorBrush = SolidColor(TvTheme.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { state.stopTyping(toGrid = true) }),
                modifier = Modifier.fillMaxWidth().focusRequester(requester)
            )
        }
    }
}

private const val SEARCH_TEXT_W = 164
