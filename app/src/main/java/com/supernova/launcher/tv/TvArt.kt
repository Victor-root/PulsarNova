package com.supernova.launcher.tv

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.get
import androidx.core.graphics.scale

// What the home takes from the selected app: the light colour of its banner
// (or icon), for the halos, and the background made from it.
@Immutable
internal class TvArt(val light: Color, val backdrop: ImageBitmap)

internal object TvArtMaker {

    private const val SAMPLE = 24
    private const val HUES = 24
    private const val FULL_TURN = 360f
    private const val LIGHT_VALUE = 0.78f
    private const val DEEP_VALUE = 0.28f
    private const val MIN_SATURATION = 0.18f
    private const val MIN_VALUE = 0.15f
    private const val BANNER_W = 96
    private const val BANNER_H = 54
    private const val ICON_SIZE = 64
    private const val MARGIN = 8
    private const val ALPHA_SHIFT = 24

    // The logo's colours, for the screens that are not about one app.
    fun brand() = art(ArtColours(TvTheme.logoStart, TvTheme.logoEnd), null)

    // The dark ground alone.
    fun plain() = TvArt(TvTheme.accent, TvBackdropArt.plain())

    private fun art(colours: ArtColours, banner: ArtBanner?) =
        TvArt(colours.light, TvBackdropArt.of(colours, banner))

    private const val NEUTRAL_LIGHT = 0xFF6B5F63
    private const val NEUTRAL_DEEP = 0xFF231C1E
    private val neutral = ArtColours(Color(NEUTRAL_LIGHT), Color(NEUTRAL_DEEP))
    // Pixels at least half opaque count; a hue is read at its bucket's middle.
    private const val OPAQUE_ENOUGH = 0x80
    private const val BUCKET_MIDDLE = 0.5f
    private const val HSV_SIZE = 3

    fun of(app: TvApp): TvArt = of(app.banner ?: app.icon, round = app.banner == null)

    // A program's poster, cut to the banner's shape.
    fun of(image: ImageBitmap, round: Boolean = false): TvArt {
        val source = image.asAndroidBitmap()
        val width = if (round) ICON_SIZE else BANNER_W
        val height = if (round) ICON_SIZE else BANNER_H
        val banner = ArtBanner(
            TvBlur.of(source, width, height, MARGIN, round).asImageBitmap(), round,
            marginX = MARGIN.toFloat() / width, marginY = MARGIN.toFloat() / height
        )
        return art(colours(source) ?: neutral, banner)
    }

    // The hue most of the colourful pixels share, at two brightnesses.
    private fun colours(source: Bitmap): ArtColours? {
        val small = source.scale(SAMPLE, SAMPLE)
        val weights = FloatArray(HUES)
        val saturation = FloatArray(HUES)
        val hsv = FloatArray(HSV_SIZE)
        for (y in 0 until SAMPLE) for (x in 0 until SAMPLE) {
            if (!colourful(small[x, y], hsv)) continue
            val bucket = (hsv[0] / FULL_TURN * HUES).toInt().coerceIn(0, HUES - 1)
            val weight = hsv[1] * hsv[2]
            weights[bucket] += weight
            saturation[bucket] += hsv[1] * weight
        }
        if (small !== source) small.recycle()
        val best = weights.indices.maxBy { weights[it] }
        if (weights[best] == 0f) return null
        val hue = (best + BUCKET_MIDDLE) * FULL_TURN / HUES
        val sat = saturation[best] / weights[best]
        return ArtColours(hsv(hue, sat, LIGHT_VALUE), hsv(hue, sat, DEEP_VALUE))
    }

    // Opaque enough, not grey and not black; its HSV left in [hsv].
    private fun colourful(pixel: Int, hsv: FloatArray): Boolean {
        if ((pixel ushr ALPHA_SHIFT) < OPAQUE_ENOUGH) return false
        android.graphics.Color.colorToHSV(pixel, hsv)
        return hsv[1] >= MIN_SATURATION && hsv[2] >= MIN_VALUE
    }

    private fun hsv(h: Float, s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))
}
