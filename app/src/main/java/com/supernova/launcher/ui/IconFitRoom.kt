package com.supernova.launcher.ui

// The room the launcher last laid icons out in, and the one size every
// surface draws an icon at.
//
// An icon is the size its Icon size bar asks for - BASE_DP at that
// percentage. Only the home screen shrinks one, into a cell too small for it
// and its label (fittedIconPx); a surface that follows the desktop's size
// follows the bar.
//
// Settings runs in this process but can't measure the home screen or the
// drawer itself, so the Icon size rows read the room from here; 0 = not laid
// out yet, and no hint.
object IconFitRoom {
    // The icon box at 100%, and the padding between an icon and the edge of
    // its cell, slot or tile: the same on every surface, so the same size
    // leaves the same gap between neighbours wherever it is drawn.
    const val BASE_DP = 48
    const val PADDING_DP = 4

    // A desktop page's canvas, px.
    @Volatile var desktopWidthPx = 0
    @Volatile var desktopHeightPx = 0
    // The page around it, its padding (desktopPadding prefs) included, px:
    // what the Home screen page's preview lays its own page out in.
    @Volatile var pageWidthPx = 0
    @Volatile var pageHeightPx = 0

    // The drawer grid's list height, px, without its padding.
    @Volatile var drawerHeightPx = 0

    // Whether a desktop icon `boxPx` square with `labelPx` of label under it is
    // held below its size by a `cellW` x `cellH` cell (cellSize).
    fun desktopFitted(cellW: Int, cellH: Int, boxPx: Int, labelPx: Int): Boolean =
        fittedIconPx(cellW, cellH, boxPx, labelPx) < boxPx

    // A desktop cell of a `cols` x `rows` grid as the launcher last laid its
    // pages out, or null before it has.
    fun desktopCell(cols: Int, rows: Int): Pair<Int, Int>? {
        val width = desktopWidthPx
        val height = desktopHeightPx
        if (width <= 0 || height <= 0) return null
        return cellSize(width, cols) to cellSize(height, rows)
    }

    // Whether a drawer icon `iconPx` square is held below its size: by a
    // tile `tileWidthPx` wide less its `sidePaddingPx` either side, or by a
    // `rowPx` row (0 = rows at the tile's height) too short for it. The
    // label is not in it, as on the desktop.
    fun drawerFitted(tileWidthPx: Int, sidePaddingPx: Int, rowPx: Int, iconPx: Int): Boolean {
        val room = tileWidthPx - sidePaddingPx * 2
        if (tileWidthPx > 0 && room in 1 until iconPx) return true
        return rowPx > 0 && iconPx > rowPx
    }
}
