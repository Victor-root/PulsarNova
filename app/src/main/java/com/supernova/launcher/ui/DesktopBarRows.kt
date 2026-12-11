package com.supernova.launcher.ui

// The home search bar's buttons as its settings page lists them, one row each,
// ticked or not, in the order the user gave them.
object DesktopBarRows {

    // The home bar's rows in the order its page lists them until they are
    // moved: the buttons the bar draws left to right, ticked ones in this order.
    val DEFAULT = listOf(
        SearchBarChip.ASSISTANT, SearchBarChip.VOICE, SearchBarChip.PLAY_STORE, SearchBarChip.APP_SEARCH,
        SearchBarChip.APP_DRAWER, SearchBarChip.DATE, SearchBarChip.SETTINGS, SearchBarChip.LENS
    )

    // The home bar's rows as its page lists them: the order the user gave,
    // with the ticked buttons in the order the bar draws them (chips), which
    // an import sets without the unticked ones' places.
    fun of(config: DesktopSearchBarConfig): List<SearchBarChip> {
        val ticked = config.chips.mapNotNull(SearchBarChip::fromName).distinct()
        val rows = (config.chipRows.mapNotNull(SearchBarChip::fromName) + DEFAULT).distinct().toMutableList()
        val slots = rows.indices.filter { rows[it] in ticked }
        slots.zip(ticked).forEach { (slot, chip) -> rows[slot] = chip }
        return rows
    }

    // The home bar with its rows in [rows] order, the ticked ones drawn in it.
    fun ordered(config: DesktopSearchBarConfig, rows: List<SearchBarChip>): DesktopSearchBarConfig {
        val ticked = config.chips.mapNotNull(SearchBarChip::fromName).toSet()
        return config.copy(
            chipRows = rows.map { it.name },
            chips = rows.filter { it in ticked }.map { it.name }
        )
    }

    // A button turned on or off: on, it takes its row's place among the ticked.
    fun toggled(config: DesktopSearchBarConfig, chip: SearchBarChip, on: Boolean): DesktopSearchBarConfig {
        val rows = of(config)
        val ticked = config.chips.mapNotNull(SearchBarChip::fromName).filterNot { it == chip }
        return ordered(config.copy(chips = (if (on) ticked + chip else ticked).map { it.name }), rows)
    }
}
