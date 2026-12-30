package com.supernova.launcher.tv

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supernova.launcher.R

// The recent apps in the settings: the switch, and what they need. Android's
// usage access tells which apps were used last; Shizuku takes their pictures.
internal class TvRecentsSwitch(private val state: TvHomeState) {

    private enum class Pictures(val note: Int) {
        ON(R.string.tv_pref_shots_on),
        TO_ALLOW(R.string.tv_pref_shots_allow),
        NO_SHIZUKU(R.string.tv_pref_shots_no_shizuku)
    }

    // Set where the TV has a list of its own.
    private var instead by mutableStateOf(false)
    private var missing by mutableStateOf(emptyList<TvAccess>())
    private var pictures by mutableStateOf(Pictures.NO_SHIZUKU)

    fun refresh(context: Context) {
        instead = TvRecents.needsHomeService(context)
        missing = TvRecents.missing(context)
        pictures = when {
            TvShizuku.allowed() -> Pictures.ON
            TvShizuku.running() -> Pictures.TO_ALLOW
            else -> Pictures.NO_SHIZUKU
        }
    }

    private val on get() = state.store.recents && missing.isEmpty()

    fun set(on: Boolean) {
        state.store.recents = on
        if (on && missing.isNotEmpty()) state.host.ask(missing)
        if (!on) {
            state.host.forgetShots()
            TvHomeService.turnOff()
            if (instead) missing = missing + TvAccess.HOME_KEY
        }
    }

    private fun note(): Int = when {
        instead && !state.store.recents -> R.string.tv_pref_recents_own
        TvAccess.USAGE in missing -> R.string.tv_pref_recents_needs_access
        TvAccess.HOME_KEY in missing -> R.string.tv_pref_recents_needs_home_key
        instead -> R.string.tv_pref_recents_instead
        else -> R.string.tv_pref_recents_note
    }

    private val toggle get() = TvPref.Toggle(R.string.tv_recents_title, note(), on, ::set)

    // For the welcome: not where the TV has a list of its own.
    val offered: TvPref.Toggle? get() = if (TvRecents.available() && !instead) toggle else null

    fun rows(): List<TvPref> {
        if (!TvRecents.available()) return emptyList()
        val shots = TvPref.Link(R.string.tv_pref_shots, pictures.note, state.host::allowShizuku)
        return if (on) listOf(toggle, shots) else listOf(toggle)
    }
}
