package com.supernova.launcher.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

// A row's icon in the rail, with what goes with it when the focus is on the
// row's rail: the hint that controls lie to its left, the controls
// themselves, and the band that picks the row out while it is moved. The
// icon and its name are centred on the row as one block.
@Composable
internal fun RailItem(state: TvHomeState, row: TvRow, index: Int, y: Int, height: Int) {
    val here by remember(index) { derivedStateOf { state.row == index && !state.onCustomize } }
    val onRail = here && state.onRail
    val moving = here && state.reordering
    val onIcon = onRail && !moving && state.railControl == RailControl.ICON
    if (moving) MoveBand(y, height)
    val controls = onRail && !onIcon && row.channel != null
    Box(Modifier.at(TvLayout.RAIL_X, y + height / 2 - TvLayout.RAIL_ITEM_H / 2).width(TvLayout.RAIL_W.dp)) {
        RailIcon(
            row, focused = onIcon, current = here, hint = onIcon && row.channel != null,
            controls = if (controls) ({ RailControls(state) }) else null
        )
    }
}

// The row being moved is picked out by a band.
@Composable
private fun MoveBand(y: Int, height: Int) {
    val left = -TvLayout.RAIL_CONTROLS_SHIFT / 2
    Box(
        Modifier.at(left, y - BAND_PAD).size((TvLayout.STAGE_W - left).dp, (height + 2 * BAND_PAD).dp)
            .background(Color.White.copy(alpha = BAND_ALPHA), RoundedCornerShape(BAND_RADIUS.dp))
    )
}

private const val BAND_PAD = 8
private const val BAND_ALPHA = 0.1f
private const val BAND_RADIUS = 14

// The controls of an app's row, to the left of its icon: the one that moves
// the row (its chevrons say where it can go) and the one that hides it.
// Positions are from the icon's top left corner.
@Composable
internal fun RailControls(state: TvHomeState) {
    val size = TvLayout.RAIL_CONTROL
    val iconLeft = (TvLayout.RAIL_W - TvLayout.RAIL_ICON) / 2
    val top = (TvLayout.RAIL_ICON - size) / 2
    val move = iconLeft - TvLayout.RAIL_CONTROL_GAP - size
    val up = state.canMove(-1)
    val down = state.canMove(1)
    if (!state.reordering) {
        RailControlButton(
            R.drawable.ic_tv_minus, state.railControl == RailControl.REMOVE, R.string.tv_menu_hide,
            Modifier.offset(
                (move - TvLayout.RAIL_CONTROL_GAP - size).dp, top.dp
            )
        )
    }
    RailControlButton(
        icon = null, focused = state.railControl == RailControl.REORDER && !state.reordering,
        label = if (state.reordering) null else R.string.tv_menu_move,
        modifier = Modifier.offset(move.dp, top.dp), up = up, down = down, bare = state.reordering
    )
}

@Composable
private fun RailControlButton(
    icon: Int?,
    focused: Boolean,
    label: Int?,
    modifier: Modifier,
    up: Boolean = false,
    down: Boolean = false,
    bare: Boolean = false
) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(CONTROL_MS), label = "control")
    val ink = lerp(TvTheme.text, TvTheme.focusInk, lift)
    val name = lerp(TvTheme.muted, Color.White, lift)
    // The name is as wide as the rail's, centred under the circle.
    Column(modifier.width(TvLayout.RAIL_CONTROL.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(TvLayout.RAIL_CONTROL.dp)
                .graphicsLayer {
                    val s = 1f + CONTROL_GROW * lift
                    scaleX = s
                    scaleY = s
                }
                .background(TvTheme.focusFill.copy(alpha = lift), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                TvIcon(icon, CONTROL_ICON.dp, ink)
            } else {
                Column(
                    Modifier.size(TvLayout.RAIL_CONTROL.dp).padding(vertical = if (bare) 4.dp else 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (up) TvIcon(R.drawable.ic_tv_chevron_up, CHEVRON.dp, ink)
                    Spacer(Modifier.weight(1f))
                    if (down) TvIcon(R.drawable.ic_tv_chevron_down, CHEVRON.dp, ink)
                }
            }
        }
        label?.let {
            TvText(
                stringResource(it), Modifier.padding(top = 10.dp).wrapContentWidth(unbounded = true),
                style = TvTheme.railName.copy(color = name)
            )
        }
    }
}

private const val CONTROL_MS = 200
private const val CONTROL_GROW = 0.15f
private const val CONTROL_ICON = 22
private const val CHEVRON = 16

