package com.supernova.launcher.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

// The part of the screen the side panels hide: a panel is opaque up to the
// screen's right edge, so what lies under it needs no drawing.
internal class TvCover {

    // How far each panel has yet to slide in, in dp.
    private val panels = mutableStateMapOf<Any, State<Float>>()

    @Composable
    fun Panel(slide: State<Float>) = DisposableEffect(slide) {
        panels[slide] = slide
        onDispose { panels -= slide }
    }

    // Where the panels start, from the screen's left edge.
    val left: Float
        get() = panels.values.minOfOrNull { TvLayout.STAGE_W - TvLayout.PANEL_W + it.value }
            ?: TvLayout.STAGE_W.toFloat()
}

internal val LocalTvCover = staticCompositionLocalOf { TvCover() }

// Leaves out what the panels hide.
internal fun Modifier.under(cover: TvCover): Modifier = drawWithContent {
    val left = cover.left
    if (left >= TvLayout.STAGE_W) drawContent()
    else clipRect(right = left.dp.toPx()) { this@drawWithContent.drawContent() }
}
