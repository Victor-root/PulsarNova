package com.supernova.launcher.tv

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R
import kotlinx.coroutines.delay
import java.util.Locale

private const val ROW_SLIDE_MS = 340
private const val RISE_MS = 380
private const val FADE_MS = 300
private const val HERO_MS = 350
private const val DIMMED_ROW = 0.35f
private const val HERO_DROP = 16

// The home: the bar at the top, the selected app's name and details, and the
// rows of cards. Once a lower row has the focus, the bar and the details give
// way and the rows rise.
@Composable
internal fun TvHomeScreen(state: TvHomeState, glow: Color, onFocusBounds: (android.graphics.Rect) -> Unit) {
    val raised = state.row >= 1
    val chrome by animateFloatAsState(if (raised) 0f else 1f, TvTheme.move(FADE_MS), label = "chrome")
    val heroShift by animateFloatAsState(if (raised) -HERO_DROP.toFloat() else 0f, TvTheme.move(HERO_MS), label = "hero")
    val tileW = state.store.tileSize.widthDp
    val tileH = TvLayout.cardHeight(tileW)
    val rise by animateFloatAsState(
        if (raised) -TvLayout.raise(tileH).toFloat() else 0f, TvTheme.move(RISE_MS), label = "rise"
    )
    Box(Modifier.size(TvLayout.STAGE_W.dp, TvLayout.STAGE_H.dp)) {
        TopBar(state, Modifier.graphicsLayer { alpha = chrome })
        Hero(state, Modifier.at(TvLayout.SIDE, HERO_Y).graphicsLayer {
            alpha = chrome
            translationY = heroShift * density
        })
        Box(Modifier.graphicsLayer { translationY = rise * density }) {
            state.rows.forEachIndexed { index, row ->
                key(row.section) {
                    HomeRow(state, index, row, tileW, tileH, raised, glow, onFocusBounds)
                }
            }
        }
    }
}

private const val HERO_Y = 92

@Composable
private fun TopBar(state: TvHomeState, modifier: Modifier) {
    Row(
        modifier.at(TvLayout.SIDE, TvLayout.TOP).width((TvLayout.STAGE_W - 2 * TvLayout.SIDE).dp).height(40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(R.drawable.ic_onboarding_logo), null, Modifier.size(30.dp))
        Spacer(Modifier.width(12.dp))
        TvText(stringResource(R.string.tv_home_title), style = TvTheme.brand)
        Spacer(Modifier.weight(1f))
        TvRoundButton(
            R.drawable.ic_tv_search, state.row < 0 && state.topButton == 0, stringResource(R.string.tv_search_hint)
        )
        Spacer(Modifier.width(10.dp))
        TvRoundButton(
            R.drawable.ic_tv_settings, state.row < 0 && state.topButton == 1, stringResource(R.string.tv_settings_title)
        )
        if (state.store.clock) {
            Spacer(Modifier.width(24.dp))
            Clock()
        }
    }
}

private const val MINUTE_MS = 60_000L

@Composable
private fun Clock() {
    val context = LocalContext.current
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(MINUTE_MS - value % MINUTE_MS)
        }
    }
    val dateFormat = remember {
        java.text.SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM"), Locale.getDefault())
    }
    Column(horizontalAlignment = Alignment.End) {
        TvText(DateFormat.getTimeFormat(context).format(now), style = TvTheme.clock)
        TvText(dateFormat.format(now), style = TvTheme.date.copy(textAlign = TextAlign.End))
    }
}

