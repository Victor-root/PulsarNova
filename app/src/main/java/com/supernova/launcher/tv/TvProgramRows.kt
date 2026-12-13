package com.supernova.launcher.tv

// The rows the apps publish: what was started and what comes next, then each
// app's own rows in the order the user gave (the rows with none keep theirs).
// Hidden apps keep their programs to themselves.
internal fun programRows(
    store: TvStore,
    listings: TvListings,
    appOf: (String) -> TvApp?,
    channelShown: (TvChannel) -> Boolean
): List<TvRow> {
    val result = ArrayList<TvRow>()
    val watchNext = listings.watchNext.filter { appOf(it.packageName) != null }
    listOf(
        TvStore.Section.RESUME to watchNext.filter { it.resuming },
        TvStore.Section.CONTINUE to watchNext.filter { !it.resuming }
    ).forEach { (section, programs) ->
        if (section in store.sections && programs.isNotEmpty()) {
            result += TvRow(section.name, section, programs = programs)
        }
    }
    val order = store.channelOrder
    listings.channels.sortedBy { order.indexOf(it.key).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
        .forEach { channel ->
            val owner = appOf(channel.packageName) ?: return@forEach
            if (channelShown(channel)) {
                result += TvRow(channel.key, null, programs = channel.programs, channel = channel, owner = owner)
            }
        }
    return result
}
