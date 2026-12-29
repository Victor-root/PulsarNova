package com.supernova.launcher.tv

import android.text.format.DateUtils
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val CARD_PAD = 14
private const val ICON = 40
private const val ICON_GAP = 14
private const val PICTURE = 48
// The app's line and the title, then each line of text.
private const val WORDS_H = 38
private const val LINE_H = 18
private const val BODY_LINES = 4
private const val PROGRESS_H = 4
private const val PROGRESS_GAP = 8
private const val BUTTON_GAP = 12
// The focused button's name, under buttons that are icons.
private const val NAME_GAP = 8
private const val NAME_H = 18
private const val CARD_CORNER = 16
private const val TRACK_ALPHA = 0.2f
private const val FOCUSED_ALPHA = 0.12f
private const val MINUTE_MS = 60_000L

private fun textWidth(notice: TvNotice) =
    NOTICE_CARD_W - 2 * CARD_PAD - ICON - ICON_GAP - if (notice.picture != null) PICTURE + ICON_GAP else 0

// How many lines the whole text takes, up to what a card shows.
@Composable
internal fun bodyLines(notice: TvNotice): Int {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    return remember(notice.body, notice.picture != null, density) {
        if (notice.body.isEmpty()) 0
        else measurer.measure(
            notice.body, TvTheme.noticeText, maxLines = BODY_LINES, overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = with(density) { textWidth(notice).dp.roundToPx() }), density = density
        ).lineCount
    }
}

// A card's height: at rest one line of text, once focused [lines] of them
// and its buttons.
internal fun noticeHeight(notice: TvNotice, lines: Int, open: Boolean): Int {
    val text = if (open) lines * LINE_H else if (notice.text.isEmpty()) 0 else LINE_H
    val progress = if (notice.progress != null) PROGRESS_GAP + PROGRESS_H else 0
    val hasButtons = notice.open != null || notice.actions.isNotEmpty() || !notice.lasting
    val name = if (notice.hasIconButtons) NAME_GAP + NAME_H else 0
    return 2 * CARD_PAD + WORDS_H + text + progress + if (open && hasButtons) BUTTON_GAP + PILL_H + name else 0
}

// A notification of the panel; [button] is the focused one of its buttons, -1
// when the focus is elsewhere.
@Composable
internal fun NoticeCard(notice: TvNotice, buttons: List<TvNoticeButton>, button: Int, lines: Int, now: Long) {
    val focused = button >= 0
    val height by animateDpAsState(
        noticeHeight(notice, lines, focused).dp, TvTheme.move(NOTICE_MOVE_MS), label = "height"
    )
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(NOTICE_MOVE_MS), label = "notice")
    val fill = TvTheme.faint.copy(alpha = TvTheme.faint.alpha + (FOCUSED_ALPHA - TvTheme.faint.alpha) * lift)
    val shape = RoundedCornerShape(CARD_CORNER.dp)
    Box(Modifier.padding(bottom = NOTICE_GAP.dp).size(NOTICE_CARD_W.dp, height).clip(shape).background(fill)) {
        Row(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).padding(CARD_PAD.dp)) {
            val icon = Modifier.size(ICON.dp)
            if (notice.app.adaptiveIcon) Picture(notice.app.icon, icon.clip(CircleShape), ContentScale.Crop)
            else Picture(notice.app.icon, icon, ContentScale.Fit)
            Spacer(Modifier.width(ICON_GAP.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    Column(Modifier.weight(1f)) {
                        TvText(
                            notice.app.label + " · " + age(notice.time, now), Modifier.height(18.dp),
                            style = TvTheme.noticeApp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        TvText(
                            notice.title, Modifier.height(20.dp), style = TvTheme.noticeTitle,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        val words = if (focused) notice.body else notice.text
                        if (words.isNotEmpty()) {
                            TvText(words, style = TvTheme.noticeText, maxLines = if (focused) BODY_LINES else 1)
                        }
                    }
                    notice.picture?.let {
                        Spacer(Modifier.width(ICON_GAP.dp))
                        Picture(it, Modifier.size(PICTURE.dp).clip(RoundedCornerShape(8.dp)), ContentScale.Crop)
                    }
                }
                notice.progress?.let { Progress(it) }
                if (focused) Buttons(notice, buttons, button, Modifier.graphicsLayer { alpha = lift })
            }
        }
    }
}

@Composable
private fun Picture(image: ImageBitmap, modifier: Modifier, scale: ContentScale) =
    Image(image, null, modifier, contentScale = scale)

@Composable
private fun Progress(done: Float) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        Modifier.padding(top = PROGRESS_GAP.dp).fillMaxWidth().height(PROGRESS_H.dp)
            .background(Color.White.copy(alpha = TRACK_ALPHA), shape)
    ) {
        Box(Modifier.fillMaxWidth(done).height(PROGRESS_H.dp).background(TvTheme.logoStart, shape))
    }
}

@Composable
private fun Buttons(notice: TvNotice, buttons: List<TvNoticeButton>, focused: Int, modifier: Modifier) {
    Column(modifier.padding(top = BUTTON_GAP.dp)) {
        FittedRow(Modifier) {
            buttons.forEachIndexed { i, button ->
                val icon = (button as? TvNoticeButton.Act)?.action?.icon.takeIf { notice.hasIconButtons }
                if (icon == null) PillButton(button.label(), i == focused, Modifier)
                else PillIcon(icon, button.label(), i == focused)
            }
        }
        if (notice.hasIconButtons) {
            TvText(
                when (val button = buttons.getOrNull(focused)) {
                    null -> ""
                    TvNoticeButton.Open -> stringResource(R.string.tv_menu_open_app, notice.app.label)
                    else -> button.label()
                },
                Modifier.padding(top = NAME_GAP.dp).height(NAME_H.dp), style = TvTheme.noticeText,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TvNoticeButton.label(): String = when (this) {
    TvNoticeButton.Open -> stringResource(R.string.tv_menu_open)
    is TvNoticeButton.Act -> action.title
    TvNoticeButton.Dismiss -> stringResource(R.string.tv_notices_dismiss)
}

// "now", "5 min ago", "yesterday", after the app's name.
@Composable
private fun age(time: Long, now: Long): String =
    if (now - time < MINUTE_MS) stringResource(R.string.tv_notices_now)
    else DateUtils.getRelativeTimeSpanString(
        time, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE
    ).toString().replaceFirstChar { it.lowercase(LocalConfiguration.current.locales[0]) }
