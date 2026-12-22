package com.supernova.launcher.tv

import androidx.compose.runtime.Immutable

// Where things sit on the TV home's 960 x 540 dp stage: 58 dp from the sides,
// 28 dp from the top, as Android TV's layout guide asks.
internal object TvLayout {
    const val STAGE_W = 960
    const val STAGE_H = 540
    const val SIDE = 58
    const val TOP = 28
    const val GAP = 16
    const val CORNER = 8

    // The home's rows: the first title under the hero, the cards under each
    // title, and how far the rows rise once a lower row has the focus.
    const val FIRST_ROW_Y = 218
    const val TITLE_TO_CARDS = 40
    const val ROW_GAP = 29
    const val RAISED_ROW_Y = 176

    // Banners are 16:9.
    private const val BANNER_RATIO = 9f / 16f
    fun cardHeight(widthDp: Int) = Math.round(widthDp * BANNER_RATIO)

    // The tile size is the apps' (banners and tiles). What apps publish, films
    // and episodes, keeps the Android 8 TV home's card height whatever it is:
    // 121 dp, a poster 81 dp wide and a 16:9 picture 215.
    private const val PROGRAM_ROW = 121
    fun rowHeight(row: TvRow, cardHeight: Int) = if (row.hasPrograms) PROGRAM_ROW else cardHeight
    fun programWidth(program: TvProgram, height: Int) = Math.round(height * program.ratio)

    // Each row's top, from the rows' heights.
    fun rowTops(heights: List<Int>): List<Int> =
        heights.runningFold(FIRST_ROW_Y) { y, h -> y + TITLE_TO_CARDS + h + ROW_GAP }

    // How far the rows rise for the focused one. A row of apps rises under
    // the dimmed row before it, no further than needed to be seen whole; a
    // row of programs takes the first row's place, under the program's
    // details.
    private const val VISIBLE_BOTTOM = STAGE_H - 24
    fun rise(tops: List<Int>, heights: List<Int>, focused: Int, programs: Boolean): Int = when {
        focused <= 0 -> 0
        programs -> tops[focused] - FIRST_ROW_Y
        else -> maxOf(tops[1] - RAISED_ROW_Y, tops[focused] + TITLE_TO_CARDS + heights[focused] - VISIBLE_BOTTOM)
    }

    // The all-apps grid: banners four to a row, square tiles seven.
    const val GRID_TOP = 112
    const val GRID_BANNER_W = 188
    const val GRID_BANNER_H = 106
    const val GRID_BANNER_GAP = 30
    const val GRID_BANNER_COLUMNS = 4
    const val GRID_SQUARE = 106
    const val GRID_SQUARE_COLUMNS = 7
    const val GRID_PITCH = 22
    const val GRID_SECTION = 36
    const val GRID_SECTION_GAP = 8
    const val GRID_FOCUS_Y = 150

    // The rail style: icons in the rail at 24 dp, the cards from 120 dp, a row
    // under the other with 38 dp between, the focused one at 166 dp. Once a
    // row has slid, its cards go under a clip that starts at 108 dp, so none
    // shows as a sliver beside the rail; before, nothing cuts the first
    // card's ring and halo.
    const val RAIL_X = 24
    const val RAIL_W = 84
    const val RAIL_ICON = 52
    // The icon and the first line of its name (more lines hang below), as one
    // block centred on the row.
    const val RAIL_ITEM_H = 76
    const val RAIL_CLIP_X = 108
    const val RAIL_CARDS_X = 120
    // Text lines up with the icons of the rail; the rows slide right by
    // [RAIL_CONTROLS_SHIFT] to make room for a row's controls.
    const val RAIL_TEXT_X = 40
    // The top bar's right end (search, settings, clock) from the screen's edge.
    const val RAIL_RIGHT = 32
    const val RAIL_CONTROLS_SHIFT = 120
    const val RAIL_CONTROL = 40
    const val RAIL_CONTROL_GAP = 28
    // The button that opens the apps' rows, under the last one.
    const val RAIL_BUTTON_H = 44
    const val RAIL_FIRST_Y = 166
    const val RAIL_ROW_GAP = 38
    const val RAIL_VIEW_TOP = 100
    const val RAIL_INFO_Y = 82

    fun railTops(heights: List<Int>): List<Int> = heights.runningFold(RAIL_FIRST_Y) { y, h -> y + h + RAIL_ROW_GAP }

    // The apps list that slides over the rail style: banners three to a row,
    // square tiles five. Positions start at the list's own corner.
    const val PANEL_W = 600
    const val PANEL_PAD = 44
    // Room above the first row of the list for its halo.
    const val PANEL_GRID_TOP_PAD = 16
    const val PANEL_TOP = 112
    const val PANEL_FOCUS_Y = 100
    private const val PANEL_BANNER_W = 160
    private const val PANEL_BANNER_H = 90
    private const val PANEL_BANNER_COLUMNS = 3
    private const val PANEL_SQUARE = 96
    private const val PANEL_SQUARE_COLUMNS = 5
    private const val PANEL_GAP = 14
    private const val PANEL_SECTION = 34
    private const val PANEL_SECTION_GAP = 10

