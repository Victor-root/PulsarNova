package com.supernova.launcher.tv

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

private const val GLOW_LAYERS = 24
private const val GLOW_PEAK = 0.45f
private val GLOW_SPREAD = 60.dp
private val GLOW_DROP = 12.dp
private val EDGE_SHADOW = 90.dp

// The halo of a focused card: translucent rounded layers, each a little wider
// than the one before, that add up to a soft fall-off ending at zero. Nothing
// bounds it (a blur drawn by the system stops at its own bounds, and shows
// there as a faint edge), so it fades out wherever it reaches.
internal fun Modifier.glow(corner: Dp, color: Color, strength: () -> Float): Modifier = drawBehind {
    val s = strength()
    if (s <= 0f || color.alpha == 0f) return@drawBehind
    val layer = 1f - Math.pow(1.0 - GLOW_PEAK * s.toDouble(), 1.0 / GLOW_LAYERS).toFloat()
    val spread = GLOW_SPREAD.toPx()
    val drop = GLOW_DROP.toPx()
    for (i in 1..GLOW_LAYERS) {
        // Layers thin out towards the outside, so the halo ends smoothly.
        val grow = spread * (1f - sqrt(1f - i / (GLOW_LAYERS + 1f)))
        drawRoundRect(
            color = color.copy(alpha = layer),
            topLeft = Offset(-grow, drop - grow),
            size = Size(size.width + 2 * grow, size.height + 2 * grow),
            cornerRadius = CornerRadius(corner.toPx() + grow)
        )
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
