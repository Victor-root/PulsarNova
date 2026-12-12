package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val LIFT_MS = 200
private const val GROW = 0.06f

// The button under the last row of the rail style: it opens the apps' rows
// to add and remove.
@Composable
internal fun CustomizeButton(focused: Boolean, modifier: Modifier) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(LIFT_MS), label = "customize")
    val fill by animateColorAsState(if (focused) TvTheme.focusFill else TvTheme.faint8, label = "customizeFill")
    val ink by animateColorAsState(if (focused) TvTheme.focusInk else TvTheme.muted, label = "customizeInk")
    Row(
        modifier.height(TvLayout.RAIL_BUTTON_H.dp)
            .graphicsLayer {
                val s = 1f + GROW * lift
                scaleX = s
                scaleY = s
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
            }
            .background(fill, RoundedCornerShape((TvLayout.RAIL_BUTTON_H / 2).dp))
            .padding(start = 16.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TvIcon(R.drawable.ic_tv_rows, 22.dp, ink)
        Spacer(Modifier.width(10.dp))
        TvText(stringResource(R.string.tv_custom_button), style = TvTheme.search.copy(color = ink))
    }
}
