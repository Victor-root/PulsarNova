package com.supernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// What an exported file holds, and so what importing it replaces.
enum class ExportScope { EVERYTHING, LAYOUT, SETTINGS }

// The home screen by itself: apps, folders and where they sit, with the grid
// their positions count in. Widgets and shortcuts are bound to the phone they
// were made on, so they stay out.
@Serializable
data class PortableLayout(
    val modelVersion: Int,
    val items: List<LauncherItem>,
    val pageCount: Int,
    val defaultPage: Int,
    val grid: Grid
) {
    @Serializable
    data class Grid(val rows: Int, val cols: Int, val subgrid: Boolean, val dockCount: Int, val dockPages: Int)
}

// A file holding one half of a backup, for another phone or another person:
// the layout alone, or the settings alone.
@Serializable
data class PortableFile(
    val exportedAtEpochMs: Long,
    val layout: PortableLayout? = null,
    val settings: LauncherPrefs? = null
) {
    val scope: ExportScope get() = if (layout != null) ExportScope.LAYOUT else ExportScope.SETTINGS

    // The current setup with this file's half in place of its own.
    fun over(model: LauncherModel, prefs: LauncherPrefs): BackupPayload = BackupPayload(
        exportedAtEpochMs = exportedAtEpochMs,
        model = layout?.let { placed(it, model) } ?: model,
        prefs = when {
            layout != null -> withGrid(prefs, layout.grid)
            settings != null -> withGrid(settings, gridOf(prefs)).copy(
                searchBarWidgetId = prefs.searchBarWidgetId,
                searchBarWidgetProvider = prefs.searchBarWidgetProvider
            )
            else -> prefs
        }
    )

    companion object {
        fun layoutOf(model: LauncherModel, prefs: LauncherPrefs, now: Long): PortableFile {
            val kept = model.items.filter { it.itemType == ItemType.APP || it.itemType == ItemType.FOLDER }
            val layout = PortableLayout(
                modelVersion = model.version,
                items = NestedFolders.withEmptyFoldersRemoved(kept),
                pageCount = model.pageCount,
                defaultPage = model.defaultPage,
                grid = gridOf(prefs)
            )
            return PortableFile(now, layout = layout)
        }

        fun settingsOf(prefs: LauncherPrefs, now: Long): PortableFile =
            PortableFile(now, settings = prefs.copy(searchBarWidgetId = 0, searchBarWidgetProvider = ""))

        // Null for a file that is neither: a whole backup, or no backup at all.
        fun decode(json: Json, raw: String): PortableFile? =
            runCatching { json.decodeFromString<PortableFile>(raw) }.getOrNull()
                ?.takeIf { it.layout != null || it.settings != null }

        // How many stored settings differ between the two.
        fun changes(from: LauncherPrefs, to: LauncherPrefs): Int {
            val old = stored(from)
            return stored(to).count { (key, value) -> old[key] != value }
        }

        private fun stored(prefs: LauncherPrefs) =
            mutablePreferencesOf().also { LauncherPreferences.writeAll(it, prefs) }.asMap()

        private fun placed(layout: PortableLayout, model: LauncherModel): LauncherModel {
            val made = ModelMigrations.migrate(LauncherModel(layout.modelVersion, layout.items, layout.pageCount))
            return model.copy(items = made.items, pageCount = made.pageCount, defaultPage = layout.defaultPage)
        }

        private fun gridOf(prefs: LauncherPrefs) =
            PortableLayout.Grid(prefs.gridRows, prefs.gridCols, prefs.subgrid, prefs.dockCount, prefs.dockPages)

        private fun withGrid(prefs: LauncherPrefs, grid: PortableLayout.Grid) = prefs.copy(
            gridRows = grid.rows,
            gridCols = grid.cols,
            subgrid = grid.subgrid,
            dockCount = grid.dockCount,
            dockPages = grid.dockPages
        )
    }
}
