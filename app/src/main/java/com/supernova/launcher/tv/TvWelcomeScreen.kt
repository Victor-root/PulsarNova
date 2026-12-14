package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val ENTRY_MS = 200
private const val ENTRY_GROW = 0.03f
private const val LOGO = 64
private const val TEXT_W = 340
private const val ENTRIES_X = 500
private const val ENTRIES_Y = 150
private const val DOT = 8
private const val DOTS_Y = 470

// The first start: the step's words on the left, its choices on the right.
@Composable
internal fun TvWelcomeScreen(state: TvHomeState) {
    val welcome = state.welcome
    val step = welcome.step
    Box(Modifier.size(TvLayout.STAGE_W.dp, TvLayout.STAGE_H.dp)) {
        Column(Modifier.at(TvLayout.SIDE, 110).width(TEXT_W.dp)) {
            Image(painterResource(state.store.logo.drawable), null, Modifier.size(LOGO.dp))
            Spacer(Modifier.height(24.dp))
            TvText(
                stringResource(step.title), style = TvTheme.screenTitle, maxLines = 3
            )
            TvText(
                stringResource(step.text), Modifier.padding(top = 12.dp),
                style = TvTheme.screenSub, maxLines = Int.MAX_VALUE
            )
        }
        Dots(welcome.steps.size, welcome.position, Modifier.at(TvLayout.SIDE, DOTS_Y))
        Column(Modifier.at(ENTRIES_X, ENTRIES_Y).width((TvLayout.STAGE_W - ENTRIES_X - TvLayout.SIDE).dp)) {
            welcome.entries().forEachIndexed { i, entry -> Entry(entry, i == welcome.index) }
        }
    }
}

@Composable
private fun Dots(count: Int, at: Int, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(count) { i ->
            val width by animateFloatAsState(if (i == at) 2.5f else 1f, TvTheme.move(ENTRY_MS), label = "dot")
            Box(
                Modifier.size((DOT * width).dp, DOT.dp)
                    .background(if (i == at) TvTheme.accent else TvTheme.switchOff, RoundedCornerShape(DOT.dp))
            )
        }
    }
}

@Composable
private fun Entry(entry: TvWelcomeEntry, focused: Boolean) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(ENTRY_MS), label = "entry")
    val fill by animateColorAsState(if (focused) TvTheme.focusFill else TvTheme.faint6, label = "entryFill")
    val ink by animateColorAsState(if (focused) TvTheme.focusInk else TvTheme.text, label = "entryInk")
    val noteInk by animateColorAsState(if (focused) TvTheme.focusMuted else TvTheme.muted, label = "entryNote")
    Row(
        Modifier.padding(bottom = 10.dp).fillMaxWidth()
            .graphicsLayer {
                val s = 1f + ENTRY_GROW * lift
                scaleX = s
                scaleY = s
            }
            .focusRing({ lift }, 12.dp)
            .background(fill, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            TvText(stringResource(entry.label), style = TvTheme.methodName.copy(color = ink), maxLines = 2)
            entry.note?.let {
                TvText(
                    stringResource(it), Modifier.padding(top = 4.dp),
                    style = TvTheme.methodNote.copy(color = noteInk), maxLines = Int.MAX_VALUE
                )
            }
        }
        val on = entry.on
        if (on != null) {
            Spacer(Modifier.width(12.dp))
            if (entry.radio) Radio(on, ink) else Switch(on)
        }
    }
}

@Composable
private fun Radio(on: Boolean, ink: androidx.compose.ui.graphics.Color) {
    val tick by animateFloatAsState(if (on) 1f else 0f, TvTheme.move(ENTRY_MS), label = "radio")
    Box(
        Modifier.size(24.dp)
            .background(TvTheme.good.copy(alpha = tick), CircleShape)
            .border(2.dp, if (on) TvTheme.good else ink.copy(alpha = 0.4f), CircleShape),
        contentAlignment = Alignment.Center
    ) { TvIcon(R.drawable.ic_tv_check, 14.dp, TvTheme.goodInk.copy(alpha = tick)) }
}
