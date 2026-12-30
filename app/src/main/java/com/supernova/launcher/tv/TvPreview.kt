package com.supernova.launcher.tv

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val SHAPE = RoundedCornerShape(12.dp)
private const val EDGE = 0.18f

// The home itself, small, with the apps of this TV and made-up films
// (TvSamples): the welcome's choices show as they are made.
@Composable
internal fun TvPreview(state: TvHomeState, arts: TvArts, modifier: Modifier) {
    val store = state.store
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val posters = remember { TvPosters(context, scope) { false } }
    val app = arts.rememberArt(arts.source(state))
    val plain = arts.rememberArt(TvArts.PLAIN)
    val backdrop = if (store.background == TvStore.Background.PLAIN) plain else app
    val glow = { if (store.halos) app.value?.light ?: TvTheme.accent else Color.Transparent }
    TvStage(modifier.clip(SHAPE).border(1.dp, Color.White.copy(alpha = EDGE), SHAPE)) {
        TvBackdrop(backdrop.value?.backdrop, store.grain)
        Crossfade(state.rail, label = "preview") { rail ->
            if (rail) TvRailHome(state, posters, glow) {} else TvHomeScreen(state, posters, glow) {}
        }
    }
}
