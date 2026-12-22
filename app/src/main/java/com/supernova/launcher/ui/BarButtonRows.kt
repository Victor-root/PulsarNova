package com.supernova.launcher.ui

// The buttons of the drawer's and the feed's search bars as their pages list
// them, one row each, in the order the user gave them. Stored as one list,
// "SETTINGS,-VOICE,DATE": a dash marks one not shown, which
// SearchBarButtons.decode leaves out.
object BarButtonRows {

    private const val HIDDEN = "-"

    class Row(val button: SearchBarChip, val shown: Boolean)

    fun of(raw: String): List<Row> {
        val stored = raw.split(',').map(String::trim).mapNotNull { name ->
            SearchBarChip.fromName(name.removePrefix(HIDDEN))?.let { Row(it, shown = !name.startsWith(HIDDEN)) }
        }
        return (stored + SearchBarButtons.ROWS.map { Row(it, shown = false) }).distinctBy(Row::button)
    }

    // With its rows in `order`; a stored button that has no row goes last.
    fun ordered(raw: String, order: List<SearchBarChip>): String =
        encode(of(raw).sortedBy { row -> order.indexOf(row.button).takeIf { it >= 0 } ?: order.size })

    // One button shown or not, its row where it was.
    fun toggled(raw: String, button: SearchBarChip, on: Boolean): String =
        encode(of(raw).map { if (it.button == button) Row(button, on) else it })

    private fun encode(rows: List<Row>): String =
        rows.joinToString(",") { if (it.shown) it.button.name else HIDDEN + it.button.name }
}
