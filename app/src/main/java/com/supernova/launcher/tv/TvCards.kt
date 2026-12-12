package com.supernova.launcher.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.supernova.launcher.R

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
    ringColor: Color = Color.White,
    add: Boolean = false
) {
    TvCardFrame(width, height, focused, glow, modifier, ringColor) {
        when {
            app == null -> if (add) AddFace() else SeeAllFace()
            app.banner != null -> Image(app.banner, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else -> SquareFace(app)
        }
    }
}

// What every card shares: its size, rounded corners, and the growth, glow
// and ring of the focus.
@Composable
internal fun TvCardFrame(
    width: Int,
    height: Int,
    focused: Boolean,
    glow: Color,
    modifier: Modifier = Modifier,
    ringColor: Color = Color.White,
    face: @Composable BoxScope.() -> Unit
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
        Box(Modifier.fillMaxSize().clip(shape), content = face)
    }
}

// The dark face of a card with no picture of its own.
internal val blankFace = Brush.linearGradient(listOf(TvTheme.cardTop, TvTheme.cardBottom))

@Composable
private fun SquareFace(app: TvApp) {
    Box(Modifier.fillMaxSize().background(blankFace)) {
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

// The favourites' last card, drawn as an empty spot: it opens the apps list.
@Composable
private fun AddFace() {
    val dash = 2.dp
    Box(
        Modifier.fillMaxSize().background(TvTheme.ground).background(Color.White.copy(alpha = ADD_FILL)).drawBehind {
            drawRoundRect(
                Color.White.copy(alpha = ADD_DASH),
                topLeft = Offset(dash.toPx() / 2, dash.toPx() / 2),
                size = Size(size.width - dash.toPx(), size.height - dash.toPx()),
                cornerRadius = CornerRadius(TvLayout.CORNER.dp.toPx()),
                style = Stroke(dash.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH_ON, DASH_OFF)))
            )
        }
    ) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            TvIcon(R.drawable.ic_tv_add, 30.dp, TvTheme.muted)
            Spacer(Modifier.height(4.dp))
            TvText(stringResource(R.string.tv_add_app), style = TvTheme.keyHint)
        }
    }
}

private const val ADD_FILL = 0.07f
private const val ADD_DASH = 0.25f
private const val DASH_ON = 14f
private const val DASH_OFF = 10f

@Composable
private fun SeeAllFace() {
    Box(Modifier.fillMaxSize().background(TvTheme.cardTop)) {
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

// The mockup's text-shadow on card names: 0 1px 4px at half black.
private const val TEXT_SHADOW_ALPHA = 0.5f
private const val TEXT_SHADOW_Y = 2f
private const val TEXT_SHADOW_BLUR = 8f
internal val textShadow = androidx.compose.ui.graphics.Shadow(
    Color.Black.copy(alpha = TEXT_SHADOW_ALPHA), Offset(0f, TEXT_SHADOW_Y), TEXT_SHADOW_BLUR
)


// The search field of the rail style's top bar: a pill that opens the apps
// list with the keyboard.
@Composable
internal fun TvSearchPill(focused: Boolean, modifier: Modifier = Modifier) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(PILL_MS), label = "pill")
    val fill by animateColorAsState(if (focused) Color.White else TvTheme.faint8, label = "pillFill")
    val ink by animateColorAsState(if (focused) Color(0xFF111111) else TvTheme.muted, label = "pillInk")
    Row(
        modifier.height(40.dp)
            .graphicsLayer {
                val s = 1f + PILL_GROW * lift
                scaleX = s
                scaleY = s
            }
            .background(fill, RoundedCornerShape(20.dp))
            .padding(start = 14.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TvIcon(R.drawable.ic_tv_search, 20.dp, ink)
        Spacer(Modifier.width(10.dp))
        TvText(stringResource(R.string.tv_search_hint), style = TvTheme.search.copy(color = ink))
    }
}

private const val PILL_MS = 200
private const val PILL_GROW = 0.08f
