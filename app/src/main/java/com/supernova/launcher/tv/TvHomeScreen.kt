package com.supernova.launcher.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val RISE_MS = 380
private const val FADE_MS = 300
private const val HERO_MS = 350
private const val DIMMED_ROW = 0.35f
private const val HERO_DROP = 16

// The home: the bar at the top, the selected app's or program's name and
// details, and the rows of cards. Once a lower row of apps has the focus, the
// bar and the details give way and the rows rise; a lower row of programs
// takes the first row's place and keeps the details above it.
@Composable
internal fun TvHomeScreen(
    state: TvHomeState,
    posters: TvPosters,
    glow: Color,
    onFocusBounds: (android.graphics.Rect) -> Unit
) {
    val rows = state.rows
    val focusedRow = state.row
    val programs = rows.getOrNull(focusedRow)?.hasPrograms == true
    val chrome by animateFloatAsState(if (focusedRow >= 1) 0f else 1f, TvTheme.move(FADE_MS), label = "chrome")
    val heroShown = focusedRow <= 0 || programs
    val hero by animateFloatAsState(if (heroShown) 1f else 0f, TvTheme.move(FADE_MS), label = "heroAlpha")
    // Without the bar above, a program's details sit higher, clear of its row.
    val heroShift by animateFloatAsState(
        if (heroShown && focusedRow < 1) 0f else -HERO_DROP.toFloat(), TvTheme.move(HERO_MS), label = "hero"
    )
    val tileW = state.store.tileSize.widthDp
    val tileH = TvLayout.cardHeight(tileW)
    val heights = remember(rows, tileH) { rows.map { TvLayout.rowHeight(it, tileH) } }
    val tops = remember(heights) { TvLayout.rowTops(heights) }
    val target = TvLayout.rise(tops, heights, focusedRow, programs)
    val rise by animateFloatAsState(-target.toFloat(), TvTheme.move(RISE_MS), label = "rise")
    val now by rememberNow()
    Box(Modifier.size(TvLayout.STAGE_W.dp, TvLayout.STAGE_H.dp)) {
        TopBar(
            state, now,
            Modifier.graphicsLayer {
                alpha = chrome
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
        )
        val heroModifier = Modifier.at(TvLayout.SIDE, HERO_Y).graphicsLayer {
            alpha = hero
            compositingStrategy = CompositingStrategy.ModulateAlpha
            translationY = heroShift * density
        }
        // From the top bar, still the card left in the first row.
        val program = state.focusedProgram
            ?: rows.firstOrNull()?.programs?.getOrNull(state.col)?.takeIf { focusedRow < 0 }
        if (program != null) {
            ProgramHero(program, state.appOf(program.packageName), heroModifier.width(HERO_W.dp))
        } else {
            Hero(state, now, heroModifier)
        }
        Box(Modifier.graphicsLayer { translationY = rise * density }) {
            rows.forEachIndexed { index, row ->
                // Rows far off the stage are left out.
                if (tops[index] - target !in -TvLayout.STAGE_H..2 * TvLayout.STAGE_H) return@forEachIndexed
                val alpha = when {
                    focusedRow <= 0 || index >= focusedRow -> 1f
                    programs -> 0f
                    tops[index] - target < TvLayout.RAISED_ROW_Y -> DIMMED_ROW
                    else -> 1f
                }
                key(row.key) {
                    HomeRow(state, posters, index, row, tops[index], tileW, heights[index], alpha, glow, onFocusBounds)
                }
            }
        }
    }
}

private const val HERO_Y = 92
private const val HERO_W = 620

@Composable
private fun TopBar(state: TvHomeState, now: Long, modifier: Modifier) {
    Row(
        modifier.at(TvLayout.SIDE, TvLayout.TOP).width((TvLayout.STAGE_W - 2 * TvLayout.SIDE).dp).height(40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(state.store.logo.drawable), null, Modifier.size(30.dp))
        Spacer(Modifier.width(12.dp))
        TvText(stringResource(R.string.tv_home_title), style = TvTheme.brand)
        Spacer(Modifier.weight(1f))
        TvRoundButton(
            R.drawable.ic_tv_search, state.row < 0 && state.topButton == 0, stringResource(R.string.tv_search_hint)
        )
        Spacer(Modifier.width(10.dp))
        TvRoundButton(
            R.drawable.ic_tv_tune, state.row < 0 && state.topButton == 1, stringResource(R.string.tv_settings_title)
        )
        Spacer(Modifier.width(10.dp))
        TvRoundButton(
            R.drawable.ic_tv_settings, state.row < 0 && state.topButton == 2,
            stringResource(R.string.tv_action_android_settings)
        )
        if (state.store.clock) {
            Spacer(Modifier.width(24.dp))
            Clock(now, state.store.dateFull)
        }
    }
}

@Composable
private fun Hero(state: TvHomeState, now: Long, modifier: Modifier) {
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
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 2.dp).heroLive()
                )
                TvText(
                    if (app != null) appMeta(state, app, now)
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

// The focus is drawn, not Android's: TalkBack reads the selected name as it
// changes.
internal fun Modifier.heroLive(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }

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

@Composable
private fun HomeRow(
    state: TvHomeState,
    posters: TvPosters,
    index: Int,
    row: TvRow,
    y: Int,
    tileW: Int,
    height: Int,
    alpha: Float,
    glow: Color,
    onFocusBounds: (android.graphics.Rect) -> Unit
) {
    val dim by animateFloatAsState(alpha, TvTheme.move(FADE_MS), label = "dim")
    val widths = remember(row, tileW, height) { rowWidths(row, tileW, height, add = false) }
    val xs = remember(widths) { widths.runningFold(TvLayout.SIDE) { x, w -> x + w + TvLayout.GAP } }
    val shift = rowShift(xs, TvLayout.SIDE, if (state.row == index) state.col else 0)
    val slide by animateFloatAsState(-shift.toFloat(), TvTheme.move(ROW_SLIDE_MS), label = "slide")
    // Alpha drawn straight onto each card: an offscreen layer would be the
    // size of this box and cut the cards placed outside it.
    Box(Modifier.graphicsLayer { this.alpha = dim; compositingStrategy = CompositingStrategy.ModulateAlpha }) {
        val titleAt = Modifier.at(TvLayout.SIDE, y)
        if (row.hasPrograms) {
            ProgramRowTitle(row, titleAt)
        } else {
            TvText(stringResource(row.section?.title ?: R.string.tv_row_all), titleAt, style = TvTheme.rowTitle)
        }
        Box(Modifier.at(0, y + TvLayout.TITLE_TO_CARDS)) {
            RowCards(state, posters, index, row, height, glow, widths, xs, shift, slide, add = false, onFocusBounds)
        }
    }
}
