package com.supernova.launcher.data.imports

import com.supernova.launcher.feed.FeedCard

// What a .novabackup says beyond the layout: its settings, and per placed row
// the flags, swipe actions and picked icon's app it keeps in
// its own columns and table.
internal class NovaBackup(
    val prefs: Map<String, String>,
    val rows: Map<Long, NovaRow>,
    // The apps renamed or given an icon in the drawer.
    val apps: List<NovaApp> = emptyList(),
    val cards: List<FeedCard> = emptyList()
) {

    companion object {
        private const val TABLE = "favorites"
        private const val ICONS = "customicons"
        private const val APPS = "allapps"
        private const val APP_RESOURCE = "android.resource://"

        // Read from a backup beside the layout's tables.
        val TABLES = setOf(ICONS, APPS)
        private const val FLAGS = "novaFlags"
        private const val SCREEN_COUNT = "workspace_screen_count"
        private const val DOCK_COLUMNS = "dock_grid_cols"
        private const val DOCK_PAGES = "dock_pages_count"

        // The layout as that launcher shows it, with its own settings along; a
        // backup of any other launcher leaves the layout as it is.
        fun read(layout: ForeignLayout, contents: BackupContents): ForeignLayout {
            val table = contents.tables[TABLE].orEmpty()
            if (table.none { it.has(FLAGS) }) return layout
            val icons = contents.tables[ICONS].orEmpty().mapNotNull { row -> row.long("_id")?.let { it to icon(row) } }
                .toMap()
            val rows = table.mapNotNull { row ->
                row.long("_id")?.let { id ->
                    id to NovaRow(
                        flags = row.int(FLAGS) ?: 0,
                        swipeUp = row.text("flingUpIntent"),
                        swipeDown = row.text("flingDownIntent"),
                        iconApp = pickedIcon(row, icons)?.app
                    )
                }
            }.toMap()
            val nova = NovaBackup(contents.prefs, rows, apps(contents, icons), NovaCards.read(contents.cards))
            return shown(layout, contents.prefs).copy(nova = nova)
        }

        private fun icon(row: Row): NovaIcon = NovaIcon(
            app = row.text("source")?.takeIf { it.startsWith(APP_RESOURCE) }
                ?.removePrefix(APP_RESOURCE)?.substringBefore('/'),
            picture = row.blob("icon"),
            foreground = row.blob("adaptivefg")
        )

        private fun pickedIcon(row: Row, icons: Map<Long, NovaIcon>): NovaIcon? =
            row.text("customIconSource")?.substringAfterLast('/')?.toLongOrNull()?.let(icons::get)

        private fun apps(contents: BackupContents, icons: Map<Long, NovaIcon>): List<NovaApp> =
            contents.tables[APPS].orEmpty().mapNotNull { row ->
                val (pkg, cls) = row.text("componentName")?.let(IntentText::component) ?: return@mapNotNull null
                NovaApp(
                    ForeignApp(pkg, cls, row.long("profileId")?.coerceAtLeast(0L) ?: 0L),
                    title = row.text("title")?.trim()?.ifEmpty { null },
                    icon = pickedIcon(row, icons)
                )
            }

        // It numbers its pages by id: pages past its page count are ids,
        // and close up in their order. Its dock shows as many pages as it was
        // given, one unless told, of its own columns; rows left past them are
        // leftovers it never draws. Its pictures are cut to their icons
        // (NovaIcons), but an app shortcut's, which carries its app's badge
        // past the icon.
        private fun shown(layout: ForeignLayout, prefs: Map<String, String>): ForeignLayout {
            val pageCount = prefs[SCREEN_COUNT]?.toIntOrNull()
            val pages = layout.items.filter { it.place == ForeignPlace.DESKTOP }.map { it.page }
            val literal = layout.literalPages && (pageCount == null || pages.all { it in 0 until pageCount })
            val dockColumns = prefs[DOCK_COLUMNS]?.toIntOrNull()
            val dockPages = prefs[DOCK_PAGES]?.toIntOrNull() ?: 1
            val hidden = layout.items.filter {
                it.place == ForeignPlace.DOCK && (it.page >= dockPages || (dockColumns != null && it.x >= dockColumns))
            }.map { it.id }.toSet()
            return layout.copy(
                items = layout.items.filterNot { it.id in hidden || it.parentId in hidden }
                    .map {
                        if (it.kind == ForeignKind.APP_SHORTCUT) it else it.copy(icon = NovaIcons.trimmed(it.icon))
                    },
                literalPages = literal
            )
        }
    }
}

// An app as its drawer entry was edited: its new name, its picked icon.
internal class NovaApp(val app: ForeignApp, val title: String?, val icon: NovaIcon?)

// A picked icon: the package it is the own icon of, if it is one, and its
// picture, alone or under the foreground of an adaptive icon.
internal class NovaIcon(val app: String?, val picture: ByteArray?, val foreground: ByteArray? = null)

internal class NovaRow(
    val flags: Int,
    val swipeUp: String?,
    val swipeDown: String?,
    // The package whose own icon was picked for it, if one was.
    val iconApp: String? = null
) {
    // Tap opens the first item, a swipe opens the folder.
    val swipeToOpen: Boolean get() = flags and SWIPE_TO_OPEN != 0

    // The icon kept with the row is one the user picked; otherwise it is
    // only its cached drawing.
    val customIcon: Boolean get() = flags and CUSTOM_ICON != 0

    // A widget out to its cells' edges: Padding turned off in its menu.
    val unpadded: Boolean get() = flags and NO_PADDING != 0

    private companion object {
        const val SWIPE_TO_OPEN = 4
        // The same bit as a picked icon, which a widget has none of.
        const val NO_PADDING = 1
        const val CUSTOM_ICON = 1
    }
}
