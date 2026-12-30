package com.supernova.launcher.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

// Cards open and the list follows at the same pace.
internal const val NOTICE_MOVE_MS = 240
private const val FOCUS_Y = 110
private const val LIST_PAD = 14
internal const val NOTICE_GAP = 8
private const val HEAD_H = 34
private const val CLEAR_Y = 34
private const val CLEAR_END = 30

internal const val NOTICE_CARD_W = TvLayout.PANEL_W - 2 * (TvLayout.PANEL_PAD - LIST_PAD)

// The notifications: a panel that slides in from the right. The focused one
// opens up with its whole text and its buttons, left and right between them.
@Composable
internal fun TvNoticePanel(state: TvHomeState) {
    val center = state.center
    val head = @Composable {
        stringResource(R.string.tv_notices_title) to when {
            !center.allowed -> stringResource(R.string.tv_notices_locked)
            center.count > 0 -> pluralStringResource(R.plurals.tv_notices_count, center.count, center.count)
            else -> stringResource(R.string.tv_notices_none)
        }
    }
    TvSidePanel(state.screen == TvScreen.NOTICES, state.store.grain, head) {
        when {
            !center.allowed -> TvPanelList {
                Box(Modifier.padding(horizontal = (TvLayout.PANEL_PAD - LIST_PAD).dp).padding(top = LIST_PAD.dp)) {
                    EntryRow(allowEntry, focused = true)
                }
            }
            center.notices.isEmpty() -> Empty()
            else -> Notices(center)
        }
        if (center.allowed && center.count > 0) {
            PillButton(
                stringResource(R.string.tv_notices_clear), center.index < 0,
                Modifier.align(Alignment.TopEnd).padding(top = CLEAR_Y.dp, end = CLEAR_END.dp)
            )
        }
    }
}

private val allowEntry = TvCustomEntry(
    TvLabel.Res(R.string.tv_notices_allow), TvLabel.Res(R.string.tv_notices_allow_note), null, null
) {}

@Composable
private fun BoxScope.Empty() {
    TvIcon(R.drawable.ic_tv_bell, 72.dp, TvTheme.muted.copy(alpha = 0.35f), Modifier.align(Alignment.Center))
}

@Composable
private fun Notices(center: TvNoticeCenter) {
    val notices = center.notices
    val now by rememberNow()
    val lines = notices.map { bodyLines(it) }
    val firstLasting = notices.indexOfFirst { it.lasting }
    // Where the focused card will be once every height has settled.
    var top = 0
    for (i in 0 until center.index.coerceIn(0, notices.size)) {
        top += noticeHeight(notices[i], 0, false) + NOTICE_GAP + if (i == firstLasting) HEAD_H else 0
    }
    val target = (top - FOCUS_Y).coerceAtLeast(0)
    val scroll by animateFloatAsState(-target.toFloat(), TvTheme.move(NOTICE_MOVE_MS), label = "scroll")
    TvPanelList(fadeTop = if (target > 0) LIST_PAD else 0) {
        Column(
            Modifier.wrapContentHeight(align = Alignment.Top, unbounded = true)
                .graphicsLayer { translationY = scroll * density }
                .padding(start = (TvLayout.PANEL_PAD - LIST_PAD).dp, top = LIST_PAD.dp)
        ) {
            notices.forEachIndexed { i, notice ->
                key(notice.key) {
                    if (i == firstLasting) {
                        TvText(
                            stringResource(R.string.tv_notices_lasting).uppercase(),
                            Modifier.height(HEAD_H.dp).padding(start = LIST_PAD.dp, top = 8.dp),
                            style = TvTheme.section
                        )
                    }
                    val focused = i == center.index
                    NoticeCard(notice, center.buttons(notice), if (focused) center.button else -1, lines[i], now)
                }
            }
        }
    }
}

// The apps whose notifications may pop up over the screen.
@Composable
internal fun TvNoticeAppsPanel(state: TvHomeState) {
    val apps = state.noticeApps
    val head = @Composable {
        stringResource(R.string.tv_pref_popup_apps) to stringResource(R.string.tv_popup_apps_sub)
    }
    TvSidePanel(state.screen == TvScreen.NOTICE_APPS, state.store.grain, head) { TvEntryList(apps.entries, apps.index) }
}
