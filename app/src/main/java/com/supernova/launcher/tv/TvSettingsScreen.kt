package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val LIST_SCROLL_MS = 300
private const val ROW_MS = 200
private const val ROW_GROW = 0.02f
private const val HEAD_H = 40
private const val ROW_H = 52
private const val ROW_GAP = 4
private const val FOCUS_Y = 150
private const val CHEVRON_ALPHA = 0.7f
private const val SWITCH_MS = 200

// The home's settings: one list, up and down to move, left and right to
// change a value.
@Composable
internal fun TvSettingsScreen(state: TvHomeState) {
    val rows = TvSettings.rows(state)
    // A row can go away under the focus (the one bringing the TV's home back).
    val last = TvSettings.focusable(rows).lastIndex
    if (state.settingsIndex > last) SideEffect { state.settingsIndex = last }
    // Each row with its index among the focusable ones (-1 for a heading)
    // and its top.
    val placed = ArrayList<Triple<TvPref, Int, Int>>(rows.size)
    var focusY = 0
    var y = 0
    var index = 0
    for (row in rows) {
        if (row is TvPref.Head) {
            placed += Triple(row, -1, y)
            y += HEAD_H
        } else {
            if (index == state.settingsIndex) focusY = y
            placed += Triple(row, index++, y)
            y += ROW_H + ROW_GAP
        }
    }
    val target = (focusY - FOCUS_Y).coerceAtLeast(0)
    val scroll by animateFloatAsState(-target.toFloat(), TvTheme.move(LIST_SCROLL_MS), label = "prefs")
    val height = TvLayout.STAGE_H - LIST_Y - LIST_BOTTOM
    val ready = rememberReady(placed.indices.toList(), after = SCREEN_FADE_MS) {
        near(placed[it].third - target + ROW_H, height + ROW_H)
    }
    Box(Modifier.size(TvLayout.STAGE_W.dp, TvLayout.STAGE_H.dp)) {
        TvText(stringResource(R.string.tv_settings_title), Modifier.at(TvLayout.SIDE, 34), style = TvTheme.screenTitle)
        TvText(stringResource(R.string.tv_settings_sub), Modifier.at(TvLayout.SIDE, 68), style = TvTheme.screenSub)
        Box(
            Modifier.at(LIST_X, LIST_Y)
                .size((TvLayout.STAGE_W - 2 * LIST_X).dp, height.dp)
                .fadeEdges(top = FADE_TOP, bottom = FADE_BOTTOM)
                .padding(horizontal = LIST_PAD.dp)
        ) {
            Box(Modifier.fillMaxWidth().graphicsLayer { translationY = scroll * density }) {
                ready.forEach {
                    val (row, i, top) = placed[it]
                    Box(Modifier.offset(y = top.dp)) {
                        if (row is TvPref.Row) PrefRow(row, i == state.settingsIndex)
                        else Head((row as TvPref.Head).title)
                    }
                }
            }
        }
    }
}

// The list sits 40 dp from the sides with 18 dp of room for the focused
// row's growth, so the rows line up with the title at 58 dp.
private const val LIST_X = 40
private const val LIST_Y = 104
private const val LIST_BOTTOM = 14
private const val LIST_PAD = 18
private const val FADE_TOP = 14
private const val FADE_BOTTOM = 22

@Composable
private fun Head(title: Int) {
    TvText(
        stringResource(title).uppercase(),
        Modifier.height(HEAD_H.dp).padding(start = 2.dp, top = 10.dp),
        style = TvTheme.prefHead
    )
}

@Composable
private fun PrefRow(row: TvPref.Row, focused: Boolean) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(ROW_MS), label = "pref")
    val fill by animateColorAsState(if (focused) TvTheme.focusFill else TvTheme.faint, label = "prefFill")
    val ink by animateColorAsState(if (focused) TvTheme.focusInk else TvTheme.text, label = "prefInk")
    val noteInk by animateColorAsState(if (focused) TvTheme.focusMuted else TvTheme.muted, label = "prefNote")
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().height(ROW_H.dp)
            .graphicsLayer {
                val s = 1f + ROW_GROW * lift
                scaleX = s
                scaleY = s
            }
            .focusRing({ lift }, 14.dp)
            .background(fill, shape)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            TvText(row.name.text(), style = TvTheme.prefName.copy(color = ink))
            row.note?.let { TvText(it.text(), style = TvTheme.prefNote.copy(color = noteInk)) }
        }
        when (row) {
            is TvPref.Choice -> Row(verticalAlignment = Alignment.CenterVertically) {
                TvIcon(R.drawable.ic_tv_chevron_left, 20.dp, ink.copy(alpha = CHEVRON_ALPHA * lift))
                Spacer(Modifier.width(12.dp))
                TvText(row.values[row.index].text(), style = TvTheme.prefValue.copy(color = ink))
                Spacer(Modifier.width(12.dp))
                TvIcon(R.drawable.ic_tv_chevron_right, 20.dp, ink.copy(alpha = CHEVRON_ALPHA * lift))
            }
            is TvPref.Toggle -> Switch(row.on)
            is TvPref.Count -> TvText(row.count.toString(), style = TvTheme.prefValue.copy(color = ink))
            is TvPref.Link -> TvIcon(R.drawable.ic_tv_chevron_right, 20.dp, ink.copy(alpha = CHEVRON_ALPHA * lift))
        }
    }
}

// On: the logo's red gradient, the knob to the right.
@Composable
internal fun Switch(on: Boolean) {
    val knob by animateFloatAsState(if (on) 1f else 0f, TvTheme.move(SWITCH_MS), label = "knob")
    Box(
        Modifier.size(46.dp, 26.dp)
            .background(TvTheme.switchOff, RoundedCornerShape(13.dp))
            .drawWithContent {
                drawRoundRect(
                    Brush.linearGradient(listOf(TvTheme.logoStart, TvTheme.logoEnd)),
                    alpha = knob,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(13.dp.toPx())
                )
                drawContent()
            }
    ) {
        Box(
            Modifier.padding(3.dp).offset { IntOffset((20 * knob).dp.roundToPx(), 0) }.size(20.dp)
                .background(Color.White, RoundedCornerShape(10.dp))
        )
    }
}
