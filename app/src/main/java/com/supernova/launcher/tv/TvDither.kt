package com.supernova.launcher.tv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import kotlin.random.Random

private const val TILE = 256
private const val LEVELS = 3
private const val OPAQUE = 0xFF
private const val SHIFT_RED = 16
private const val SHIFT_GREEN = 8
private const val SHIFT_ALPHA = 24
private const val SEED = 7

// A slow gradient in 8 bits shows a line at each step, and the halos and
// shadows over it as well, bright on a TV set high in brightness. A grain of
// one or two levels, up and down, over the background hides them.
@Composable
internal fun TvGrain() {
    val up = remember { noise(SEED) }
    val down = remember { noise(SEED + 1) }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(tiled(up), blendMode = BlendMode.Plus)
        drawRect(tiled(down), blendMode = BlendMode.Difference)
    }
}

private fun tiled(noise: ImageBitmap): Brush = ShaderBrush(ImageShader(noise, TileMode.Repeated, TileMode.Repeated))

private fun noise(seed: Int): ImageBitmap {
    val random = Random(seed)
    val pixels = IntArray(TILE * TILE) {
        val level = random.nextInt(LEVELS)
        (OPAQUE shl SHIFT_ALPHA) or (level shl SHIFT_RED) or (level shl SHIFT_GREEN) or level
    }
    return createBitmap(TILE, TILE).apply { setPixels(pixels, 0, TILE, 0, 0, TILE, TILE) }.asImageBitmap()
}
