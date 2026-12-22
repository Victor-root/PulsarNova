package com.supernova.launcher.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// A file of the layout alone or of the settings alone changes that half and
// nothing else.
class PortableFileTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun item(id: String, type: ItemType, container: ContainerType = ContainerType.WORKSPACE) =
        LauncherItem(id = id, itemType = type, container = container)

    private val model = LauncherModel(
        version = CURRENT_MODEL_VERSION,
        items = listOf(
            item("app", ItemType.APP),
            item("widget", ItemType.WIDGET),
            item("shortcut", ItemType.SHORTCUT)
        ),
        pageCount = 2,
        defaultPage = 1
    )
    private val prefs = LauncherPrefs(gridRows = 7, dockCount = 4, badges = true)

    private fun throughFile(file: PortableFile) =
        checkNotNull(PortableFile.decode(json, json.encodeToString(PortableFile.serializer(), file)))

    @Test
    fun theLayoutTakesItsGridAndLeavesTheSettings() {
        val file = throughFile(PortableFile.layoutOf(model, prefs, 0))
        val current = LauncherModel(appOverrides = mapOf("a" to AppOverride()))
        val made = file.over(current, LauncherPrefs(showLabels = false))
        assertEquals(ExportScope.LAYOUT, file.scope)
        assertEquals(listOf("app"), made.model.items.map { it.id })
        assertEquals(2 to 1, made.model.pageCount to made.model.defaultPage)
        assertEquals(setOf("a"), made.model.appOverrides.keys)
        assertEquals(LauncherPrefs(gridRows = 7, dockCount = 4, showLabels = false), made.prefs)
    }

    @Test
    fun theSettingsLeaveTheLayoutAndItsGrid() {
        val file = throughFile(PortableFile.settingsOf(prefs.copy(searchBarWidgetId = 3), 0))
        val made = file.over(model, LauncherPrefs(gridCols = 9, searchBarWidgetId = 5))
        assertEquals(ExportScope.SETTINGS, file.scope)
        assertEquals(model, made.model)
        assertEquals(LauncherPrefs(gridCols = 9, badges = true, searchBarWidgetId = 5), made.prefs)
    }

    @Test
    fun onlyTheSettingsThatDifferAreCounted() {
        assertEquals(0, PortableFile.changes(prefs, prefs))
        assertEquals(2, PortableFile.changes(prefs, prefs.copy(badges = false, showLabels = false)))
    }

    @Test
    fun anythingElseIsNoPortableFile() {
        assertNull(PortableFile.decode(json, "{\"exportedAtEpochMs\":1}"))
        assertNull(PortableFile.decode(json, "not json"))
    }
}
