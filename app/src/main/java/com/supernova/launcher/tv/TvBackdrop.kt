package com.supernova.launcher.tv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

private const val FADE_MS = 450

// Behind the home: the selected app's colours and a blurred copy of its
// banner, on the right, fading into the dark ground under a scrim that keeps
// the text readable. Plain, it is the dark ground alone. The pictures come
// ready painted (TvBackdropArt); a new one fades in over the last.
@Composable
internal fun TvBackdrop(image: ImageBitmap?, grain: Boolean) {
    val fade = remember { BackdropFade() }
    LaunchedEffect(image) { if (image != null) fade.to(image) }
    // A layer of its own, so a fade redraws the backdrop alone.
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        with(fade) { draw(grain) }
        if (grain) drawGrain()
    }
}

private class BackdropFade {
    private var last by mutableStateOf<ImageBitmap?>(null)
    private var next by mutableStateOf<ImageBitmap?>(null)
    private val progress = Animatable(0f)

    // Called again before a fade ends, it starts from what is on screen.
    suspend fun to(image: ImageBitmap) {
        next?.let { last = TvBackdropArt.mixed(last, it, progress.value) }
        next = null
        progress.snapTo(0f)
        next = image
        progress.animateTo(1f, tween(FADE_MS))
        last = image
        next = null
    }

    fun DrawScope.draw(grain: Boolean) {
        val from = last
        val to = next
        if (from != null) stretched(from, 1f, grain) else drawRect(TvTheme.ground, colorFilter = grainFloor(grain))
        if (to != null) stretched(to, progress.value, grain)
    }

    private fun DrawScope.stretched(image: ImageBitmap, alpha: Float, grain: Boolean) = drawImage(
        image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        alpha = alpha, colorFilter = grainFloor(grain)
    )
}
