package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import com.supernova.launcher.R

// The home is laid out on a 960 x 540 dp stage, the size Android TV gives a
// 1080p or 4K screen; a TV that reports another size gets it scaled to fit.
@Composable
internal fun TvStage(content: @Composable BoxScope.() -> Unit) {
    val density = LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(TvTheme.ground)) {
        val scale = minOf(maxWidth.value / TvLayout.STAGE_W, maxHeight.value / TvLayout.STAGE_H)
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            Box(Modifier.align(Alignment.Center).requiredSize(TvLayout.STAGE_W.dp, TvLayout.STAGE_H.dp), content = content)
        }
    }
}

// Something placed at its spot on the stage.
internal fun Modifier.at(x: Int, y: Int): Modifier = offset(x.dp, y.dp)

// The focus ring: 3 dp of white just outside the shape, as tv-material draws it.
internal fun Modifier.focusRing(alpha: () -> Float, corner: Dp, color: Color = Color.White): Modifier =
    drawBehind {
        val a = alpha()
        if (a <= 0f) return@drawBehind
        val ring = 3.dp.toPx()
        drawRoundRect(
            color = color.copy(alpha = a),
            topLeft = Offset(-ring, -ring),
            size = Size(size.width + 2 * ring, size.height + 2 * ring),
            cornerRadius = CornerRadius(corner.toPx() + ring)
        )
    }

private const val FOCUS_SCALE = 1.1f
private const val FOCUS_MS = 220
private const val GLOW_ALPHA = 0.6f

// A card of the home's rows or the all-apps grid: the app's banner, or a
// square tile from its icon, growing and glowing in the app's colour when
// focused.
@Composable
internal fun TvCard(
    app: TvApp?,
    width: Int,
    height: Int,
    focused: Boolean,
    glow: Color,
    modifier: Modifier = Modifier,
    ringColor: Color = Color.White
) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(FOCUS_MS), label = "lift")
    val shape = RoundedCornerShape(TvLayout.CORNER.dp)
    Box(
        modifier
            .zIndex(if (focused) 1f else 0f)
            .size(width.dp, height.dp)
            .graphicsLayer {
                val s = 1f + (FOCUS_SCALE - 1f) * lift
                scaleX = s
                scaleY = s
            }
            .dropShadow(shape) {
                radius = 32.dp.toPx()
                offset = Offset(0f, 14.dp.toPx())
                color = glow
                alpha = GLOW_ALPHA * lift
            }
            .focusRing({ lift }, TvLayout.CORNER.dp, ringColor)
    ) {
        Box(Modifier.fillMaxSize().clip(shape)) {
            when {
                app == null -> SeeAllFace()
                app.banner != null -> Image(
                    app.banner, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                )
                else -> SquareFace(app)
            }
        }
    }
}

@Composable
private fun SquareFace(app: TvApp) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFF2A2124), Color(0xFF191214)))
        )
    ) {
        Image(
            app.icon, null,
            Modifier.align(Alignment.Center).offset(y = (-12).dp).size(50.dp).clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop
        )
        TvText(
            app.label, Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 9.dp),
            style = TvTheme.cardName.copy(fontSize = 12.sp, shadow = textShadow),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        TvText(
            stringResource(R.string.tv_phone_tag).uppercase(),
            Modifier.align(Alignment.TopEnd).padding(7.dp)
                .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp),
            style = TvTheme.tag
        )
    }
}

@Composable
private fun SeeAllFace() {
    Box(Modifier.fillMaxSize().background(Color(0xFF2A2124))) {
        Image(
            painterResource(R.drawable.ic_tv_apps), null,
            Modifier.align(Alignment.Center).size(44.dp),
            colorFilter = ColorFilter.tint(Color.White)
        )
        TvText(
            stringResource(R.string.tv_see_all),
            Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 10.dp, bottom = 9.dp),
            style = TvTheme.cardName.copy(shadow = textShadow), maxLines = 1
        )
    }
}

internal val textShadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 2f), 8f)

// A Tabler glyph in a colour.
@Composable
internal fun TvIcon(res: Int, size: Dp, tint: Color, modifier: Modifier = Modifier) {
    Image(painterResource(res), null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

// A round button of the top bar: search, settings.
@Composable
internal fun TvRoundButton(res: Int, focused: Boolean, label: String, modifier: Modifier = Modifier) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(200), label = "button")
    val fill by animateColorAsState(if (focused) Color.White else TvTheme.faint8, label = "fill")
    val ink by animateColorAsState(if (focused) Color(0xFF111111) else TvTheme.text, label = "ink")
    Box(
        modifier
            .size(40.dp)
            .graphicsLayer {
                val s = 1f + 0.1f * lift
                scaleX = s
                scaleY = s
            }
            .background(fill, RoundedCornerShape(20.dp))
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { TvIcon(res, 24.dp, ink) }
}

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
