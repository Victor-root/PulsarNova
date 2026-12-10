package com.supernova.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebSearchProviderTest {

    @Test
    fun urlTemplatesEncodeTheQuery() {
        assertEquals(
            "https://google.com/search?q=caf%C3%A9%20prices",
            SearchChip.GOOGLE_WEB.url("café prices")
        )
        assertEquals("https://duckduckgo.com/?q=a%26b", SearchChip.DUCKDUCKGO.url("a&b"))
        assertEquals("https://search.brave.com/search?q=hello", SearchChip.BRAVE.url("hello"))
        assertEquals("https://www.bing.com/search?q=hello", SearchChip.BING.url("hello"))
    }

    @Test
    fun customUrlTakesTheQueryAtItsMarkOrItsEnd() {
        val marked = WebEngine(SearchChip.CUSTOM, "https://searx.example.org/search?q=%s&lang=en")
        assertEquals("https://searx.example.org/search?q=a%26b&lang=en", marked.searchUrl("a&b"))
        val plain = WebEngine(SearchChip.CUSTOM, " https://www.startpage.com/do/search?q= ")
        assertEquals("https://www.startpage.com/do/search?q=hello%20world", plain.searchUrl("hello world"))
    }

    @Test
    fun customWithoutAUsableUrlSearchesGoogle() {
        for (url in listOf("", "searx.example.org/?q=%s", "ftp://example.org/%s")) {
            assertEquals("https://google.com/search?q=hi", WebEngine(SearchChip.CUSTOM, url).searchUrl("hi"))
        }
        // A fixed provider ignores a URL left over from Custom.
        assertEquals("https://kagi.com/search?q=hi", WebEngine(SearchChip.KAGI, "https://x.org/%s").searchUrl("hi"))
    }

    @Test
    fun appLinksHaveAWebPageToFallBackTo() {
        assertEquals("market://search?q=chess", SearchChip.PLAY_STORE.url("chess"))
        assertEquals(
            "https://play.google.com/store/search?q=chess&c=apps",
            WebEngine(SearchChip.PLAY_STORE).fallbackUrl("chess")
        )
        assertEquals("geo:0,0?q=pizza%20near%20me", SearchChip.MAPS.url("pizza near me"))
        assertEquals(
            "https://www.youtube.com/results?search_query=lo-fi",
            SearchChip.YOUTUBE.url("lo-fi")
        )
        assertEquals(
            "https://en.wikipedia.org/wiki/Special:Search?search=t%C3%BCbingen",
            SearchChip.WIKIPEDIA.url("tübingen")
        )
        assertEquals("https://music.youtube.com/search?q=hi", SearchChip.YOUTUBE_MUSIC.url("hi"))
        assertEquals("https://translate.google.com/?text=hi", SearchChip.TRANSLATE.url("hi"))
    }

    @Test
    fun providerEmitsOneSearchRow() {
        val provider = WebSearchProvider { WebEngine(SearchChip.BRAVE) }
        assertEquals(
            listOf(SearchResult.Web("query", WebEngine(SearchChip.BRAVE))),
            provider.search("  query  ")
        )
    }

    @Test
    fun theFirstProviderOfTheListIsWhereASearchGoes() {
        assertEquals(SearchChip.GOOGLE, WebEngine(SearchChip.decode("").first()).chip)
        assertEquals(SearchChip.DUCKDUCKGO, SearchChip.decode("DUCKDUCKGO,MAPS").first())
    }

    @Test
    fun chipCodecKeepsTheOrder() {
        assertEquals(SearchChip.defaults, SearchChip.decode(""))
        assertEquals(emptyList<SearchChip>(), SearchChip.decode("NONE"))
        assertEquals("NONE", SearchChip.encode(emptyList()))
        val picked = listOf(SearchChip.YOUTUBE_MUSIC, SearchChip.GOOGLE, SearchChip.CUSTOM)
        assertEquals(picked, SearchChip.decode(SearchChip.encode(picked)))
        // Unknown tokens are dropped rather than failing the whole pref.
        assertEquals(listOf(SearchChip.MAPS), SearchChip.decode("MAPS,ALTAVISTA"))
    }

    @Test
    fun blankQueryEmitsNothing() {
        val provider = WebSearchProvider { WebEngine(SearchChip.GOOGLE_WEB) }
        assertTrue(provider.search("   ").isEmpty())
    }
}
