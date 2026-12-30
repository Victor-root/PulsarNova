package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The home is laid out on a 960 x 540 dp stage, the size Android TV gives a
// 1080p or 4K screen; a TV that reports another size gets it scaled to fit.
@Composable
internal fun TvStage(
    modifier: Modifier = Modifier,
    ground: Color = TvTheme.ground,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize().background(ground)) {
        val scale = minOf(maxWidth.value / TvLayout.STAGE_W, maxHeight.value / TvLayout.STAGE_H)
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            Box(
                Modifier.align(Alignment.Center).requiredSize(TvLayout.STAGE_W.dp, TvLayout.STAGE_H.dp),
                content = content
            )
        }
    }
}

// Tells [report] where the focused card is on screen, for the launch
// animation to grow from it.
internal fun Modifier.reportBounds(focused: Boolean, report: (android.graphics.Rect) -> Unit): Modifier =
    if (focused) onGloballyPositioned { report(it.boundsInWindow().toRect()) } else this

private fun androidx.compose.ui.geometry.Rect.toRect() =
    android.graphics.Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())

// Something placed at its spot on the stage.
internal fun Modifier.at(x: Int, y: Int): Modifier = offset(x.dp, y.dp)

// The focus ring: 3 dp of white just outside the shape, as tv-material draws it.
internal fun Modifier.focusRing(alpha: () -> Float, corner: Dp, color: Color = Color.White): Modifier =
    drawBehind {
        val a = alpha()
        if (a <= 0f) return@drawBehind
        val ring = 3.dp.toPx()
        drawRoundRect(
            color = color.copy(alpha = a),
            topLeft = Offset(-ring, -ring),
            size = Size(size.width + 2 * ring, size.height + 2 * ring),
            cornerRadius = CornerRadius(corner.toPx() + ring)
        )
    }

// A Tabler glyph in a colour.
@Composable
internal fun TvIcon(res: Int, size: Dp, tint: Color, modifier: Modifier = Modifier) {
    Image(painterResource(res), null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

// A round button of the top bar: search, settings.
@Composable
internal fun TvRoundButton(res: Int, focused: Boolean, label: String, modifier: Modifier = Modifier) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(200), label = "button")
    val fill by animateColorAsState(if (focused) Color.White else TvTheme.faint8, label = "fill")
    val ink by animateColorAsState(if (focused) Color(0xFF111111) else TvTheme.text, label = "ink")
    Box(
        modifier
            .size(40.dp)
            .graphicsLayer {
                val s = 1f + 0.1f * lift
                scaleX = s
                scaleY = s
            }
            .background(fill, RoundedCornerShape(20.dp))
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { TvIcon(res, 24.dp, ink) }
}
