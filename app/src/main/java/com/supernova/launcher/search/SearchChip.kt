package com.supernova.launcher.search

import java.net.URLEncoder

private const val GOOGLE_LINK = "https://google.com/search?q="
private const val GOOGLE_APP = "com.google.android.googlequicksearchbox"

// A place to take a search to, as the user lists them: the "Search with" row
// of the search window and the drawer. The first of the list is the one a
// plain search goes to. Every link is launched with ACTION_VIEW; a missing
// handler (no Play Store, no maps app) falls back to the provider's web page,
// and with nothing to open it the user is told and the search stays.
enum class SearchChip(
    // The name a backup of the reference launcher gives it.
    val referenceId: String?,
    // A brand: not translated. Null where Settings has the name in the
    // user's language (Custom).
    val brand: String?,
    // Where the encoded query goes in its link, which is spelled out as the
    // part before it. Custom has none: its address is the user's.
    private val link: String?,
    // The app whose launcher icon stands for it. Null or not installed falls
    // back to a lettered circle.
    val iconPackage: String? = null
) {
    GOOGLE("GOOGLE", "Google", GOOGLE_LINK, GOOGLE_APP),
    PLAY_STORE("PLAY", "Play Store", "market://search?q=", "com.android.vending"),
    WIKIPEDIA("WIKI", "Wikipedia", "https://en.wikipedia.org/wiki/Special:Search?search=", "org.wikipedia"),
    MAPS("MAPS", "Maps", "geo:0,0?q=", "com.google.android.apps.maps"),
    YOUTUBE("YOUTUBE", "YouTube", "https://www.youtube.com/results?search_query=", "com.google.android.youtube"),
    GOOGLE_WEB("GOOGLE_WEB", "Google (web)", GOOGLE_LINK, GOOGLE_APP),
    DUCKDUCKGO("DDG", "DuckDuckGo", "https://duckduckgo.com/?q=", "com.duckduckgo.mobile.android"),
    YOUTUBE_MUSIC(
        null, "YouTube Music", "https://music.youtube.com/search?q=", "com.google.android.apps.youtube.music"
    ),
    TRANSLATE(
        "GOOGLE_TRANSLATE", "Google Translate", "https://translate.google.com/?text=",
        "com.google.android.apps.translate"
    ),
    BRAVE(null, "Brave", "https://search.brave.com/search?q=", "com.brave.browser"),
    BING(null, "Bing", "https://www.bing.com/search?q="),
    ECOSIA(null, "Ecosia", "https://www.ecosia.org/search?q="),
    STARTPAGE(null, "Startpage", "https://www.startpage.com/do/search?q="),
    QWANT(null, "Qwant", "https://www.qwant.com/?q="),
    YAHOO(null, "Yahoo", "https://search.yahoo.com/search?p="),
    YANDEX(null, "Yandex", "https://yandex.com/search/?text="),
    KAGI(null, "Kagi", "https://kagi.com/search?q="),

    // A search URL the user typed (searchWebCustomUrl): see WebEngine.
    CUSTOM(null, null, null);

    fun url(query: String, customUrl: String = ""): String {
        val q = encodeQuery(query)
        return link?.let { it + q } ?: customLink(customUrl, q) ?: GOOGLE_WEB.url(query)
    }

    // The web page for a provider whose own link needs an app (market:, geo:),
    // opened when no app takes that link; null where url is a web page already.
    fun fallbackUrl(query: String): String? = when (this) {
        PLAY_STORE -> "https://play.google.com/store/search?q=${encodeQuery(query)}&c=apps"
        MAPS -> "https://www.google.com/maps/search/?api=1&query=${encodeQuery(query)}"
        else -> null
    }

    companion object {
        const val QUERY_MARK = "%s"
        const val NONE_TOKEN = "NONE"

        // What the row offers until the user changes it.
        val defaults = listOf(GOOGLE, PLAY_STORE, WIKIPEDIA, MAPS, YOUTUBE)

        // The list is user-ordered, so the pref keeps a list rather than a set.
        // "" means the defaults above; "NONE" means no providers at all.
        fun decode(raw: String): List<SearchChip> = when {
            raw.isEmpty() -> defaults
            raw.equals(NONE_TOKEN, ignoreCase = true) -> emptyList()
            else -> raw.split(',').mapNotNull { token ->
                entries.firstOrNull { it.name.equals(token.trim(), ignoreCase = true) }
            }.distinct()
        }

        fun encode(chips: List<SearchChip>): String =
            if (chips.isEmpty()) NONE_TOKEN else chips.joinToString(",") { it.name }

        fun fromReferenceId(id: String): SearchChip? = entries.firstOrNull { it.referenceId == id }

        // An http or https address with a host; %s, where the query goes, may be in it.
        fun isUsableUrl(url: String): Boolean {
            // %s is no valid URI escape: stand a letter in for it first.
            val uri = runCatching { java.net.URI(url.trim().replace(QUERY_MARK, "q")) }.getOrNull() ?: return false
            return (uri.scheme == "https" || uri.scheme == "http") && !uri.host.isNullOrEmpty()
        }

        // %s where the query goes, or the query added at the end; null without
        // a usable address.
        private fun customLink(customUrl: String, encodedQuery: String): String? {
            val url = customUrl.trim().takeIf { isUsableUrl(it) } ?: return null
            return if (QUERY_MARK in url) url.replace(QUERY_MARK, encodedQuery) else url + encodedQuery
        }
    }
}

// A query as a link's parameter: spaces as %20, which every target accepts.
private fun encodeQuery(query: String): String = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
