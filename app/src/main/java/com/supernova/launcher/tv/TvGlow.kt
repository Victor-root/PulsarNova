package com.supernova.launcher.tv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private const val GLOW_PEAK = 0.55f
private val GLOW_BLUR = 26.dp
private val GLOW_DROP = 12.dp
private val EDGE_SHADOW = 90.dp

// The halo of a focused card: its shape, blurred until it fades to nothing.
// (The system's own drop shadow stops at its bounds and shows a faint edge
// there; stacked translucent layers show a ring at each step.) The blur is
// made once for each size of card and only tinted and stretched after that:
// blurred as it is drawn, it would be made again at every step of the growth.
internal fun Modifier.glow(corner: Dp, color: () -> Color, strength: () -> Float): Modifier = drawBehind {
    val s = strength()
    if (s <= 0f) return@drawBehind
    val tint = color()
    if (tint.alpha == 0f) return@drawBehind
    val halo = TvHalo.of(size, corner.toPx(), GLOW_BLUR.toPx())
    drawImage(
        halo.image,
        dstOffset = IntOffset(-halo.margin, GLOW_DROP.roundToPx() - halo.margin),
        dstSize = IntSize(size.width.roundToInt() + 2 * halo.margin, size.height.roundToInt() + 2 * halo.margin),
        alpha = GLOW_PEAK * s, colorFilter = ColorFilter.tint(tint)
    )
}

// The flat surface of a panel, with the grain that keeps the halos over it
// smooth.
@Composable
internal fun PanelSurface(grain: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(TvTheme.panel, colorFilter = grainFloor(grain))
        if (grain) drawGrain()
    }
}

// The shadow a panel casts on what it slides over: a gradient from nothing to
// [alpha] over 90 dp, on its left.
internal fun Modifier.edgeShadow(alpha: Float): Modifier = drawBehind {
    val w = EDGE_SHADOW.toPx()
    drawRect(
        Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = alpha)), startX = -w, endX = 0f),
        topLeft = Offset(-w, 0f),
        size = Size(w, size.height)
    )
}
