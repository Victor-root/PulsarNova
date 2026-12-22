package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

// Both search bars offer their buttons, the home bar three more, and the drawer's stored list keeps
// decoding what older builds wrote.
class SearchBarButtonsTest {

    @Test
    fun theHomeBarListsEveryButton() {
        val rows = DesktopBarRows.DEFAULT
        assertEquals(SearchBarChip.entries.toSet(), rows.toSet())
        assertEquals(SearchBarChip.entries.size, rows.size)
        assertEquals(SearchBarChip.entries.toSet(), SearchBarButtons.ROWS.toSet() + SearchBarChip.APP_SEARCH +
            SearchBarChip.APP_DRAWER + SearchBarChip.LENS)
    }

    @Test
    fun drawerListDecodesOldValuesAndDropsUnknownOnes() {
        assertEquals(
            listOf(SearchBarChip.PLAY_STORE, SearchBarChip.SETTINGS),
            SearchBarButtons.decode("PLAY_STORE,SETTINGS")
        )
        // SEARCH was a drawer button once; it is gone.
        assertEquals(listOf(SearchBarChip.SETTINGS), SearchBarButtons.decode("SEARCH, settings"))
        assertEquals(emptyList<SearchBarChip>(), SearchBarButtons.decode(""))
    }

    @Test
    fun aButtonTakesItsRowsPlace() {
        val shown = { raw: String -> SearchBarButtons.decode(raw) }
        val on = BarButtonRows.toggled("SETTINGS", SearchBarChip.DATE, on = true)
        assertEquals(listOf(SearchBarChip.SETTINGS, SearchBarChip.DATE), shown(on))
        val moved = BarButtonRows.ordered(on, listOf(SearchBarChip.DATE, SearchBarChip.VOICE, SearchBarChip.SETTINGS))
        assertEquals(listOf(SearchBarChip.DATE, SearchBarChip.SETTINGS), shown(moved))
        val between = BarButtonRows.toggled(moved, SearchBarChip.VOICE, on = true)
        assertEquals(listOf(SearchBarChip.DATE, SearchBarChip.VOICE, SearchBarChip.SETTINGS), shown(between))
        val off = BarButtonRows.toggled(between, SearchBarChip.DATE, on = false)
        assertEquals(SearchBarChip.DATE, BarButtonRows.of(off).first().button)
    }

    @Test
    fun theHomeBarDrawsTheTickedButtonsInTheOrderOfTheirRows() {
        val bar = DesktopSearchBarConfig(chips = listOf("DATE", "VOICE"))
        // An import knows the ticked order only: the rows follow it.
        assertEquals(
            listOf(SearchBarChip.ASSISTANT, SearchBarChip.DATE, SearchBarChip.PLAY_STORE, SearchBarChip.APP_SEARCH,
                SearchBarChip.APP_DRAWER, SearchBarChip.VOICE, SearchBarChip.SETTINGS, SearchBarChip.LENS),
            DesktopBarRows.of(bar)
        )
        val moved = DesktopBarRows.ordered(bar, listOf(SearchBarChip.VOICE, SearchBarChip.DATE) +
            SearchBarChip.entries.filter { it != SearchBarChip.VOICE && it != SearchBarChip.DATE })
        assertEquals(listOf("VOICE", "DATE"), moved.chips)
        assertEquals(SearchBarChip.VOICE, DesktopBarRows.of(moved).first())
    }

    @Test
    fun aButtonTurnedOnTakesItsRowsPlaceAndOffLeavesTheOthersWhereTheyStand() {
        val bar = DesktopSearchBarConfig(chips = listOf("VOICE", "DATE"))
        val on = DesktopBarRows.toggled(bar, SearchBarChip.PLAY_STORE, on = true)
        assertEquals(listOf("VOICE", "PLAY_STORE", "DATE"), on.chips)
        val off = DesktopBarRows.toggled(on, SearchBarChip.VOICE, on = false)
        assertEquals(listOf("PLAY_STORE", "DATE"), off.chips)
        assertEquals(DesktopBarRows.of(on), DesktopBarRows.of(off))
    }
}
