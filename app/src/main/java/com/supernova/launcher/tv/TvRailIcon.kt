package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val FOCUS_MS = 220
private const val FADE_MS = 300
private const val FOCUS_SCALE = 1.12f
private const val TILE_RADIUS = 16

// The row's icon in the rail and its name: the apps' grid, the "up next"
// play, or the app that publishes the row. The row the focus is in is lit in
// the logo's red; on the icon itself the focus is the light pill of the
// buttons.
@Composable
internal fun RailIcon(
    row: TvRow,
    focused: Boolean,
    current: Boolean,
    hint: Boolean,
    controls: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier
) {
    val owner = row.owner
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(FOCUS_MS), label = "railLift")
    val lit by animateFloatAsState(if (current && !focused) 1f else 0f, TvTheme.move(FADE_MS), label = "railLit")
    val name by animateColorAsState(
        when {
            focused -> Color.White
            current -> TvTheme.text
            else -> TvTheme.muted
        },
        label = "railName"
    )
    val shape = RoundedCornerShape(TILE_RADIUS.dp)
    Box(modifier.width(TvLayout.RAIL_W.dp)) {
    controls?.invoke()
    // The controls of an app's row lie to the left of its icon.
    if (hint) {
        TvIcon(
            R.drawable.ic_tv_chevron_left, HINT.dp, TvTheme.muted,
            Modifier.align(Alignment.TopStart).offset(HINT_X.dp, ((TvLayout.RAIL_ICON - HINT) / 2).dp)
        )
    }
    Column(
        Modifier.width(TvLayout.RAIL_W.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TILE_TO_NAME.dp)
    ) {
        Box(
            Modifier.size(TvLayout.RAIL_ICON.dp)
                .graphicsLayer {
                    val s = 1f + (FOCUS_SCALE - 1f) * lift
                    scaleX = s
                    scaleY = s
                }
                .focusRing({ lift }, TILE_RADIUS.dp)
                .clip(shape),
            contentAlignment = Alignment.Center
        ) {
            if (owner != null) {
                OwnerTile(owner)
            } else {
                GlassTile(row, lift, lit)
            }
        }
        RailLabel(railLabel(row, owner), name)
    }
    }
}

// The name under an icon, and for an app's row the row's own name.
@Composable
private fun RailLabel(label: Pair<String, String?>, name: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        TvText(
            label.first, Modifier.widthIn(max = TvLayout.RAIL_W.dp),
            style = TvTheme.railName.copy(color = name), overflow = TextOverflow.Ellipsis
        )
        label.second?.let {
            TvText(
                it, Modifier.widthIn(max = TvLayout.RAIL_W.dp),
                style = TvTheme.railSub.copy(textAlign = TextAlign.Center), maxLines = 2
            )
        }
    }
}

private const val TILE_TO_NAME = 6
private const val HINT = 18
// Halfway between the screen's edge and the focused icon's ring, from the
// rail's own left edge.
private const val HINT_X = 8 - TvLayout.RAIL_X

// Glass for the rows no app owns; the logo's red for the one the focus is in.
@Composable
private fun GlassTile(row: TvRow, lift: Float, lit: Float) {
    Box(Modifier.size(TvLayout.RAIL_ICON.dp).background(TvTheme.glassBrush)) {
        Box(Modifier.size(TvLayout.RAIL_ICON.dp).graphicsLayer { alpha = lit }.background(TvTheme.logoBrush))
        Box(Modifier.size(TvLayout.RAIL_ICON.dp).graphicsLayer { alpha = lift }.background(TvTheme.focusFill))
        val apps = row.section == TvStore.Section.FAVOURITES
        val icon = if (apps) R.drawable.ic_tv_rail_apps else R.drawable.ic_tv_rail_next
        TvIcon(icon, 26.dp, lerpInk(lift), Modifier.align(Alignment.Center))
    }
}

private fun lerpInk(lift: Float): Color = lerp(TvTheme.text, TvTheme.focusInk, lift)

// An app's own icon, on a dark tile when it is not full-bleed.
@Composable
private fun OwnerTile(app: TvApp) {
    if (app.adaptiveIcon) {
        Image(app.icon, null, Modifier.size(TvLayout.RAIL_ICON.dp), contentScale = ContentScale.Crop)
    } else {
        Box(Modifier.size(TvLayout.RAIL_ICON.dp).background(TvTheme.surface), contentAlignment = Alignment.Center) {
            Image(app.icon, null, Modifier.size(40.dp), contentScale = ContentScale.Fit)
        }
    }
}

// The name under a rail icon, and for an app's row the row's own name.
@Composable
private fun railLabel(row: TvRow, owner: TvApp?): Pair<String, String?> = when {
    row.channel != null -> (owner?.label ?: row.channel.name) to row.channel.name
    row.section == TvStore.Section.FAVOURITES -> stringResource(R.string.tv_rail_apps) to null
    else -> stringResource(row.section?.title ?: R.string.tv_rail_apps) to null
}

