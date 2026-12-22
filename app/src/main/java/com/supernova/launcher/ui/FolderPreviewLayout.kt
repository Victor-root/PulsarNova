package com.supernova.launcher.ui

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Where a folder's preview puts its apps, each style as measured on the
// launcher it follows. A slot is one app's circle: which app, its centre off
// the plate's and its size, all in shares of the plate's width. The slots
// come in the order they are drawn, the one on top last.
@Suppress("MagicNumber")
object FolderPreviewLayout {

    data class Slot(val app: Int, val x: Float, val y: Float, val size: Float)

    // How many apps a style can show.
    fun capacity(style: FolderPreviewStyle): Int = when (style) {
        FolderPreviewStyle.GRID -> TILED
        FolderPreviewStyle.RADIAL -> RING
        FolderPreviewStyle.RADIAL_DENSE, FolderPreviewStyle.GRID_3X3 -> DENSE
        FolderPreviewStyle.STACK, FolderPreviewStyle.FAN, FolderPreviewStyle.LINE -> OVERLAPPED
    }

    // members: how many apps the folder holds, shown or not.
    fun slots(style: FolderPreviewStyle, members: Int): List<Slot> {
        val shown = members.coerceAtMost(capacity(style))
        return when {
            shown == 0 -> emptyList()
            shown == 1 && style !in OVERLAPPING -> listOf(Slot(0, 0f, 0f, RING_SIZES.first()))
            else -> when (style) {
                FolderPreviewStyle.GRID ->
                    if (shown < TILED) ring(shown, GRID_RADII) else tiles(shown, 2, TILE_STEP, TILE_SIZE)
                FolderPreviewStyle.GRID_3X3 ->
                    if (shown <= TILED) {
                        tiles(shown, 2, WIDE_TILE_STEP, WIDE_TILE_SIZE)
                    } else {
                        tiles(shown, 3, SMALL_TILE_STEP, SMALL_TILE_SIZE)
                    }
                FolderPreviewStyle.RADIAL -> ring(shown, RADIAL_RADII)
                FolderPreviewStyle.RADIAL_DENSE -> ring(shown, DENSE_RADII)
                FolderPreviewStyle.STACK -> overlapped(STACK, members)
                FolderPreviewStyle.FAN -> overlapped(FAN, members)
                FolderPreviewStyle.LINE -> overlapped(LINE, members)
            }
        }
    }

    private fun tiles(shown: Int, side: Int, step: Float, size: Float): List<Slot> {
        val middle = (side - 1) / 2f
        return List(shown) { Slot(it, (it % side - middle) * step, (it / side - middle) * step, size) }
    }

    // The apps in reading order on a circle. From seven on the middle row's
    // second takes the centre, the others stay round it.
    private fun ring(shown: Int, radii: List<Float>): List<Slot> {
        val angles = RING_ANGLES[shown - 2]
        val radius = radii[shown - 2]
        val size = RING_SIZES[shown - 1]
        val around = angles.map { it * PI.toFloat() / HALF_TURN }.map { cos(it) * radius to sin(it) * radius }
        val places = if (shown < CENTRED_FROM) {
            around
        } else {
            around.take(CENTRE_APP) + (0f to 0f) + around.drop(CENTRE_APP)
        }
        val nudge = if (shown in NUDGED) NUDGE else 0f
        return places.mapIndexed { app, (x, y) -> Slot(app, x + nudge, y + nudge, size) }
    }

    // Three places, front to back. A folder of up to four apps has its first
    // in the middle one, a larger one lays them out in order.
    private fun overlapped(places: Overlap, members: Int): List<Slot> {
        val apps = when {
            members == 1 -> places.alone
            members == 2 -> places.pair
            members <= TILED -> places.few
            else -> places.many
        }
        return places.spots.mapIndexedNotNull { at, spot -> apps[at]?.let { spot.copy(app = it) } }.reversed()
    }

    private class Overlap(
        val spots: List<Slot>,
        val alone: List<Int?>,
        val pair: List<Int?>,
        val few: List<Int?>,
        val many: List<Int?>
    )

    private const val OVERLAPPED = 3
    private const val TILED = 4
    private const val RING = 5
    private const val DENSE = 9
    private const val CENTRED_FROM = 7
    private const val CENTRE_APP = 4
    private const val HALF_TURN = 180f

    // Seven and eight sit a hair up and left of the middle.
    private val NUDGED = 7..8
    private const val NUDGE = -0.015f

    private const val TILE_STEP = 0.51f
    private const val TILE_SIZE = 0.392f
    private const val WIDE_TILE_STEP = 0.5f
    private const val WIDE_TILE_SIZE = 0.426f
    private const val SMALL_TILE_STEP = 0.335f
    private const val SMALL_TILE_SIZE = 0.265f

    private val OVERLAPPING = setOf(FolderPreviewStyle.STACK, FolderPreviewStyle.FAN, FolderPreviewStyle.LINE)

    // By how many apps show, from one.
    private val RING_SIZES = listOf(0.457f, 0.457f, 0.457f, 0.393f, 0.356f, 0.32f, 0.293f, 0.265f, 0.265f)

    // From two apps; degrees clockwise from the right, the centre one left out.
    private val RING_ANGLES = listOf(
        listOf(180f, 0f),
        listOf(-90f, 30f, 150f),
        listOf(-90f, 0f, 180f, 90f),
        listOf(198f, -90f, -18f, 126f, 54f),
        listOf(210f, -90f, -30f, 150f, 90f, 30f),
        listOf(210f, -90f, -30f, 150f, 30f, 90f),
        listOf(218.6f, -90f, -38.6f, 167.1f, 12.9f, 115.7f, 64.3f),
        listOf(225f, -90f, -45f, 180f, 0f, 135f, 90f, 45f)
    )
    private val GRID_RADII = listOf(0.289f, 0.322f)
    private val RADIAL_RADII = listOf(0.289f, 0.311f, 0.337f, 0.357f)
    private val DENSE_RADII = listOf(0.289f, 0.297f, 0.309f, 0.319f, 0.33f, 0.33f, 0.341f, 0.351f)

    private val STACK = Overlap(
        spots = listOf(
            Slot(0, -0.081f, 0.168f, 0.709f), Slot(0, 0.061f, -0.036f, 0.631f), Slot(0, 0.175f, -0.207f, 0.546f)
        ),
        alone = listOf(0, null, null), pair = listOf(0, 1, null), few = listOf(2, 0, 1), many = listOf(0, 1, 2)
    )
    private val LINE = Overlap(
        spots = listOf(
            Slot(0, 0f, 0.184f, 0.716f), Slot(0, 0f, -0.033f, 0.633f), Slot(0, 0f, -0.273f, 0.541f)
        ),
        alone = listOf(0, null, null), pair = listOf(0, 1, null), few = listOf(2, 0, 1), many = listOf(0, 1, 2)
    )
    private val FAN = Overlap(
        spots = listOf(Slot(0, 0f, 0f, 0.6f), Slot(0, 0.274f, 0f, 0.48f), Slot(0, -0.274f, 0f, 0.48f)),
        alone = listOf(0, null, null), pair = listOf(0, 1, null), few = listOf(0, 1, 2), many = listOf(1, 2, 0)
    )
}
