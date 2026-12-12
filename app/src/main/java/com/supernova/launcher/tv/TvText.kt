package com.supernova.launcher.tv

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit

// A line of text set as the mockup's CSS sets it: a box as tall as the
// style's line height, the text centred in it. (Compose keeps a font's own
// height when the line height asks for less.)
@Composable
internal fun TvText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    BasicText(
        text,
        if (maxLines == 1) modifier.lineBox(style.lineHeight) else modifier,
        style = style, maxLines = maxLines, overflow = overflow
    )
}

private fun Modifier.lineBox(line: TextUnit): Modifier = layout { measurable, constraints ->
    val height = line.roundToPx()
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
}
