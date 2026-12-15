package com.supernova.launcher.tv

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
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
// levels, up and down, over an opaque surface hides them. The surface and
// its grain are drawn once into a layer the screen keeps, so the grain costs
// nothing while the focus moves; a halo drawn over it picks up its grain.
internal fun Modifier.grained(on: Boolean): Modifier = if (!on) this else this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(Grain.up, blendMode = BlendMode.Plus)
        drawRect(Grain.down, blendMode = BlendMode.Difference)
    }

private object Grain {
    val up: Brush by lazy { tiled(noise(SEED)) }
    val down: Brush by lazy { tiled(noise(SEED + 1)) }

    private fun tiled(noise: ImageBitmap): Brush =
        ShaderBrush(ImageShader(noise, TileMode.Repeated, TileMode.Repeated))

    private fun noise(seed: Int): ImageBitmap {
        val random = Random(seed)
        val pixels = IntArray(TILE * TILE) {
            val level = random.nextInt(LEVELS)
            (OPAQUE shl SHIFT_ALPHA) or (level shl SHIFT_RED) or (level shl SHIFT_GREEN) or level
        }
        return createBitmap(TILE, TILE).apply { setPixels(pixels, 0, TILE, 0, 0, TILE, TILE) }.asImageBitmap()
    }
}
