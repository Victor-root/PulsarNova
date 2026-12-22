// The TV home's design tokens: colours, sizes and type, as numbers.
@file:Suppress("MagicNumber")

package com.supernova.launcher.tv

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.supernova.launcher.R

// The TV home's look: a dark ground, the logo's red, Space Grotesk for titles
// and Inter for the rest (both shipped in res/font, OFL).
internal object TvTheme {

    val ground = Color(0xFF0D0A0B)
    val surface = Color(0xFF1C1416)
    // The rail style's apps list.
    val panel = Color(0xFF140E10)
    val text = Color(0xFFF7EFF1)
    val muted = Color(0xFFB9A9AE)
    val accent = Color(0xFFFF5A5F)

    // A focused row or button: a light pill with dark ink.
    val focusFill = Color(0xFFF4EAEC)
    val focusInk = Color(0xFF151011)
    val focusMuted = Color(0xFF4D4044)

    // A card's face when it has no picture of its own.
    val cardTop = Color(0xFF2A2124)
    val cardBottom = Color(0xFF191214)

    // The rail's icons: glass, and the logo's red for the row in use.
    val glassBrush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.05f)))
    val logoBrush = Brush.linearGradient(listOf(Color(0xFFFF3B3B), Color(0xFF8B0A1A)))

    val faint = Color.White.copy(alpha = 0.05f)
    val faint6 = Color.White.copy(alpha = 0.06f)
    val faint8 = Color.White.copy(alpha = 0.08f)
    // Over what a side panel leaves in sight.
    val dim = Color(0xFF050304)
    val switchOff = Color(0xFF5A4A4F)
    val good = Color(0xFF57D68C)
    val goodInk = Color(0xFF08210F)
    val warn = Color(0xFFFFB84D)

    // The logo's gradient, from its top left corner to its bottom right one.
    val logoStart = Color(0xFFFF3B3B)
    val logoEnd = Color(0xFF8B0A1A)

    // A brisk start and a long, soft landing: every move of the TV home.
    val ease = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
    fun <T> move(ms: Int): FiniteAnimationSpec<T> = tween(ms, easing = ease)

    private fun inter(weight: Int) = Font(
        R.font.inter, FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight))
    )

    private fun grotesk(weight: Int) = Font(
        R.font.space_grotesk, FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight))
    )

    private const val REGULAR = 400
    private const val MEDIUM = 500
    private const val SEMIBOLD = 600
    private const val BOLD = 700

    val body = FontFamily(inter(REGULAR), inter(MEDIUM), inter(SEMIBOLD))
    val display = FontFamily(grotesk(MEDIUM), grotesk(SEMIBOLD), grotesk(BOLD))

    private fun style(family: FontFamily, weight: Int, size: Int, line: Int? = null) = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight(weight),
        fontSize = size.sp,
        lineHeight = (line ?: size).sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        color = text
    )

    val brand = style(display, BOLD, 20, 24)
    val clock = style(display, BOLD, 24, 24)
    val date = style(body, MEDIUM, 12, 16).copy(color = muted)
    val heroName = style(display, BOLD, 40, 44).copy(letterSpacing = (-0.01).em)
    val heroMeta = style(body, REGULAR, 15, 22).copy(color = muted)
    val railTitle = style(display, BOLD, 26, 30).copy(letterSpacing = (-0.01).em)
    val railMeta = style(body, REGULAR, 13, 18).copy(color = muted)
    val railName = style(body, SEMIBOLD, 12, 14).copy(color = muted)
    val railSub = style(body, REGULAR, 11, 13).copy(color = muted.copy(alpha = 0.8f))
    val panelTitle = style(display, BOLD, 24, 28)
    val heroDescription = style(body, REGULAR, 13, 19).copy(color = muted.copy(alpha = 0.85f))
    val keyHint = style(body, MEDIUM, 13, 18).copy(color = muted)
    val rowTitle = style(display, SEMIBOLD, 16, 20).copy(color = text.copy(alpha = 0.9f))
    val cardName = style(body, SEMIBOLD, 14, 18).copy(color = Color.White)
    val screenTitle = style(display, BOLD, 28, 32)
    val screenSub = style(body, REGULAR, 14, 20).copy(color = muted)
    val search = style(body, MEDIUM, 14, 20).copy(color = muted)
    val section = style(body, SEMIBOLD, 13, 18).copy(letterSpacing = 0.06.em, color = muted)
    val panelName = style(display, BOLD, 20, 24)
    val panelSub = style(body, REGULAR, 13, 18).copy(color = muted)
    val menuItem = style(body, MEDIUM, 16, 20)
    val prefHead = style(body, SEMIBOLD, 12, 16).copy(letterSpacing = 0.1.em, color = muted)
    val prefName = style(body, SEMIBOLD, 16, 20)
    val prefNote = style(body, REGULAR, 12, 14).copy(color = muted)
    val prefValue = style(body, SEMIBOLD, 15, 20)
    val methodName = style(body, SEMIBOLD, 17, 22)
    val methodNote = style(body, REGULAR, 13, 18).copy(color = muted)
    val stepsTitle = style(display, BOLD, 18, 22)
    val step = style(body, REGULAR, 14, 20).copy(color = muted)
    val status = style(body, SEMIBOLD, 13, 18)
    val command = TextStyle(
        fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp, color = Color(0xFFE6D9DC)
    )
    val noticeApp = style(body, MEDIUM, 12, 16).copy(color = muted)
    val noticeTitle = style(body, SEMIBOLD, 15, 20)
    val noticeText = style(body, REGULAR, 13, 18).copy(color = muted)
    val badge = style(body, SEMIBOLD, 10, 12).copy(color = Color.White)
    val toast = style(body, SEMIBOLD, 14, 20).copy(color = focusInk)
}
