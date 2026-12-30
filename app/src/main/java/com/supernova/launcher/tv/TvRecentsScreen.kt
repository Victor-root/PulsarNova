package com.supernova.launcher.tv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.supernova.launcher.R

private const val COME_MS = 340
private const val GO_MS = 240
private const val MOVE_MS = 300
private const val FOCUS_MS = 220
private const val CLOSE_MS = 220
private const val GLOW_ALPHA = 0.75f
private const val CORNER = 12
private const val NAME_ABOVE = 46
private const val NAME_ICON = 30
private const val DROP = 60
private const val FULL_SCALE = TvLayout.STAGE_W / TvRecentsLayout.CARD_W.toFloat()

// The recent apps, over whatever is on screen: the app they were called from
// shrinks into the first card, on the home's own background, and grows back
// to the whole screen on the way out.
@Composable
internal fun TvRecentsScreen(state: TvRecentsState, store: TvStore, arts: TvArts, onShown: () -> Unit) {
    if (state.phase == TvRecentsState.Phase.LOADING) return
    val open = remember { Animatable(0f) }
    LaunchedEffect(state.phase) {
        if (state.phase == TvRecentsState.Phase.SHOWN) {
            onShown()
            open.animateTo(1f, TvTheme.move(COME_MS))
        } else {
            open.animateTo(0f, TvTheme.move(GO_MS))
            state.left()
        }
    }
    val focused = state.focused
    val source = focused?.let { TvArts.Source(it.key) { TvArtMaker.of(it.app) } }
    val art = arts.rememberArt(if (store.background == TvStore.Background.PLAIN) TvArts.PLAIN else source)
    val glow = { if (store.halos) (arts[source] ?: art.value)?.light ?: TvTheme.accent else Color.Transparent }
    val now by rememberNow()
    TvStage(ground = Color.Transparent) {
        // An app's picture over the whole screen hides it: it is there at
        // once, and the app itself never shows behind its own picture.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (state.full != null) 1f else open.value }) {
            TvBackdrop(art.value?.backdrop, store.grain)
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = open.value }) {
            TvTopBar(store, stringResource(R.string.tv_recents_title), now)
        }
        RecentCards(state, open.asState(), glow)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = open.value }) {
            if (focused == null) {
                TvText(
                    stringResource(R.string.tv_recents_none), Modifier.align(Alignment.Center), style = TvTheme.heroMeta
                )
            } else {
                UnderCard(focused, state.onClose, now)
            }
        }
    }
}

// Where a card is on its way: from the focused one, in cards, and out of the
// list.
@Stable
private class CardMove(val away: () -> Float, val focus: State<Float>, val gone: State<Float>)

@Composable
private fun RecentCards(state: TvRecentsState, open: State<Float>, glow: () -> Color) {
    val at = animateFloatAsState(state.index.toFloat(), TvTheme.move(MOVE_MS), label = "at")
    state.items.forEachIndexed { index, item ->
        key(item.key) {
            // The cards after a closed one move up to its place.
            val place = animateFloatAsState(index.toFloat(), TvTheme.move(MOVE_MS), label = "place")
            val focused = index == state.index
            val lift = animateFloatAsState(
                if (focused && !state.onClose) 1f else 0f, TvTheme.move(FOCUS_MS), label = "lift"
            )
            val closing = state.closing == item.key
            val gone = animateFloatAsState(
                if (closing) 1f else 0f, TvTheme.move(CLOSE_MS), label = "gone",
                finishedListener = { if (it == 1f) state.closed(item.key) }
            )
            val move = remember { CardMove({ place.value - at.value }, lift, gone) }
            RecentCard(item, state, move, open, glow, Modifier.zIndex(if (focused) 1f else 0f))
        }
    }
}

@Composable
private fun RecentCard(
    item: TvRecent,
    state: TvRecentsState,
    move: CardMove,
    open: State<Float>,
    glow: () -> Color,
    modifier: Modifier
) {
    Box(
        modifier.size(TvRecentsLayout.CARD_W.dp, TvRecentsLayout.CARD_H.dp).graphicsLayer {
            // The ring, the halo and the name reach past the card: through a
            // layer of its own size, a fade would cut them.
            compositingStrategy = CompositingStrategy.ModulateAlpha
            val away = move.away()
            val x = TvLayout.STAGE_W / 2f + TvRecentsLayout.offset(away)
            val y = TvRecentsLayout.CARDS_Y + DROP * move.gone.value
            val small = TvRecentsLayout.scale(away)
            val whole = state.full == item.key
            val shown = if (whole) open.value else 1f
            scaleX = lerp(FULL_SCALE, small, shown)
            scaleY = scaleX
            translationX = (lerp(TvLayout.STAGE_W / 2f, x, shown) - TvRecentsLayout.CARD_W / 2f) * density
            translationY = (lerp(TvLayout.STAGE_H / 2f, y, shown) - TvRecentsLayout.CARD_H / 2f) * density
            alpha = when {
                !TvRecentsLayout.inSight(away) -> 0f
                whole -> 1f - move.gone.value
                else -> open.value * TvRecentsLayout.alpha(away) * (1f - move.gone.value)
            }
        }
    ) {
        Box(Modifier.fillMaxSize().glow(CORNER.dp, glow) { GLOW_ALPHA * move.focus.value * open.value })
        Box(Modifier.fillMaxSize().focusRing({ move.focus.value * open.value }, CORNER.dp)) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    // Square while it fills the screen.
                    shape = RoundedCornerShape((CORNER * if (state.full == item.key) open.value else 1f).dp)
                    clip = true
                }
            ) { CardFace(item.app, state) }
        }
        CardName(item.app, open)
    }
}

// The app as it was left; without a picture, its banner or its icon.
@Composable
private fun BoxScope.CardFace(app: TvApp, state: TvRecentsState) {
    val shot = state.shots[app.packageName]
    when {
        shot != null -> Image(shot, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        app.banner != null ->
            Image(app.banner, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else -> {
            Box(Modifier.fillMaxSize().background(blankFace))
            Image(
                app.icon, app.label, Modifier.align(Alignment.Center).size(84.dp).clip(RoundedCornerShape(20.dp)),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun CardName(app: TvApp, open: State<Float>) {
    Row(
        Modifier.offset(y = (-NAME_ABOVE).dp).width(TvRecentsLayout.CARD_W.dp).height(NAME_ICON.dp)
            // Once the card is near its size: its name grows with it.
            .graphicsLayer { alpha = (open.value * 2f - 1f).coerceAtLeast(0f) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            app.icon, null, Modifier.size(NAME_ICON.dp).clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.width(12.dp))
        TvText(app.label, style = TvTheme.panelName, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// When the focused app was last used, and the button that closes it.
@Composable
private fun BoxScope.UnderCard(item: TvRecent, onClose: Boolean, now: Long) {
    val top = TvRecentsLayout.CARDS_Y + TvRecentsLayout.CARD_H / 2
    Column(
        Modifier.align(Alignment.TopCenter).offset(y = (top + 20).dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val used = when {
            item.current -> stringResource(R.string.tv_recents_current)
            now - item.time < MINUTE_MS -> stringResource(R.string.tv_recents_used_now)
            else -> stringResource(R.string.tv_recents_used, ago(item.time, now))
        }
        TvText(used, style = TvTheme.railMeta)
        Spacer(Modifier.height(18.dp))
        PillButton(stringResource(R.string.tv_recents_close), onClose, Modifier)
    }
}
