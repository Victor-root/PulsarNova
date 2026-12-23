package com.supernova.launcher.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay

private const val PER_FRAME = 2

// Of the cards [near] the screen, by index, the ones to have now: those in
// sight at once, so a list shows without delay and keeps up with a move, the
// others two at each frame, once [after] ms have brought the list on screen.
// A whole row made in one frame is a jolt on an old TV box.
@Composable
internal fun rememberReady(near: List<Int>, after: Int = 0, inSight: (Int) -> Boolean): List<Int> {
    val ready = remember { Ready() }
    val shown = near.filter { ready.has(it) || inSight(it) }
    ready.cards = shown.toSet()
    LaunchedEffect(near) {
        if (!ready.settled) delay(after.toLong())
        ready.settled = true
        while (ready.cards.size < near.size) {
            withFrameNanos { }
            ready.add(near.filterNot { it in ready.cards }.take(PER_FRAME))
        }
    }
    return shown
}

private class Ready {
    var cards = emptySet<Int>()
    var settled = false
    private var added by mutableIntStateOf(0)

    fun has(card: Int) = added >= 0 && card in cards

    fun add(more: List<Int>) {
        cards = cards + more
        added++
    }
}

// Whether something at [at] on a screen [screen] long is in sight, or within
// [reach] screens of it.
internal fun near(at: Int, screen: Int, reach: Int = 0): Boolean =
    at >= -screen * reach && at <= screen * (1 + reach)
