package com.supernova.launcher.search

// Where a plain search goes: the first provider of the user's list, or Google
// on the web when the list is empty. A Custom one without a usable address
// searches Google.
data class WebEngine(val chip: SearchChip, val customUrl: String = "") {

    private val usable: SearchChip =
        if (chip == SearchChip.CUSTOM && !SearchChip.isUsableUrl(customUrl)) SearchChip.GOOGLE_WEB else chip

    fun searchUrl(query: String): String = usable.url(query, customUrl)

    fun fallbackUrl(query: String): String? = usable.fallbackUrl(query)

    companion object {
        fun of(prefs: com.supernova.launcher.data.LauncherPrefs?): WebEngine = WebEngine(
            SearchChip.decode(prefs?.searchChips.orEmpty()).firstOrNull() ?: SearchChip.GOOGLE_WEB,
            prefs?.searchWebCustomUrl.orEmpty()
        )
    }
}

// Always offers the fallback: one row for the search, with the providers.
// The engine is read per query so a settings change applies immediately.
class WebSearchProvider(private val engine: () -> WebEngine) : SearchProvider {

    override val id: String = ID

    override fun search(query: String): List<SearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return listOf(SearchResult.Web(trimmed, engine()))
    }

    companion object {
        const val ID = "web"
    }
}
