package com.supernova.launcher.tv

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

internal const val SCREEN_FADE_MS = 300

// The screen shown. The rail style keeps its home under the apps list,
// which slides over it.
@Composable
internal fun TvShownScreen(
    state: TvHomeState,
    posters: TvPosters,
    glow: () -> Color,
    onFocusBounds: (android.graphics.Rect) -> Unit,
    preview: @Composable (Modifier) -> Unit
) {
    Crossfade(screenUnder(state, state.screen), animationSpec = tween(SCREEN_FADE_MS), label = "screen") { screen ->
        when (screen) {
            TvScreen.HOME ->
                if (state.rail) TvRailHome(state, posters, glow, onFocusBounds)
                else TvHomeScreen(state, posters, glow, onFocusBounds)
            TvScreen.APPS -> TvAppsScreen(state, glow, onFocusBounds)
            TvScreen.SETTINGS -> TvSettingsScreen(state)
            TvScreen.SETUP -> TvSetupScreen(state.setupPlace, state.setup)
            TvScreen.WELCOME -> TvWelcomeScreen(state, preview)
            TvScreen.CUSTOM, TvScreen.NOTICES, TvScreen.NOTICE_APPS, TvScreen.ACCESS -> Unit
        }
    }
}

@Composable
internal fun TvPanels(state: TvHomeState, glow: () -> Color, onFocusBounds: (android.graphics.Rect) -> Unit) {
    if (state.rail) TvAppsPanel(state, glow, onFocusBounds)
    TvCustomPanel(state)
    TvNoticePanel(state)
    TvNoticeAppsPanel(state)
    TvAccessPanel(state)
}
