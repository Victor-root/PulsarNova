package com.supernova.launcher.ui

import kotlin.math.abs

// The arithmetic behind moving an app inside an open folder
// (FolderReorderDrag), kept free of views so it can be tested.
internal object FolderReorderMath {

    // A laid-out member tile: its adapter position and its bounds on screen.
    data class Slot(val position: Int, val left: Float, val top: Float, val right: Float, val bottom: Float)

    // One entry taken from `from` and put back at `to`, everything between
    // shifting one place toward the gap it left.
    fun <T> moved(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices || to !in list.indices || from == to) return list
        return list.toMutableList().apply { add(to, removeAt(from)) }
    }

    // The slot a finger at (x, y) aims at. Grids fill row by row (a paged
    // one too, page by page), so the row is found first and the place in it
    // second: a finger in the empty end of the last row aims at the last app,
    // not at the one above it. Tiles in a row can differ in height (a label
    // wrapping to two lines), so each row counts as tall as its tallest tile.
    // Only tiles centred inside [0, width) count: a paged grid lays out the
    // page beside the one in view too, and a finger under the short last row
    // of a page must not aim at a fuller row of the page next to it. -1 with
    // no slots.
    fun targetSlot(slots: List<Slot>, x: Float, y: Float, width: Float = Float.POSITIVE_INFINITY): Int {
        val shown = slots.filter { (it.left + it.right) / 2f in 0f..<width }.ifEmpty { slots }
        if (shown.isEmpty()) return -1
        val bands = shown.groupBy { it.top }.mapValues { (_, row) -> row.maxOf { it.bottom } }
        return shown.minWith(
            compareBy<Slot>(
                { gap(y, it.top, bands.getValue(it.top)) },
                { gap(x, it.left, it.right) },
                { it.position }
            )
        ).position
    }

    // How far v lies outside [start, end); 0 inside.
    private fun gap(v: Float, start: Float, end: Float): Float = when {
        v < start -> start - v
        v >= end -> v - end
        else -> 0f
    }

    // The end band the finger sits in, on a grid that turns its pages there:
    // -1 the start, 1 the end, 0 neither. pos, start and end lie along the way
    // the pages go. A grid too short for both bands has none.
    fun edgeSide(pos: Float, start: Float, end: Float, band: Float): Int = when {
        band <= 0f || end - start <= band * 2 -> 0
        pos < start + band -> -1
        pos > end - band -> 1
        else -> 0
    }
}
