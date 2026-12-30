package com.supernova.launcher.tv

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign

// Where the cards of the recent apps sit on the 960 x 540 dp stage, by how
// far each is from the focused one, in cards.
internal object TvRecentsLayout {

    const val CARD_W = 368
    const val CARD_H = 207
    // The middle of the cards.
    const val CARDS_Y = 268
    private const val SIDE_SCALE = 0.74f
    private const val SIDE_ALPHA = 0.62f
    private const val GAP = 30f
    private const val SIDE_W = CARD_W * SIDE_SCALE

    fun scale(away: Float): Float = 1f - (1f - SIDE_SCALE) * min(abs(away), 1f)

    fun alpha(away: Float): Float = 1f - (1f - SIDE_ALPHA) * min(abs(away), 1f)

    // From the middle of the screen to the middle of the card.
    fun offset(away: Float): Float {
        val first = min(abs(away), 1f) * (CARD_W / 2f + GAP + SIDE_W / 2f)
        val others = (abs(away) - 1f).coerceAtLeast(0f) * (SIDE_W + GAP)
        return sign(away) * (first + others)
    }

    // Whether any of the card shows.
    fun inSight(away: Float): Boolean =
        abs(offset(away)) - scale(away) * CARD_W / 2f < TvLayout.STAGE_W / 2f
}
