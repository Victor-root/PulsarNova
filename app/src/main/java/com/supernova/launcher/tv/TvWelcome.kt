package com.supernova.launcher.tv

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.supernova.launcher.R

// One choice of the welcome: a way on, a radio (on or off), or a row of the
// settings as it is there.
@Immutable
internal class TvWelcomeEntry(
    val label: TvLabel,
    val note: TvLabel?,
    val radio: Boolean? = null,
    val row: TvPref.Row? = null,
    val action: () -> Unit
)

// The preview says what a choice does.
private fun setting(row: TvPref.Row) =
    TvWelcomeEntry(row.name, row.note.takeIf { row !is TvPref.Choice }, row = row) { TvSettings.press(row) }

private fun entry(label: Int, note: Int?, action: () -> Unit) =
    TvWelcomeEntry(TvLabel.Res(label), note?.let(TvLabel::Res), action = action)

// The first start of the TV home: what it is, how it looks, what it shows, the
// home key. Each step is a few entries the remote moves through; everything it
// sets is in the settings too.
internal class TvWelcome(private val state: TvHomeState, private val host: TvHost) {

    // [preview]: the home itself, small, follows the choices.
    enum class Step(val title: Int, val text: Int, val preview: Boolean) {
        WELCOME(R.string.tv_welcome_title, R.string.tv_welcome_intro, false),
        STYLE(R.string.tv_welcome_style_title, R.string.tv_welcome_style_text, true),
        LOOK(R.string.tv_welcome_look_title, R.string.tv_welcome_look_text, true),
        EXTRAS(R.string.tv_welcome_extras_title, R.string.tv_welcome_extras_text, false),
        HOME(R.string.tv_welcome_home_title, R.string.tv_welcome_home_text, false)
    }

    var position by mutableIntStateOf(0)
        private set
    var index by mutableIntStateOf(0)
        private set

    val step: Step get() = Step.entries[position]

    // The style under the focus, that the preview shows before it is chosen.
    val styleShown: TvStore.Style?
        get() = if (step == Step.STYLE) TvStore.Style.entries.getOrNull(index) else null

    fun entries(): List<TvWelcomeEntry> {
        val store = state.store
        return when (step) {
            Step.WELCOME -> listOf(
                entry(R.string.tv_welcome_start, null, ::next),
                entry(R.string.tv_welcome_skip, null, ::finish)
            )
            Step.STYLE -> listOf(
                style(TvStore.Style.RAIL, R.string.tv_style_rail, R.string.tv_style_rail_note),
                style(TvStore.Style.CLASSIC, R.string.tv_style_classic, R.string.tv_style_classic_note)
            ) + rows() + onward()
            Step.LOOK -> listOf(
                setting(TvSharedPrefs.tileSize(store)),
                setting(TvSharedPrefs.background(store)),
                setting(TvSharedPrefs.clock(store))
            ) + onward()
            Step.EXTRAS -> listOfNotNull(
                setting(TvSharedPrefs.popups(state.center)),
                state.recents.offered?.let(::setting)
            ) + onward()
            Step.HOME -> listOf(
                entry(R.string.tv_welcome_home_set, null, ::chooseHome),
                entry(R.string.tv_welcome_later, R.string.tv_welcome_later_note, ::finish)
            )
        }
    }

    private fun style(style: TvStore.Style, label: Int, note: Int) =
        TvWelcomeEntry(TvLabel.Res(label), TvLabel.Res(note), radio = state.store.style == style) {
            state.store.style = style
        }

    // The rows of the video apps, that both styles are made for, only where
    // apps can publish some.
    private fun rows(): List<TvWelcomeEntry> {
        if (!state.channelsAvailable) return emptyList()
        val allow = TvPref.Toggle(
            R.string.tv_welcome_rows_title, R.string.tv_welcome_rows_note, state.channelsAllowed
        ) {
            if (!state.channelsAllowed) host.allowChannels()
        }
        return (listOf(allow) + TvSharedPrefs.web(state)).map(::setting)
    }

    private fun onward() = entry(R.string.tv_welcome_continue, null, ::next)

    fun move(dx: Int, dy: Int) {
        val entries = entries()
        if (dy != 0) index = (index + dy).coerceIn(0, entries.lastIndex)
        else TvSettings.turn(entries.getOrNull(index)?.row, dx)
    }

    fun activate() {
        entries().getOrNull(index)?.action?.invoke()
    }

    // Back to the step before; the first one stays.
    fun back() {
        if (position > 0) {
            position--
            index = 0
        }
    }

    private fun next() {
        position = (position + 1).coerceAtMost(Step.entries.lastIndex)
        index = 0
    }

    private fun finish() {
        state.store.welcomeDone = true
        state.samples = emptyList()
        state.open(TvScreen.HOME)
        state.reset()
    }

    // Android's own window alone when nothing else keeps the Home key (a home
    // the TV ships with a higher priority does); the ways to do it otherwise.
    private fun chooseHome() {
        finish()
        val setup = state.setup
        if (setup.methods.first() == TvSetup.Method.SYSTEM && setup.overriding.isEmpty()) {
            host.requestHome()
        } else {
            state.open(TvScreen.SETUP)
            state.setupPlace.welcoming = true
        }
    }
}
