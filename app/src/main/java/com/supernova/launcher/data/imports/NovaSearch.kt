package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.search.SearchChip
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

// What a .novabackup says about search: the sources it looks in, the apps it
// keeps to one row, and the providers a search can be taken to. A setting the
// backup does not state stays as it was. (The window's look is
// NovaDrawerLook's, the search bars' NovaSearchBar's.)
internal object NovaSearch {

    fun applied(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        // The sources the search box reads, one entry each: an entry that is
        // there is on, and a backup that lists some leaves the others off.
        val inline = nova["nova_search_inline_providers"]?.lines()?.toSet()
        return providers(prefs, nova).copy(
            searchShortcuts = inline?.let { list -> SHORTCUTS.any { it in list } } ?: prefs.searchShortcuts,
            searchCalculator = inline?.let { MICRO in it } ?: prefs.searchCalculator,
            searchContacts = nova["branch_search_contacts"]?.toBooleanStrictOrNull() ?: prefs.searchContacts,
            searchFolders = nova["folder_search_enabled"]?.toBooleanStrictOrNull() ?: prefs.searchFolders,
            searchHistory = nova["save_search_history"]?.toBooleanStrictOrNull() ?: prefs.searchHistory,
            searchAppsOneRow = nova["search_limit_apps_to_one_row"]?.toBooleanStrictOrNull() ?: prefs.searchAppsOneRow
        )
    }

    // [["GOOGLE"],["DDG"],["Name", "icon", "https://example.org/?q=%s"]]: a
    // name for a provider this launcher has, or a name, an icon and an
    // address for one the user added. The first added one is kept, as the
    // Custom provider.
    private fun providers(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val entries = nova["drawer_search_providers"]
            ?.let { runCatching { Json.parseToJsonElement(it).jsonArray }.getOrNull() }
            ?: return prefs
        val chips = ArrayList<SearchChip>()
        var customUrl = prefs.searchWebCustomUrl
        for (entry in entries) {
            val fields = (entry as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
            val chip = provider(fields, taken = SearchChip.CUSTOM in chips) ?: continue
            if (chip == SearchChip.CUSTOM) customUrl = fields.last()
            chips.add(chip)
        }
        return prefs.copy(searchChips = SearchChip.encode(chips.distinct()), searchWebCustomUrl = customUrl)
    }

    private fun provider(fields: List<String>, taken: Boolean): SearchChip? {
        val url = fields.lastOrNull() ?: return null
        return when {
            fields.size == 1 -> SearchChip.fromReferenceId(url)
            url == YOUTUBE_MUSIC_URL -> SearchChip.YOUTUBE_MUSIC
            !taken && SearchChip.isUsableUrl(url) -> SearchChip.CUSTOM
            else -> null
        }
    }

    // An older version's name, then today's.
    private val SHORTCUTS = listOf("BRANCH", "SESAME_LITE")
    private const val MICRO = "MICRO"
    private const val YOUTUBE_MUSIC_URL = "https://music.youtube.com/search?q=%s"
}
