package com.supernova.launcher.search

import kotlin.math.abs

// Which keys touch which on a QWERTY keyboard, for the one-wrong-letter
// forgiveness of AppMatcher. Each row is shifted right of the one above it,
// positions counted in quarter keys.
internal object KeyboardNeighbours {

    private const val KEY = 4
    private const val MIDDLE_SHIFT = 1
    private const val BOTTOM_SHIFT = 3
    private val rows = listOf("qwertyuiop" to 0, "asdfghjkl" to MIDDLE_SHIFT, "zxcvbnm" to BOTTOM_SHIFT)

    private val positions: Map<Char, Pair<Int, Int>> = rows.withIndex().flatMap { (row, line) ->
        line.first.withIndex().map { (col, key) -> key to (row to line.second + KEY * col) }
    }.toMap()

    fun beside(a: Char, b: Char): Boolean {
        val from = positions[a]
        val to = positions[b]
        if (from == null || to == null) return false
        val dx = abs(from.second - to.second)
        return if (from.first == to.first) dx == KEY else abs(from.first - to.first) == 1 && dx < KEY
    }
}
