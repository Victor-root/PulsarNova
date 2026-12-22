package com.supernova.launcher.tv

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.core.graphics.createBitmap
import kotlin.random.Random

private const val TILE = 256
private const val LEVELS = 3
private const val OPAQUE = 0xFF
private const val SHIFT_RED = 16
private const val SHIFT_GREEN = 8
private const val SHIFT_ALPHA = 24
private const val SEED = 7

// A slow gradient in 8 bits shows a line at each step, and so do the halos
// over it, bright on a TV set high in brightness. A grain of one or two
// levels, up and down, over an opaque surface hides them. It is drawn in one
// pass that can only add light, so the surface under it is drawn two levels
// darker first ([grainFloor]); a halo drawn over it picks up its grain.
internal fun DrawScope.drawGrain() = drawRect(grain, blendMode = BlendMode.Plus)

internal fun grainFloor(on: Boolean): ColorFilter? = if (on) floor else null

private const val DEPTH = LEVELS - 1
private const val COLOURS = 3
private const val ROW = 5
private const val OFFSET = 4

private val floor = ColorFilter.colorMatrix(
    ColorMatrix().apply { for (channel in 0 until COLOURS) values[channel * ROW + OFFSET] = -DEPTH.toFloat() }
)

// The sum of two throws of 0, 1 or 2: from 0 to 4, mostly 2.
private val grain: Brush by lazy {
    val random = Random(SEED)
    val pixels = IntArray(TILE * TILE) {
        val level = random.nextInt(LEVELS) + random.nextInt(LEVELS)
        (OPAQUE shl SHIFT_ALPHA) or (level shl SHIFT_RED) or (level shl SHIFT_GREEN) or level
    }
    val noise = createBitmap(TILE, TILE).apply { setPixels(pixels, 0, TILE, 0, 0, TILE, TILE) }.asImageBitmap()
    ShaderBrush(ImageShader(noise, TileMode.Repeated, TileMode.Repeated))
}
