package com.supernova.launcher.data.imports

// What a .novabackup says beyond the layout: its settings, and per placed row
// the folder options, flags, swipe actions and picked icon's app it keeps in
// its own columns and table.
internal class NovaBackup(val prefs: Map<String, String>, val rows: Map<Long, NovaRow>) {

    companion object {
        private const val TABLE = "favorites"
        private const val ICONS = "customicons"
        private const val APP_RESOURCE = "android.resource://"

        // Read from a backup beside the layout's tables.
        val TABLES = setOf(ICONS)
        private const val FLAGS = "novaFlags"
        private const val SCREEN_COUNT = "workspace_screen_count"
        private const val DOCK_COLUMNS = "dock_grid_cols"

        // The layout as that launcher shows it, with its own settings along; a
        // backup of any other launcher leaves the layout as it is.
        fun read(layout: ForeignLayout, contents: BackupContents): ForeignLayout {
            val table = contents.tables[TABLE].orEmpty()
            if (table.none { it.has(FLAGS) }) return layout
            // A picked icon that is an app's own, by its package.
            val iconApps = contents.tables[ICONS].orEmpty().mapNotNull { row ->
                val app = row.text("source")?.takeIf { it.startsWith(APP_RESOURCE) }
                    ?.removePrefix(APP_RESOURCE)?.substringBefore('/')
                row.long("_id")?.let { id -> app?.let { id to it } }
            }.toMap()
            val rows = table.mapNotNull { row ->
                row.long("_id")?.let { id ->
                    id to NovaRow(
                        options = row.int("options") ?: 0,
                        flags = row.int(FLAGS) ?: 0,
                        swipeUp = row.text("flingUpIntent"),
                        swipeDown = row.text("flingDownIntent"),
                        iconApp = row.text("customIconSource")?.substringAfterLast('/')?.toLongOrNull()
                            ?.let(iconApps::get)
                    )
                }
            }.toMap()
            return shown(layout, contents.prefs).copy(nova = NovaBackup(contents.prefs, rows))
        }

        // It numbers its pages by id: pages past its page count are ids,
        // and close up in their order. Its dock shows one page of its own
        // columns; rows left past them are leftovers it never draws. Its
        // pictures are cut to their icons (NovaIcons).
        private fun shown(layout: ForeignLayout, prefs: Map<String, String>): ForeignLayout {
            val pageCount = prefs[SCREEN_COUNT]?.toIntOrNull()
            val pages = layout.items.filter { it.place == ForeignPlace.DESKTOP }.map { it.page }
            val literal = layout.literalPages && (pageCount == null || pages.all { it in 0 until pageCount })
            val dockColumns = prefs[DOCK_COLUMNS]?.toIntOrNull()
            val hidden = layout.items.filter {
                it.place == ForeignPlace.DOCK && (it.page > 0 || (dockColumns != null && it.x >= dockColumns))
            }.map { it.id }.toSet()
            return layout.copy(
                items = layout.items.filterNot { it.id in hidden || it.parentId in hidden }
                    .map { it.copy(icon = NovaIcons.trimmed(it.icon)) },
                literalPages = literal
            )
        }
    }
}

internal class NovaRow(
    val options: Int,
    val flags: Int,
    val swipeUp: String?,
    val swipeDown: String?,
    // The package whose own icon was picked for it, if one was.
    val iconApp: String? = null
) {
    // Tap opens the first item, a swipe opens the folder.
    val swipeToOpen: Boolean get() = options and SWIPE_TO_OPEN != 0

    // The icon kept with the row is one the user picked; otherwise it is
    // only its cached drawing.
    val customIcon: Boolean get() = flags and CUSTOM_ICON != 0

    // The folder's icon is its first item's, not its preview.
    val firstItemIcon: Boolean get() = flags and FIRST_ITEM_ICON != 0

    // The title was typed by the user, not the app's own.
    val customTitle: Boolean get() = flags and CUSTOM_TITLE != 0

    private companion object {
        const val SWIPE_TO_OPEN = 8
        const val CUSTOM_ICON = 1
        const val CUSTOM_TITLE = 2
        const val FIRST_ITEM_ICON = 4
    }
}
