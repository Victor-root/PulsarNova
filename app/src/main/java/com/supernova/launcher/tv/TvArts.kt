package com.supernova.launcher.tv

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The backgrounds of the home, made once each off the main thread: one per
// app, by package, and one per program's poster.
internal class TvArts(private val scope: CoroutineScope, private val posters: TvPosters) {

    // What one background is made from, and how.
    class Source(val key: String, val make: () -> TvArt)

    private val arts = mutableStateMapOf<String, TvArt>()

    operator fun get(source: Source?): TvArt? = source?.let { arts[it.key] }

    // The focused app, or the focused program's poster (its app, until the
    // poster is read).
    fun source(state: TvHomeState): Source? {
        val railRow = state.railRow
        val program = state.focusedProgram ?: railRow?.programs?.firstOrNull()
        val poster = program?.let { posters[it.poster] }
        if (poster != null) return Source(POSTER + program.poster) { TvArtMaker.of(poster) }
        val app = state.focusedApp ?: program?.let { state.appOf(it.packageName) } ?: railRow?.apps?.firstOrNull()
        return app?.let { Source(it.packageName) { TvArtMaker.of(it) } }
    }

    // The background keeps the last art while the next one is made, or while
    // the focus is on something else than an app or a program.
    @Composable
    fun rememberArt(source: Source?): TvArt? {
        LaunchedEffect(source?.key) { source?.let(::prepare) }
        val wanted = get(source)
        var art by remember { mutableStateOf<TvArt?>(null) }
        LaunchedEffect(wanted) { if (wanted != null) art = wanted }
        return art
    }

    private fun prepare(source: Source) {
        if (source.key in arts) return
        scope.launch { arts[source.key] = withContext(Dispatchers.Default) { source.make() } }
    }

    // Arts of apps gone and of posters no program uses any more are let go.
    fun keepApps(packages: Set<String>) = arts.keys.retainAll { it in packages || ':' in it }

    fun keepPosters(uris: Set<Uri>) {
        val kept = uris.map { POSTER + it }.toSet()
        arts.keys.retainAll { !it.startsWith(POSTER) || it in kept }
    }

    companion object {
        // What no package is named after: a colon.
        private const val POSTER = "poster:"
        val BRAND = Source("screen:brand", TvArtMaker::brand)
        val PLAIN = Source("screen:plain", TvArtMaker::plain)
    }
}
