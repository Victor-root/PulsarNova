package com.supernova.launcher.search

// Label matching shared by the drawer filter, the search window and card
// search. It is forgiving in three ways beyond a plain prefix, and the
// bolding shows each: a query may start at any word or capital inside a
// name ("cal" finds Google Calendar, "cam" FadCam), may run across such
// starts ("pla" finds Pro Launcher as P + La, "ym" YouTube Music), and may
// have one letter wrong when the key it hit sits beside the right one on a
// QWERTY keyboard ("cap" finds Calendar). Tiers rank the results; ranges say
// which letters to embolden.
object AppMatcher {

    // Lower tier = better. Ranges are char indices into the label.
    class Match(val tier: Int, val ranges: List<IntRange>) {
        // Where the first emboldened letter sits: earlier ranks first within a tier.
        val start: Int get() = ranges.first().first
    }

    const val TIER_PREFIX = 0
    const val TIER_WORD_PREFIX = 1
    // A run across word starts.
    const val TIER_LOOSE = 2
    // One neighbouring key off a word start.
    const val TIER_TYPO = 3

    fun matches(label: String, query: String): Boolean = match(label, query) != null

    // A filtered list (drawer, Select apps): typo matches only when nothing
    // matches better, so "calc" lists Calculator without Calendar.
    fun <T> filter(items: List<T>, query: String, label: (T) -> String): List<T> =
        filterAny(items, query) { listOf(label(it)) }

    // The same, for items with more than one name (a shortcut screen and its
    // app): an item ranks by its best-matching name.
    fun <T> filterAny(items: List<T>, query: String, labels: (T) -> List<String>): List<T> {
        val found = items.mapNotNull { item ->
            labels(item).mapNotNull { match(it, query)?.tier }.minOrNull()?.let { item to it }
        }
        val exact = found.filter { it.second < TIER_TYPO }
        return (exact.ifEmpty { found }).map { it.first }
    }

    fun match(label: String, query: String): Match? {
        val q = query.trim().forSearch()
        if (q.isEmpty()) return null
        val l = label.forSearch()
        if (l.startsWith(q)) return Match(TIER_PREFIX, listOf(0 until q.length))
        val starts = wordStarts(label)
        for (s in starts) {
            if (s > 0 && l.startsWith(q, s)) return Match(TIER_WORD_PREFIX, listOf(s until s + q.length))
        }
        runsFrom(l, starts, 0, q, 0)?.let { return Match(TIER_LOOSE, it) }
        if (q.length >= TYPO_MIN_CHARS) oneTypo(l, starts, q)?.let { return Match(TIER_TYPO, listOf(it)) }
        return null
    }

    private fun isSeparator(c: Char): Boolean = Character.isSpaceChar(c) || c == '-' || c == '_' || c == '.' || c == '&' || c == '+' || c == '/'

    // The start of the label, of each word, and of each capital that follows
    // a lower-case letter (the "Cam" of FadCam).
    private fun wordStarts(label: String): List<Int> {
        val starts = ArrayList<Int>(4)
        for (i in label.indices) {
            if (!isSeparator(label[i]) && startsWord(label, i)) starts.add(i)
        }
        return starts
    }

    private fun startsWord(label: String, i: Int): Boolean =
        i == 0 || isSeparator(label[i - 1]) || (label[i].isUpperCase() && label[i - 1].isLowerCase())

    // Each query letter is spent either continuing the current run or at the
    // start of a later word. Runs are tried longest first and backtrack, so
    // "pla" still finds "Plx Launcher" as P + La.
    private fun runsFrom(l: String, starts: List<Int>, from: Int, q: String, qi: Int): List<IntRange>? {
        if (qi == q.length) return emptyList()
        for (k in from until starts.size) {
            val s = starts[k]
            if (l[s] != q[qi]) continue
            var max = 0
            while (s + max < l.length && qi + max < q.length &&
                l[s + max] == q[qi + max] && (max == 0 || !isSeparator(l[s + max]))
            ) {
                max++
            }
            for (len in max downTo 1) {
                val rest = runsFrom(l, starts, k + 1, q, qi + len) ?: continue
                return listOf(s until s + len) + rest
            }
        }
        return null
    }

    // One wrong letter against a word-start prefix, hit on a key beside the
    // right one.
    private fun oneTypo(l: String, starts: List<Int>, q: String): IntRange? {
        for (s in starts) {
            if (l.length - s < q.length) continue
            var wrong = -1
            var mismatches = 0
            for (i in q.indices) {
                if (l[s + i] != q[i]) {
                    mismatches++
                    wrong = i
                }
            }
            if (mismatches == 1 && KeyboardNeighbours.beside(q[wrong], l[s + wrong])) return s until s + q.length
        }
        return null
    }

    private const val TYPO_MIN_CHARS = 3
}
