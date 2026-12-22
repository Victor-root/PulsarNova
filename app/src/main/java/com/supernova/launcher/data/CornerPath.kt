package com.supernova.launcher.data

import android.graphics.Path
import android.graphics.RectF

// A rectangle's outline with a radius and a curve style at each corner,
// [TL, TR, BR, BL]. The radii are taken as given, never shrunk to fit, so two
// corners can reach past each other and cross.
object CornerPath {

    // Cubic handle length approximating a quarter circle.
    const val CIRCLE_HANDLE = 0.5523f

    // squircleHandles is how far each corner pulls its handles when it is a
    // Squircle, as a share of the way from a curve's end to the corner.
    fun add(path: Path, bounds: RectF, radii: FloatArray, cuts: List<CornerCut>, squircleHandles: FloatArray) {
        // Current path point (the corner entry A), tracked so each corner can
        // aim its handles from A and B toward the vertex V.
        var ax = bounds.left + radii[TL]
        var ay = bounds.top

        fun lineTo(x: Float, y: Float) {
            path.lineTo(x, y)
            ax = x
            ay = y
        }

        fun corner(vx: Float, vy: Float, bx: Float, by: Float, index: Int) {
            when (cuts[index]) {
                CornerCut.CUT -> path.lineTo(bx, by)
                CornerCut.ROUND, CornerCut.SQUIRCLE -> {
                    val h = if (cuts[index] == CornerCut.ROUND) CIRCLE_HANDLE else squircleHandles[index]
                    path.cubicTo(
                        ax + (vx - ax) * h, ay + (vy - ay) * h,
                        bx + (vx - bx) * h, by + (vy - by) * h,
                        bx, by
                    )
                }
            }
            ax = bx
            ay = by
        }

        path.moveTo(ax, ay)
        lineTo(bounds.right - radii[TR], bounds.top)
        corner(bounds.right, bounds.top, bounds.right, bounds.top + radii[TR], TR)
        lineTo(bounds.right, bounds.bottom - radii[BR])
        corner(bounds.right, bounds.bottom, bounds.right - radii[BR], bounds.bottom, BR)
        lineTo(bounds.left + radii[BL], bounds.bottom)
        corner(bounds.left, bounds.bottom, bounds.left, bounds.bottom - radii[BL], BL)
        lineTo(bounds.left, bounds.top + radii[TL])
        corner(bounds.left, bounds.top, bounds.left + radii[TL], bounds.top, TL)
        path.close()
    }

    const val TL = 0
    const val TR = 1
    const val BR = 2
    const val BL = 3
}
