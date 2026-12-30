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

    private var available by mutableStateOf(false)
    private var allowed by mutableStateOf(false)
    private var pictures by mutableStateOf(Pictures.NO_SHIZUKU)

    fun refresh(context: Context) {
        available = TvRecents.available(context)
        allowed = TvAccess.USAGE.given(context)
        pictures = when {
            TvShizuku.allowed() -> Pictures.ON
            TvShizuku.running() -> Pictures.TO_ALLOW
            else -> Pictures.NO_SHIZUKU
        }
    }

    private val on get() = state.store.recents && allowed

    fun set(on: Boolean) {
        state.store.recents = on
        if (on && !allowed) state.host.ask(TvAccess.USAGE)
        if (!on) state.host.forgetShots()
    }

    fun rows(): List<TvPref> {
        if (!available) return emptyList()
        val note = if (allowed) R.string.tv_pref_recents_note else R.string.tv_pref_recents_needs_access
        val toggle = TvPref.Toggle(R.string.tv_recents_title, note, on, ::set)
        val shots = TvPref.Link(R.string.tv_pref_shots, pictures.note, state.host::allowShizuku)
        return if (on) listOf(toggle, shots) else listOf(toggle)
    }
}
