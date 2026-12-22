package com.supernova.launcher.tv

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.unit.dp

// How far the halo of a focused card spreads.
internal const val HALO = 78

// What a card covers, the halo of the focus included.
internal fun cardExtent(x: Int, y: Int, w: Int, h: Int) = Rect(
    (x - HALO).toFloat(), (y - HALO).toFloat(), (x + w + HALO).toFloat(), (y + h + HALO).toFloat()
)

// Draws a row or a card of a scrolling list only while what it covers, in dp
// ([extent], halo included), is within the screen. A list is drawn again at
// every frame of a move, and once more under each edge that fades.
internal fun Modifier.within(extent: Rect, window: () -> Rect): Modifier = drawWithContent {
    if (extent.overlaps(window())) drawContent()
}

// Clips the content to its box and fades it out over [left], [top] and
// [bottom] dp along those edges. Only the strips that fade go through a layer
// of their own, one for each edge: a mask over the whole box would cost an old
// TV box a second screen to fill at every frame.
internal fun Modifier.fadeEdges(left: Int = 0, top: Int = 0, bottom: Int = 0): Modifier = drawWithContent {
    val x = left.dp.toPx()
    val y0 = top.dp.toPx()
    val y1 = size.height - bottom.dp.toPx()
    clipRect(x, y0, size.width, y1) { this@drawWithContent.drawContent() }
    if (left > 0) fadedStrip(Rect(0f, y0, x, y1), Brush.horizontalGradient(clearToFull, 0f, x))
    if (top > 0) fadedStrip(Rect(0f, 0f, size.width, y0), Brush.verticalGradient(clearToFull, 0f, y0))
    if (bottom > 0) {
        fadedStrip(Rect(0f, y1, size.width, size.height), Brush.verticalGradient(fullToClear, y1, size.height))
    }
}

private val clearToFull = listOf(Color.Transparent, Color.Black)
private val fullToClear = clearToFull.reversed()
private val layerPaint = Paint()

private fun ContentDrawScope.fadedStrip(strip: Rect, mask: Brush) {
    drawContext.canvas.withSaveLayer(strip, layerPaint) {
        clipRect(strip.left, strip.top, strip.right, strip.bottom) {
            this@fadedStrip.drawContent()
            drawRect(mask, strip.topLeft, strip.size, blendMode = BlendMode.DstIn)
        }
    }
}
