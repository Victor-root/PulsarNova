package com.supernova.launcher.data.imports

import com.supernova.launcher.feed.CardAction
import com.supernova.launcher.feed.FeaturedType
import com.supernova.launcher.feed.FeedCard

// The feed page's cards in a .novabackup: those the user made, each with a
// title, a featured app or shortcut and up to six more. The ready-made ones
// (weather, games, photos) have no counterpart, nor has a featured widget,
// which only its own launcher could bind.
internal object NovaCards {

    // The newest is stored last and shown first.
    fun read(raw: ByteArray?): List<FeedCard> =
        raw?.let(ProtoFields::list).orEmpty().mapNotNull(::card).reversed()

    // `imported` over the cards of the same id, before the others.
    fun merged(cards: List<FeedCard>, imported: List<FeedCard>): List<FeedCard> {
        val ids = imported.map { it.id }.toSet()
        return imported + cards.filterNot { it.id in ids }
    }

    private fun card(entry: ProtoFields): FeedCard? {
        val body = entry.message(VALUE)?.takeIf { it.kind() == USER_CARD }?.message(CONTENT) ?: return null
        val featured = body.message(FEATURED)?.let(::action)
        val actions = body.messages(ACTIONS).mapNotNull(::action).take(FeedCard.MAX_ACTIONS)
        return FeedCard(
            id = entry.text(KEY).orEmpty(),
            name = body.text(TITLE).orEmpty(),
            featuredType = featured?.type,
            featuredTarget = featured?.target,
            actions = actions
        ).takeIf { it.id.isNotEmpty() && (featured != null || actions.isNotEmpty()) }
    }

    private fun action(field: ProtoFields): CardAction? {
        val target = field.message(CONTENT) ?: return null
        val pkg = target.text(PACKAGE).orEmpty()
        val name = target.text(NAME).orEmpty()
        val user = (target.int(PROFILE) ?: 0).coerceAtLeast(0)
        return when (field.kind()) {
            APP -> CardAction(FeaturedType.APP.name, "$pkg/$name@$user")
            SHORTCUT -> CardAction(FeaturedType.SHORTCUT.name, "$pkg|$name@$user")
            else -> null
        }?.takeIf { pkg.isNotEmpty() && name.isNotEmpty() }
    }

    // Which class a value is of, by its simple name.
    private fun ProtoFields.kind(): String? = text(CLASS)?.substringAfterLast('.')

    private const val USER_CARD = "CompositeCard"
    private const val APP = "AppCardContent"
    private const val SHORTCUT = "ShortcutContent"

    private const val KEY = 2
    private const val VALUE = 3
    private const val CLASS = 1
    private const val CONTENT = 2
    private const val TITLE = 2
    private const val FEATURED = 4
    private const val ACTIONS = 5
    private const val PACKAGE = 1
    private const val NAME = 2
    private const val PROFILE = 3
}
