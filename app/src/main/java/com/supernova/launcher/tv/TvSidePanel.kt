package com.supernova.launcher.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

private const val DIM = 0.62f
internal const val PANEL_SLIDE_MS = 320
private const val DIM_MS = 250
private const val SHADOW_ALPHA = 0.45f
private const val FADE_BOTTOM = 28
private const val TITLE_Y = 34
private const val SUB_GAP = 34

// The full screen a panel slides over; any other screen is its own.
internal fun screenUnder(state: TvHomeState, screen: TvScreen): TvScreen = when (screen) {
    TvScreen.APPS -> if (state.rail) TvScreen.HOME else TvScreen.APPS
    TvScreen.CUSTOM, TvScreen.NOTICES -> TvScreen.HOME
    TvScreen.NOTICE_APPS -> TvScreen.SETTINGS
    TvScreen.ACCESS -> screenUnder(state, state.accessHelp.from)
    else -> screen
}

// A panel that slides in from the right over the dimmed screen, with its
// title and the line under it.
@Composable
internal fun TvSidePanel(
    open: Boolean,
    grain: Boolean,
    head: @Composable () -> Pair<String, String>,
    content: @Composable BoxScope.() -> Unit
) {
    val dim by animateFloatAsState(if (open) DIM else 0f, TvTheme.move(DIM_MS), label = "dim")
    val hidden = TvLayout.PANEL_W.toFloat()
    val slide = animateFloatAsState(if (open) 0f else hidden, TvTheme.move(PANEL_SLIDE_MS), label = "slide")
    val gone by remember { derivedStateOf { slide.value >= hidden - 1 } }
    if (!open && gone) return
    LocalTvCover.current.Panel(slide)
    Canvas(Modifier.fillMaxSize().under(LocalTvCover.current)) { drawRect(TvTheme.dim, alpha = dim) }
    Box(
        Modifier.size(TvLayout.PANEL_W.dp, TvLayout.STAGE_H.dp)
            .graphicsLayer { translationX = (TvLayout.STAGE_W - TvLayout.PANEL_W + slide.value) * density }
            .edgeShadow(SHADOW_ALPHA)
    ) {
        PanelSurface(grain)
        val (title, sub) = head()
        TvText(title, Modifier.at(TvLayout.PANEL_PAD, TITLE_Y), style = TvTheme.panelTitle)
        TvText(sub, Modifier.at(TvLayout.PANEL_PAD, TITLE_Y + SUB_GAP), style = TvTheme.screenSub)
        content()
    }
}

// The part of a panel that scrolls, under its title. The clip is the panel's
// width: a focused item's ring and halo reach past the list's own corner.
@Composable
internal fun TvPanelList(fadeTop: Int = 0, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.at(0, TvLayout.PANEL_TOP)
            .size(TvLayout.PANEL_W.dp, (TvLayout.STAGE_H - TvLayout.PANEL_TOP).dp)
            .fadeEdges(top = fadeTop, bottom = FADE_BOTTOM),
        content = content
    )
}