@Composable
private fun Hero(state: TvHomeState, modifier: Modifier) {
    // From the top bar, still the card left in the first row.
    val app = (state.rows.getOrNull(state.row) ?: state.rows.firstOrNull())?.apps?.getOrNull(state.col)
    Column(modifier.width(520.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (app != null) {
                AppBadge(app, 76, Modifier.padding(end = 18.dp))
            }
            Column {
                TvText(
                    app?.label ?: stringResource(R.string.tv_row_all), style = TvTheme.heroName,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 2.dp)
                )
                TvText(
                    if (app != null) details(state, app)
                    else pluralStringResource(R.plurals.tv_installed_count, state.visibleCount, state.visibleCount),
                    style = TvTheme.heroMeta, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            KeyHint(R.drawable.ic_tv_key_ok, stringResource(R.string.tv_key_open))
            KeyHint(
                R.drawable.ic_tv_key_ok_long,
                stringResource(
                    when (state.store.okHold) {
                        TvStore.OkHold.MENU -> R.string.tv_key_options
                        TvStore.OkHold.MOVE -> R.string.tv_key_move
                        TvStore.OkHold.INFO -> R.string.tv_key_info
                    }
                )
            )
        }
    }
}

// An app's icon, round and lifted off the background.
@Composable
internal fun AppBadge(app: TvApp, sizeDp: Int, modifier: Modifier = Modifier) {
    val shape = CircleShape
    val base = modifier.size(sizeDp.dp)
    if (app.adaptiveIcon) {
        Image(
            app.icon, null,
            base.dropShadow(shape) {
                radius = 22.dp.toPx()
                offset = Offset(0f, 6.dp.toPx())
                color = Color.Black
                alpha = 0.45f
            }.clip(shape),
            contentScale = ContentScale.Crop
        )
    } else {
        Image(app.icon, null, base, contentScale = ContentScale.Fit)
    }
}

@Composable
private fun KeyHint(icon: Int, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TvIcon(icon, 22.dp, Color(0xFFF1E6E8))
        Spacer(Modifier.width(8.dp))
        TvText(label, style = TvTheme.keyHint)
    }
}

// "Video · v0.20.1 · opened yesterday": what Android says about the app, and
// when it was last opened from this home.
@Composable
private fun details(state: TvHomeState, app: TvApp): String {
    val opened = state.store.opened[app.packageName]
    val last = if (opened == null) stringResource(R.string.tv_never_opened)
    else stringResource(
        R.string.tv_opened,
        DateUtils.getRelativeTimeSpanString(
            opened, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE
        ).toString().replaceFirstChar { it.lowercase(Locale.getDefault()) }
    )
    return listOfNotNull(app.category, app.version?.let { stringResource(R.string.tv_version, it) }, last)
        .joinToString(" · ")
}

@Composable
private fun HomeRow(
    state: TvHomeState,
    index: Int,
    row: TvRow,
    tileW: Int,
    tileH: Int,
    raised: Boolean,
    glow: Color,
    onFocusBounds: (android.graphics.Rect) -> Unit
) {
    val y = TvLayout.rowY(index, tileH)
    val dim by animateFloatAsState(if (raised && index == 0) DIMMED_ROW else 1f, TvTheme.move(FADE_MS), label = "dim")
    val widths = remember(row, tileW, tileH) {
        row.apps.map { if (it.banner != null) tileW else tileH } + if (row.seeAll) listOf(tileW) else emptyList()
    }
    val xs = remember(widths) { widths.runningFold(TvLayout.SIDE) { x, w -> x + w + TvLayout.GAP } }
    val focusedCol = if (state.row == index) state.col else 0
    // One card stays visible before the focused one.
    val target = if (focusedCol >= 1) xs[focusedCol - 1] - TvLayout.SIDE else 0
    val slide by animateFloatAsState(-target.toFloat(), TvTheme.move(ROW_SLIDE_MS), label = "slide")
    Box(Modifier.graphicsLayer { alpha = dim }) {
        TvText(
            stringResource(
                when (row.section) {
                    TvStore.Section.FAVOURITES -> R.string.tv_row_favourites
                    TvStore.Section.RECENT -> R.string.tv_row_recent
                    TvStore.Section.ALL -> R.string.tv_row_all
                }
            ),
            Modifier.at(TvLayout.SIDE, y), style = TvTheme.rowTitle
        )
        Box(Modifier.at(0, y + TvLayout.TITLE_TO_CARDS).graphicsLayer { translationX = slide * density }) {
            // Only the cards near the screen are composed; the margin covers
            // a slide still under way.
            widths.indices.filter { xs[it] - target in -TvLayout.STAGE_W..2 * TvLayout.STAGE_W }.forEach { i ->
                val app = row.apps.getOrNull(i)
                val focused = state.row == index && state.col == i
                key(app?.packageName ?: "all") {
                    TvCard(
                        app, widths[i], tileH, focused, glow,
                        Modifier.at(xs[i], 0).then(
                            if (focused) Modifier.onGloballyPositioned { onFocusBounds(it.boundsInWindow().toRect()) }
                            else Modifier
                        ),
                        ringColor = if (focused && state.moving) TvTheme.accent else Color.White
                    )
                }
            }
        }
    }
}

internal fun androidx.compose.ui.geometry.Rect.toRect() =
    android.graphics.Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