    // How a block of the list is laid out: the size of a cell, the cells per row.
    private class Block(val w: Int, val h: Int, val columns: Int)

    private val bannerBlock = Block(PANEL_BANNER_W, PANEL_BANNER_H, PANEL_BANNER_COLUMNS)
    private val squareBlock = Block(PANEL_SQUARE, PANEL_SQUARE, PANEL_SQUARE_COLUMNS)

    fun panelGrid(apps: List<TvApp>): Grid {
        val banners = apps.filter { it.banner != null }
        val squares = apps.filter { it.banner == null }
        val cells = ArrayList<Cell>(apps.size)
        var y = 0
        var bannerTitle: Int? = null
        var squareTitle: Int? = null
        if (banners.isNotEmpty()) {
            bannerTitle = y
            y = panelCells(cells, banners, y + PANEL_SECTION, bannerBlock) + PANEL_SECTION_GAP
        }
        if (squares.isNotEmpty()) {
            squareTitle = y
            panelCells(cells, squares, y + PANEL_SECTION, squareBlock)
        }
        return Grid(cells, bannerTitle, squareTitle, banners.size, squares.size)
    }

    // Adds [apps] as cells under [top]; returns where the block ends.
    private fun panelCells(cells: MutableList<Cell>, apps: List<TvApp>, top: Int, block: Block): Int {
        apps.forEachIndexed { i, app ->
            val x = i % block.columns * (block.w + PANEL_GAP)
            cells += Cell(app, x, top + i / block.columns * (block.h + PANEL_GAP), block.w, block.h)
        }
        return top + (apps.size + block.columns - 1) / block.columns * (block.h + PANEL_GAP)
    }

    @Immutable
    data class Cell(val app: TvApp, val x: Int, val y: Int, val w: Int, val h: Int) {
        val extent get() = cardExtent(x, y, w, h)
    }

    @Immutable
    data class Grid(
        val cells: List<Cell>,
        val bannerTitleY: Int?,
        val squareTitleY: Int?,
        val banners: Int,
        val squares: Int
    )

    fun grid(apps: List<TvApp>): Grid {
        val banners = apps.filter { it.banner != null }
        val squares = apps.filter { it.banner == null }
        val cells = ArrayList<Cell>(apps.size)
        var y = 0
        var bannerTitle: Int? = null
        var squareTitle: Int? = null
        if (banners.isNotEmpty()) {
            bannerTitle = y
            y += GRID_SECTION
            banners.forEachIndexed { i, app ->
                val x = SIDE + (i % GRID_BANNER_COLUMNS) * (GRID_BANNER_W + GRID_BANNER_GAP)
                val cy = y + (i / GRID_BANNER_COLUMNS) * (GRID_BANNER_H + GRID_PITCH)
                cells += Cell(app, x, cy, GRID_BANNER_W, GRID_BANNER_H)
            }
            y += (banners.size + GRID_BANNER_COLUMNS - 1) / GRID_BANNER_COLUMNS * (GRID_BANNER_H + GRID_PITCH) +
                GRID_SECTION_GAP
        }
        if (squares.isNotEmpty()) {
            squareTitle = y
            y += GRID_SECTION
            val width = STAGE_W - 2 * SIDE
            val gap = (width - GRID_SQUARE_COLUMNS * GRID_SQUARE) / (GRID_SQUARE_COLUMNS - 1)
            squares.forEachIndexed { i, app ->
                val x = SIDE + (i % GRID_SQUARE_COLUMNS) * (GRID_SQUARE + gap)
                val cy = y + (i / GRID_SQUARE_COLUMNS) * (GRID_SQUARE + GRID_PITCH)
                cells += Cell(app, x, cy, GRID_SQUARE, GRID_SQUARE)
            }
        }
        return Grid(cells, bannerTitle, squareTitle, banners.size, squares.size)
    }

    // The cell an arrow leads to from [from], or null at the grid's edge.
    fun gridStep(cells: List<Cell>, from: Int, dx: Int, dy: Int): Int? {
        val here = cells[from]
        val cx = here.x + here.w / 2f
        val cy = here.y + here.h / 2f
        var best: Int? = null
        var bestScore = Float.MAX_VALUE
        cells.forEachIndexed { i, cell ->
            if (i == from) return@forEachIndexed
            val ox = cell.x + cell.w / 2f - cx
            val oy = cell.y + cell.h / 2f - cy
            val sideways = dx != 0 && (Math.signum(ox).toInt() != dx || Math.abs(oy) > here.h * SAME_LINE)
            val vertical = dy != 0 && Math.signum(oy).toInt() != dy
            if (sideways || vertical) return@forEachIndexed
            val score = if (dx != 0) Math.abs(ox) else Math.abs(oy) * FAR + Math.abs(ox)
            if (score < bestScore) {
                bestScore = score
                best = i
            }
        }
        return best
    }

    private const val SAME_LINE = 0.6f
    private const val FAR = 1000f
}
