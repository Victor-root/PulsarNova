package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val METHOD_MS = 200
private const val METHOD_GROW = 0.03f
private const val STEP_MS = 300

// Making PulsarNova the TV's home: the ways to do it on the left, the steps
// of the selected one on the right, ticked as they happen.
@Composable
internal fun TvSetupScreen(state: TvHomeState, setup: TvSetup) {
    Box(Modifier.size(TvLayout.STAGE_W.dp, TvLayout.STAGE_H.dp)) {
        TvText(stringResource(R.string.tv_setup_title), Modifier.at(TvLayout.SIDE, 34), style = TvTheme.screenTitle)
        Status(setup.held, Modifier.at(TvLayout.SIDE, 78))
        Column(Modifier.at(TvLayout.SIDE, METHODS_Y).width(420.dp)) {
            TvSetup.Method.entries.forEachIndexed { i, method ->
                MethodCard(method, i == state.setupIndex)
            }
        }
        val method = TvSetup.Method.entries[state.setupIndex]
        Column(
            Modifier.at(STEPS_X, METHODS_Y).width((TvLayout.STAGE_W - STEPS_X - TvLayout.SIDE).dp)
                .background(TvTheme.faint, RoundedCornerShape(14.dp))
                .padding(horizontal = 22.dp, vertical = 20.dp)
        ) {
            TvText(stringResource(method.title), Modifier.padding(bottom = 14.dp), style = TvTheme.stepsTitle)
            val done = setup.stepsDone(method)
            method.steps.forEachIndexed { i, step ->
                Step(stringResource(step), i < done)
            }
            if (method == TvSetup.Method.COMPUTER) {
                TvText(
                    TvSetup.command(LocalContext.current.packageName),
                    Modifier.padding(top = 10.dp).fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    style = TvTheme.command, maxLines = Int.MAX_VALUE
                )
            }
            setup.error?.takeIf { setup.errorMethod == method }?.let {
                TvText(it, Modifier.padding(top = 10.dp), style = TvTheme.step.copy(color = TvTheme.accent), maxLines = Int.MAX_VALUE)
            }
        }
    }
}

private const val METHODS_Y = 130
private const val STEPS_X = 520

@Composable
private fun Status(held: Boolean, modifier: Modifier) {
    val ink by animateColorAsState(if (held) TvTheme.good else TvTheme.warn, TvTheme.move(STEP_MS), label = "status")
    Row(
        modifier.background(ink.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TvIcon(if (held) R.drawable.ic_tv_check else R.drawable.ic_tv_info, 16.dp, ink)
        TvText(
            stringResource(if (held) R.string.tv_setup_done else R.string.tv_setup_not_yet),
            style = TvTheme.status.copy(color = ink)
        )
    }
}

@Composable
private fun MethodCard(method: TvSetup.Method, focused: Boolean) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(METHOD_MS), label = "method")
    val fill by animateColorAsState(if (focused) TvTheme.focusFill else TvTheme.faint6, label = "methodFill")
    val ink by animateColorAsState(if (focused) TvTheme.focusInk else TvTheme.text, label = "methodInk")
    val noteInk by animateColorAsState(if (focused) TvTheme.focusMuted else TvTheme.muted, label = "methodNote")
    Column(
        Modifier.padding(bottom = 10.dp).fillMaxWidth()
            .graphicsLayer {
                val s = 1f + METHOD_GROW * lift
                scaleX = s
                scaleY = s
            }
            .focusRing({ lift }, 12.dp)
            .background(fill, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TvText(stringResource(method.title), style = TvTheme.methodName.copy(color = ink))
            if (method.recommended) {
                Spacer(Modifier.width(10.dp))
                TvText(
                    stringResource(R.string.tv_recommended).uppercase(),
                    Modifier.background(TvTheme.accent, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                    style = TvTheme.badge
                )
            }
        }
        TvText(
            stringResource(method.note), Modifier.padding(top = 4.dp),
            style = TvTheme.methodNote.copy(color = noteInk), maxLines = Int.MAX_VALUE
        )
    }
}

@Composable
private fun Step(text: String, done: Boolean) {
    val tick by animateFloatAsState(if (done) 1f else 0f, TvTheme.move(STEP_MS), label = "step")
    Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(24.dp)
                .background(TvTheme.good.copy(alpha = tick), CircleShape)
                .border(2.dp, if (done) TvTheme.good else TvTheme.switchOff, CircleShape),
            contentAlignment = Alignment.Center
        ) { TvIcon(R.drawable.ic_tv_check, 14.dp, TvTheme.goodInk.copy(alpha = tick)) }
        Spacer(Modifier.width(12.dp))
        TvText(text, style = TvTheme.step.copy(color = if (done) TvTheme.text else TvTheme.muted), maxLines = Int.MAX_VALUE)
    }
}
