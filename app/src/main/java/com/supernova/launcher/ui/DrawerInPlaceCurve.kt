package com.supernova.launcher.ui

import kotlin.math.pow

// The drawer's Zoom and Fade as functions of open progress, which runs evenly
// over time: 0 is closed, 1 is open. Measured frame by frame (2026-12-22,
// a 60 Hz recording of an open and a close over a plain wallpaper): the
// desktop's icons go fast at first, the drawer's own come in over the whole
// time, or early and from in front of the screen for Zoom, and the drawer's
// background follows late. A close holds the background until the end, so
// the two ways are not one curve backwards.
object DrawerInPlaceCurve {
    const val OPEN_MS = 330L
    const val CLOSE_MS = 310L

    private const val HOME_POWER = 5f

    // Fade in: near even, quicker towards the end.
    private const val FADE_EVEN = 0.65f
    private const val FADE_QUICK = 0.35f

    private const val ZOOM_IN_POWER = 3f
    private const val ZOOM_OUT_POWER = 2.5f
    private const val BACKGROUND_OUT_POWER = 4.3f

    // How far past its size a zoom starts: a fast part and a slow one.
    private const val NEAR_SLOW = 0.59f
    private const val NEAR_SLOW_POWER = 3f
    private const val NEAR_FAST = 1.2f
    private const val NEAR_FAST_POWER = 12f

    // A zoom out leaves towards the screen, easing a little.
    private const val AWAY = 3.2f
    private const val AWAY_EASE = 0.65f

    fun homeAlpha(progress: Float): Float = (1f - progress.coerceIn(0f, 1f)).pow(HOME_POWER)

    fun contentAlpha(progress: Float, leaving: Boolean, zoom: Boolean): Float {
        val p = progress.coerceIn(0f, 1f)
        return when {
            zoom && leaving -> p.pow(ZOOM_OUT_POWER)
            zoom -> 1f - (1f - p).pow(ZOOM_IN_POWER)
            leaving -> p
            else -> fadeIn(p)
        }
    }

    // The drawer's background, over the opacity its colour has.
    fun backgroundAlpha(progress: Float, leaving: Boolean): Float {
        val p = progress.coerceIn(0f, 1f)
        return if (leaving) 1f - (1f - p).pow(BACKGROUND_OUT_POWER) else fadeIn(p).pow(2)
    }

    fun scale(progress: Float, leaving: Boolean): Float {
        val left = 1f - progress.coerceIn(0f, 1f)
        return if (leaving) {
            1f + left * (AWAY - AWAY_EASE * left)
        } else {
            1f + NEAR_SLOW * left.pow(NEAR_SLOW_POWER) + NEAR_FAST * left.pow(NEAR_FAST_POWER)
        }
    }

    private fun fadeIn(p: Float): Float = p * (FADE_EVEN + FADE_QUICK * p)
}
