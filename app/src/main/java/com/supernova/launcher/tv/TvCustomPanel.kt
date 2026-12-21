package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val SCROLL_MS = 300
private const val ROW_H = 56
private const val ROW_GAP = 6
private const val FOCUS_Y = 130
private const val ROW_MS = 200
private const val ROW_GROW = 0.02f
private const val LIST_PAD = 14

// The rows of the home, to add and remove: a panel that slides in over the
// dimmed home with the "up next" row and each app that publishes rows; an
// app opens its own rows, each with a switch.
@Composable
internal fun TvCustomPanel(state: TvHomeState) {
    val custom = state.custom
    val app = custom.app?.let(state::appOf)
    val head = @Composable {
        (app?.label ?: stringResource(R.string.tv_pref_rows)) to
            stringResource(if (app != null) R.string.tv_custom_app_sub else R.string.tv_custom_sub)
    }
    TvSidePanel(state.screen == TvScreen.CUSTOM, state.store.grain, head) {
        val entries = custom.entries()
        val none = entries.size == 1 && state.channelsAllowed && custom.app == null
        TvEntryList(entries, custom.index, if (none) R.string.tv_custom_none else null)
    }
}

// A panel's list of entries, the focused one kept in sight; [footnote] under
// the last.
@Composable
internal fun TvEntryList(entries: List<TvCustomEntry>, focused: Int, footnote: Int? = null) {
    val index = focused.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
    val target = (index * (ROW_H + ROW_GAP) - FOCUS_Y).coerceAtLeast(0)
    val scroll by animateFloatAsState(-target.toFloat(), TvTheme.move(SCROLL_MS), label = "scroll")
    TvPanelList {
        Column(
            Modifier.wrapContentHeight(align = Alignment.Top, unbounded = true)
                .graphicsLayer { translationY = scroll * density }
                .padding(horizontal = (TvLayout.PANEL_PAD - LIST_PAD).dp).padding(top = LIST_PAD.dp)
        ) {
            entries.forEachIndexed { i, entry -> EntryRow(entry, i == index) }
            footnote?.let {
                TvText(
                    stringResource(it), Modifier.padding(start = LIST_PAD.dp, top = 12.dp),
                    style = TvTheme.screenSub
                )
            }
        }
    }
}

private fun iconShape(icon: TvEntryIcon) = if (icon.adaptive) CircleShape else RoundedCornerShape(8.dp)

@Composable
internal fun EntryRow(entry: TvCustomEntry, focused: Boolean) {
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
                it.image, null, Modifier.size(36.dp).clip(iconShape(it)),
                contentScale = if (it.adaptive) ContentScale.Crop else ContentScale.Fit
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
