package com.supernova.launcher.tv

import com.supernova.launcher.R

// The settings that the welcome offers too.
internal object TvSharedPrefs {

    private val tileSizeLabels = listOf(
        R.string.tv_size_xsmall, R.string.tv_size_small, R.string.tv_size_medium, R.string.tv_size_large
    )

    fun tileSize(store: TvStore) = TvPref.Choice(
        R.string.tv_pref_tile_size, R.string.tv_pref_tile_size_note, tileSizeLabels, store.tileSize.ordinal
    ) { store.tileSize = TvStore.TileSize.entries[it] }

    fun background(store: TvStore) = TvPref.Choice(
        R.string.tv_pref_background, R.string.tv_pref_background_note,
        listOf(R.string.tv_background_app, R.string.tv_background_plain), store.background.ordinal
    ) { store.background = TvStore.Background.entries[it] }

    fun clock(store: TvStore) = TvPref.Toggle(R.string.tv_pref_clock, null, store.clock) { store.clock = it }

    fun popups(center: TvNoticeCenter): TvPref.Toggle {
        val note = when {
            !center.allowed -> R.string.tv_pref_popups_needs_access
            !center.overlayAllowed -> R.string.tv_pref_popups_needs_overlay
            else -> R.string.tv_pref_popups_note
        }
        return TvPref.Toggle(R.string.tv_pref_popups, note, center.popupsOn, center::setPopups)
    }

    // Posters that are web addresses, fetched only when allowed.
    fun web(state: TvHomeState): List<TvPref.Row> = if (state.channelsAvailable) {
        listOf(
            TvPref.Toggle(R.string.tv_pref_web_images, R.string.tv_pref_web_images_note, state.store.webImages) {
                state.store.webImages = it
            }
        )
    } else {
        emptyList()
    }
}
