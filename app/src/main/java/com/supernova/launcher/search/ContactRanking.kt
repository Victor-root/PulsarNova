package com.supernova.launcher.search

import com.supernova.launcher.data.LabelOrder
import java.util.Locale

// Orders the contacts provider's filter matches before the results are
// capped. The provider hands its matches back in no useful order (on most
// phones the order the contacts were added), so keeping its first rows could
// drop the very name typed: "Ale" lost to older "Alexander"s. The whole name
// typed ranks first, then the app matcher's tiers; a contact the provider
// matched on something other than its name (a nickname, a company) comes
// last. Starred contacts lead within a rank, then names in alphabetical
// order. A contact the provider repeats is kept once.
object ContactRanking {

    class Candidate(
        val contactId: Long,
        val lookupKey: String,
        val name: String,
        val photoUri: String? = null,
        val starred: Boolean = false
    )

    const val RANK_EXACT = 0
    // AppMatcher's tiers follow, shifted past the exact rank.
    const val RANK_OTHER = AppMatcher.TIER_TYPO + 2

    fun top(
        candidates: List<Candidate>,
        query: String,
        limit: Int,
        locale: Locale = Locale.getDefault()
    ): List<Candidate> {
        val wanted = query.trim().forSearch()
        if (wanted.isEmpty()) return emptyList()
        return candidates
            .distinctBy { it.contactId }
            .map { it to rank(it.name, wanted) }
            .sortedWith(
                compareBy<Pair<Candidate, Int>> { it.second }
                    .thenByDescending { it.first.starred }
                    .then(LabelOrder.by(locale) { it.first.name })
            )
            .take(limit)
            .map { it.first }
    }

    // query: trimmed and as forSearch leaves it. Accents aside, the way the
    // provider matched them: "ale" finds "Álex" there, so it ranks with the
    // other "Ale…" names here.
    fun rank(name: String, query: String): Int =
        if (name.trim().forSearch() == query) {
            RANK_EXACT
        } else {
            AppMatcher.match(name.trim(), query)?.let { it.tier + 1 } ?: RANK_OTHER
        }
}
