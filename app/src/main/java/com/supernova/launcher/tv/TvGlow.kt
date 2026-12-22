package com.supernova.launcher.tv

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val GLOW_PEAK = 0.55f
private val GLOW_BLUR = 26.dp
private val GLOW_DROP = 12.dp
private val EDGE_SHADOW = 90.dp

// The halo of a focused card: its shape blurred by the graphics stack in one
// pass, which fades smoothly to nothing. (The system's own drop shadow stops
// at its bounds and shows a faint edge there; stacked translucent layers
// show a ring at each step.)
internal fun Modifier.glow(corner: Dp, color: Color, strength: () -> Float): Modifier = drawWithCache {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        maskFilter = BlurMaskFilter(GLOW_BLUR.toPx(), BlurMaskFilter.Blur.NORMAL)
    }
    val rect = RectF(0f, GLOW_DROP.toPx(), size.width, size.height + GLOW_DROP.toPx())
    val radius = corner.toPx()
    onDrawBehind {
        val s = strength()
        if (s > 0f && color.alpha > 0f) {
            paint.alpha = (GLOW_PEAK * s * color.alpha * OPAQUE).toInt()
            drawIntoCanvas { it.nativeCanvas.drawRoundRect(rect, radius, radius, paint) }
        }
    }
}

private const val OPAQUE = 255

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
