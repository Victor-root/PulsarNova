package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val DIM = 0.62f
private const val SLIDE_MS = 320
private const val DIM_MS = 250
private const val SCROLL_MS = 300
private const val FADE_BOTTOM = 28
private const val ROW_H = 56
private const val ROW_GAP = 6
private const val FOCUS_Y = 130
private const val ROW_MS = 200
private const val ROW_GROW = 0.02f
private const val TITLE_Y = 34
private const val LIST_PAD = 14

// The rows of the home, to add and remove: a panel that slides in over the
// dimmed home with the "up next" row and each app that publishes rows; an
// app opens its own rows, each with a switch.
@Composable
internal fun TvCustomPanel(state: TvHomeState) {
    val open = state.screen == TvScreen.CUSTOM
    val dim by animateFloatAsState(if (open) DIM else 0f, TvTheme.move(DIM_MS), label = "dim")
    val hidden = TvLayout.PANEL_W.toFloat()
    val slide by animateFloatAsState(if (open) 0f else hidden, TvTheme.move(SLIDE_MS), label = "slide")
    if (!open && slide >= hidden - 1) return
    Box(Modifier.fillMaxSize().background(Color(0xFF050304).copy(alpha = dim)))
    Box(
        Modifier.size(TvLayout.PANEL_W.dp, TvLayout.STAGE_H.dp)
            .graphicsLayer { translationX = (TvLayout.STAGE_W - TvLayout.PANEL_W + slide) * density }
            .dropShadow(RectangleShape) {
                radius = 60.dp.toPx()
                offset = Offset(-30.dp.toPx(), 0f)
                color = Color.Black
                alpha = 0.45f
            }
            .background(TvTheme.panel)
    ) {
        val app = state.custom.app?.let(state::appOf)
        val title = app?.label ?: stringResource(R.string.tv_pref_rows)
        val sub = stringResource(if (app != null) R.string.tv_custom_app_sub else R.string.tv_custom_sub)
        TvText(title, Modifier.at(TvLayout.PANEL_PAD, TITLE_Y), style = TvTheme.panelTitle)
        TvText(sub, Modifier.at(TvLayout.PANEL_PAD, TITLE_Y + 34), style = TvTheme.screenSub)
        Entries(state)
    }
}

@Composable
private fun Entries(state: TvHomeState) {
    val entries = state.custom.entries()
    val index = state.custom.index.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
    val target = (index * (ROW_H + ROW_GAP) - FOCUS_Y).coerceAtLeast(0)
    val scroll by animateFloatAsState(-target.toFloat(), TvTheme.move(SCROLL_MS), label = "scroll")
    val height = TvLayout.STAGE_H - TvLayout.PANEL_TOP
    Box(
        Modifier.at(0, TvLayout.PANEL_TOP).size(TvLayout.PANEL_W.dp, height.dp)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen, clip = true)
            .fadeEdges(top = 0, bottom = FADE_BOTTOM)
    ) {
        Column(
            Modifier.graphicsLayer { translationY = scroll * density }
                .padding(horizontal = (TvLayout.PANEL_PAD - LIST_PAD).dp).padding(top = LIST_PAD.dp)
        ) {
            entries.forEachIndexed { i, entry -> EntryRow(entry, i == index) }
            if (entries.size == 1 && state.channelsAllowed && state.custom.app == null) {
                TvText(
                    stringResource(R.string.tv_custom_none), Modifier.padding(start = LIST_PAD.dp, top = 12.dp),
                    style = TvTheme.screenSub
                )
            }
        }
    }
}

private fun iconShape(app: TvApp) = if (app.adaptiveIcon) CircleShape else RoundedCornerShape(8.dp)

@Composable
private fun EntryRow(entry: TvCustomEntry, focused: Boolean) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(ROW_MS), label = "entry")
    val fill by animateColorAsState(if (focused) TvTheme.focusFill else TvTheme.faint, label = "entryFill")
    val ink by animateColorAsState(if (focused) TvTheme.focusInk else TvTheme.text, label = "entryInk")
    val noteInk by animateColorAsState(if (focused) TvTheme.focusMuted else TvTheme.muted, label = "entryNote")
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.padding(bottom = ROW_GAP.dp).fillMaxWidth().height(ROW_H.dp)
            .graphicsLayer {
                val s = 1f + ROW_GROW * lift
                scaleX = s
                scaleY = s
            }
            .focusRing({ lift }, 14.dp)
            .background(fill, shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        entry.icon?.let {
            Image(
                it.icon, null, Modifier.size(36.dp).clip(iconShape(it)),
                contentScale = if (it.adaptiveIcon) ContentScale.Crop else ContentScale.Fit
            )
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            TvText(entry.label.text(), style = TvTheme.prefName.copy(color = ink))
            entry.note?.let { TvText(it.text(), style = TvTheme.prefNote.copy(color = noteInk)) }
        }
        val on = entry.on
        if (on != null) {
            Switch(on)
        } else {
            TvIcon(R.drawable.ic_tv_chevron_right, 20.dp, ink)
        }
    }
}
