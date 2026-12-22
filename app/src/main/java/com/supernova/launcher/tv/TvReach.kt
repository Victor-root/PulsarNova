package com.supernova.launcher.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay

private const val STEP = 0.125f

// How far past the screen, in screens, a row or a list has its cards ready.
// At first it has only the ones in sight, so it shows at once; the others
// follow a few at each frame, [after] what brings it on screen.
@Composable
internal fun rememberReach(after: Int = 0): State<Float> = produceState(0f) {
    delay(after.toLong())
    while (value < 1f) {
        withFrameNanos { }
        value += STEP
    }
}

// Whether something at [at] on a screen [screen] long is in sight, or within
// [reach] of it.
internal fun near(at: Int, screen: Int, reach: Float): Boolean =
    at >= -screen * reach && at <= screen * (1 + reach)
