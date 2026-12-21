package com.supernova.launcher.tv

// Which notifications the TV home lists, and which ones pop up on screen.
internal object TvNoticeRules {

    // What the rules read of a notification, apart from the framework so
    // they can be tested.
    data class Facts(
        val key: String,
        val groupKey: String,
        val summary: Boolean,
        val hasContent: Boolean,
        // A content suggestion made for an old TV home's row, not a message.
        val recommendation: Boolean
    )

    // A group's summary only repeats its children: it is listed when alone.
    fun listed(all: List<Facts>): Set<String> {
        val groups = all.filter { !it.summary && it.hasContent }.mapTo(HashSet()) { it.groupKey }
        return all.filter { it.hasContent && !it.recommendation && !(it.summary && it.groupKey in groups) }
            .mapTo(HashSet()) { it.key }
    }

    // What a notification just posted says, and the one it replaces, if any.
    data class Post(
        val clearable: Boolean,
        val summary: Boolean,
        // The app's channel makes itself heard, and "do not disturb" lets it.
        val important: Boolean,
        val onlyAlertOnce: Boolean,
        val words: String,
        val wordsBefore: String?
    )

    // An update pops up again only when it says something else (not at each
    // step of a download), and never when its app asked for one alert.
    fun popsUp(post: Post): Boolean {
        val news = post.wordsBefore == null || (!post.onlyAlertOnce && post.words != post.wordsBefore)
        return post.clearable && !post.summary && post.important && post.words.isNotBlank() && news
    }
}
