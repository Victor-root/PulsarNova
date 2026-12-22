package com.supernova.launcher.tv

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt

// The background of a screen, painted small and ahead of time, off the main
// thread: it holds nothing but slow gradients and a blurred picture, so it
// loses nothing when stretched, and the screen only has one small picture to
// draw where it had six full-screen gradients.
internal object TvBackdropArt {

    // A third of the stage, in its shape.
    private const val WIDTH = TvLayout.STAGE_W / 3
    private const val HEIGHT = TvLayout.STAGE_H / 3

    fun plain(): ImageBitmap = paint { drawPlain() }

    fun of(colours: ArtColours, banner: ArtBanner?): ImageBitmap = paint { drawColours(colours, banner) }

    private fun paint(content: DrawScope.() -> Unit): ImageBitmap {
        val image = ImageBitmap(WIDTH, HEIGHT)
        val size = Size(WIDTH.toFloat(), HEIGHT.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size) {
            drawRect(TvTheme.ground)
            content()
            drawScrim()
        }
        return image
    }

    // What the screen shows when [next] has come in over [last] up to [progress].
    fun mixed(last: ImageBitmap?, next: ImageBitmap, progress: Float): ImageBitmap {
        val image = ImageBitmap(WIDTH, HEIGHT)
        val size = Size(WIDTH.toFloat(), HEIGHT.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size) {
            if (last != null) drawImage(last) else drawRect(TvTheme.ground)
            drawImage(next, alpha = progress)
        }
        return image
    }
}

// An app's or a poster's colour, at two brightnesses.
internal class ArtColours(val light: Color, val deep: Color)

// The soft, blurred copy of a banner, or of a round icon. It carries a
// transparent margin on every side, [marginX] and [marginY] of its content's
// size, which the blur fades the edges into.
internal class ArtBanner(val image: ImageBitmap, val round: Boolean, val marginX: Float, val marginY: Float)

private const val ART_ALPHA = 0.55f
private const val ART_SATURATION = 1.4f
private const val ART_GROW = 1.12f
private val saturate = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(ART_SATURATION) })

// The mockup's background, on its 960 x 540 dp stage. A 135 degree CSS
// gradient runs from beyond the top left corner to beyond the bottom right.
private const val DIAGONAL_X0 = 105f
private const val DIAGONAL_Y0 = -105f
private const val DIAGONAL_X1 = 855f
private const val DIAGONAL_Y1 = 645f
private const val PLAIN_START = 0xFF17110F
private const val DEEP_WASH = 0.4f
private const val WASH_END = 0.7f
// A glow of the deep colour from the bottom right corner...
private const val DEEP_X = 960f
private const val DEEP_Y = 540f
private const val DEEP_RX = 640f
private const val DEEP_RY = 480f
private const val DEEP_END = 0.7f
// ...and one of the light colour up on the right.
private const val LIGHT_X = 768f
private const val LIGHT_Y = 118.8f
private const val LIGHT_RX = 760f
private const val LIGHT_RY = 520f
private const val LIGHT_ALPHA = 0.8f
private const val LIGHT_END = 0.62f
// Where the blurred banner, or the round icon, sits before growing by
// ART_GROW. Its copy already has a soft edge (TvArtMaker).
private const val BANNER_X = 250f
private const val BANNER_Y = -50f
private const val BANNER_W = 780f
private const val BANNER_H = 438.75f
private const val ICON_X = 440f
private const val ICON_Y = -70f
private const val ICON_SIZE = 560f
// The scrim: dark at the bottom and on the left, where the text is.
private const val SCRIM_CLEAR = 0.38f
private const val SCRIM_MID = 0.62f
private const val SCRIM_MID_ALPHA = 0.5f
private const val SCRIM_BOTTOM_ALPHA = 0.96f
private const val SCRIM_LEFT_ALPHA = 0.94f
private const val SCRIM_LEFT_MID = 0.42f
private const val SCRIM_LEFT_MID_ALPHA = 0.6f
private const val SCRIM_RIGHT_ALPHA = 0.12f

private fun DrawScope.u(v: Float) = v * size.width / TvLayout.STAGE_W

private fun DrawScope.diagonal(vararg stops: Pair<Float, Color>) = Brush.linearGradient(
    *stops, start = Offset(u(DIAGONAL_X0), u(DIAGONAL_Y0)), end = Offset(u(DIAGONAL_X1), u(DIAGONAL_Y1))
)

private fun DrawScope.drawPlain() {
    drawRect(diagonal(0f to Color(PLAIN_START), 1f to TvTheme.ground))
}

private fun DrawScope.drawColours(colours: ArtColours, banner: ArtBanner?) {
    drawRect(diagonal(0f to colours.deep.copy(alpha = DEEP_WASH), WASH_END to TvTheme.ground))
    ellipse(Offset(u(DEEP_X), u(DEEP_Y)), u(DEEP_RX), u(DEEP_RY), colours.deep, DEEP_END)
    val light = colours.light.copy(alpha = LIGHT_ALPHA)
    ellipse(Offset(u(LIGHT_X), u(LIGHT_Y)), u(LIGHT_RX), u(LIGHT_RY), light, LIGHT_END)
    if (banner != null) drawBanner(banner)
}

private fun DrawScope.drawBanner(art: ArtBanner) {
    val x = if (art.round) ICON_X else BANNER_X
    val y = if (art.round) ICON_Y else BANNER_Y
    val w = if (art.round) ICON_SIZE else BANNER_W
    val h = if (art.round) ICON_SIZE else BANNER_H
    val mx = w * art.marginX
    val my = h * art.marginY
    scale(ART_GROW, pivot = Offset(u(x + w / 2), u(y + h / 2))) {
        drawImage(
            art.image,
            dstOffset = IntOffset(u(x - mx).roundToInt(), u(y - my).roundToInt()),
            dstSize = IntSize(u(w + 2 * mx).roundToInt(), u(h + 2 * my).roundToInt()),
            alpha = ART_ALPHA,
            colorFilter = saturate,
            filterQuality = FilterQuality.High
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
            SCRIM_CLEAR to ground.copy(alpha = 0f),
            SCRIM_MID to ground.copy(alpha = SCRIM_MID_ALPHA),
            1f to ground.copy(alpha = SCRIM_BOTTOM_ALPHA)
        )
    )
    drawRect(
        Brush.horizontalGradient(
            0f to ground.copy(alpha = SCRIM_LEFT_ALPHA),
            SCRIM_LEFT_MID to ground.copy(alpha = SCRIM_LEFT_MID_ALPHA),
            1f to ground.copy(alpha = SCRIM_RIGHT_ALPHA)
        )
    )
}
