package com.supernova.launcher.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale

private const val COME_MS = 260

// The home coming in after a wait for a second press (TvHomeKey): Android has
// played its own move by then, so it fades in here, over the picture of the
// app it takes the place of.
@Composable
internal fun TvComing(key: TvHomeKey?, home: @Composable (Modifier) -> Unit) {
    if (key == null) return home(Modifier)
    key.replaced?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    val shown = animateFloatAsState(
        if (key.unseen) 0f else 1f, if (key.unseen) snap() else TvTheme.move(COME_MS), label = "come",
        finishedListener = { if (it == 1f) key.come() }
    )
    home(Modifier.graphicsLayer { alpha = shown.value })
}
