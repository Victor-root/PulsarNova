package com.supernova.launcher.tv

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

// Behind the home: the selected app's colours and a blurred copy of its
// banner, on the right, fading into the dark ground under a scrim that keeps
// the text readable. Plain, it is the dark ground alone.
@Composable
internal fun TvBackdrop(art: TvArt?, plain: Boolean) {
    Crossfade(if (plain) null else art, animationSpec = tween(FADE_MS), label = "art") { shown ->
        Canvas(Modifier.fillMaxSize()) {
            if (shown == null) drawPlain() else drawArt(shown)
        }
    }
    Canvas(Modifier.fillMaxSize()) { drawScrim() }
}

private const val FADE_MS = 450
private const val ART_ALPHA = 0.55f
private const val ART_SATURATION = 1.4f
private const val ART_GROW = 1.12f
private val saturate = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(ART_SATURATION) })

// The stage is 960 x 540 dp; the numbers below are on it. The blurred copy
// already has its soft round edge when it comes from an icon (TvArtMaker).
private fun DrawScope.u(v: Float) = v * size.width / TvLayout.STAGE_W

private fun DrawScope.drawPlain() {
    drawRect(Brush.linearGradient(listOf(Color(0xFF17110F), TvTheme.ground), diagonalStart(), diagonalEnd()))
}

// A 135 degree CSS gradient runs from beyond the top left corner to beyond
// the bottom right one.
private fun DrawScope.diagonalStart() = Offset(u(105f), u(-105f))
private fun DrawScope.diagonalEnd() = Offset(u(855f), u(645f))

private fun DrawScope.drawArt(art: TvArt) {
    drawRect(
        Brush.linearGradient(
            0f to art.deep.copy(alpha = 0.4f), 0.7f to TvTheme.ground,
            start = diagonalStart(), end = diagonalEnd()
        )
    )
    ellipse(Offset(u(960f), u(540f)), u(640f), u(480f), art.deep, 0.7f)
    ellipse(Offset(u(768f), u(118.8f)), u(760f), u(520f), art.light.copy(alpha = 0.8f), 0.62f)
    val image = art.image ?: return
    val (x, y, w, h) = if (art.round) listOf(440f, -70f, 560f, 560f) else listOf(250f, -50f, 780f, 438.75f)
    val mx = w * art.marginX
    val my = h * art.marginY
    scale(ART_GROW, pivot = Offset(u(x + w / 2), u(y + h / 2))) {
        drawImage(
            image,
            dstOffset = IntOffset(u(x - mx).roundToInt(), u(y - my).roundToInt()),
            dstSize = IntSize(u(w + 2 * mx).roundToInt(), u(h + 2 * my).roundToInt()),
            alpha = ART_ALPHA,
            colorFilter = saturate,
            filterQuality = FilterQuality.Low
        )
    }
}

// An elliptical radial gradient, from [color] at its centre to nothing at
// [stop] of its radii.
private fun DrawScope.ellipse(center: Offset, rx: Float, ry: Float, color: Color, stop: Float) {
    scale(1f, ry / rx, pivot = center) {
        drawCircle(
            Brush.radialGradient(0f to color, stop to Color.Transparent, center = center, radius = rx),
            radius = rx, center = center
        )
    }
}

private fun DrawScope.drawScrim() {
    val ground = TvTheme.ground
    drawRect(
        Brush.verticalGradient(
            0.38f to ground.copy(alpha = 0f), 0.62f to ground.copy(alpha = 0.5f), 1f to ground.copy(alpha = 0.96f)
        )
    )
    drawRect(
        Brush.horizontalGradient(
            0f to ground.copy(alpha = 0.94f), 0.42f to ground.copy(alpha = 0.6f), 1f to ground.copy(alpha = 0.12f)
        )
    )
}
