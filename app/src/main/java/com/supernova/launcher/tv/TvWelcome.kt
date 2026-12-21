package com.supernova.launcher.tv

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.supernova.launcher.R

// One choice of the welcome: a way on, a radio (on or off) or a switch.
@Immutable
internal class TvWelcomeEntry(
    @param:androidx.annotation.StringRes val label: Int,
    @param:androidx.annotation.StringRes val note: Int?,
    val on: Boolean?,
    val radio: Boolean,
    val action: () -> Unit
)

// The first start of the TV home: what it is, how it looks, the rows of the
// video apps, the home key. Each step is a few entries the remote moves
// through; everything it sets is in the settings too.
internal class TvWelcome(private val state: TvHomeState, private val host: TvHost) {

    enum class Step(val title: Int, val text: Int) {
        WELCOME(R.string.tv_welcome_title, R.string.tv_welcome_intro),
        STYLE(R.string.tv_welcome_style_title, R.string.tv_welcome_style_text),
        ROWS(R.string.tv_welcome_rows_title, R.string.tv_welcome_rows_text),
        HOME(R.string.tv_welcome_home_title, R.string.tv_welcome_home_text)
    }

    var position by mutableIntStateOf(0)
        private set
    var index by mutableIntStateOf(0)
        private set

    // The rows step only where apps can publish rows.
    val steps: List<Step> get() = Step.entries.filter { it != Step.ROWS || state.channelsAvailable }
    val step: Step get() = steps[position.coerceIn(0, steps.lastIndex)]

    fun entries(): List<TvWelcomeEntry> {
        val store = state.store
        return when (step) {
            Step.WELCOME -> listOf(
                entry(R.string.tv_welcome_start, null, ::next),
                entry(R.string.tv_welcome_skip, null, ::finish)
            )
            Step.STYLE -> TvStore.Style.entries.map { style ->
                val label = if (style == TvStore.Style.RAIL) R.string.tv_style_rail else R.string.tv_style_classic
                TvWelcomeEntry(label, null, store.style == style, true) { store.style = style }
            } + entry(R.string.tv_welcome_continue, null, ::next)
            Step.ROWS -> listOf(
                TvWelcomeEntry(R.string.tv_custom_allow, null, state.channelsAllowed, false) {
                    if (!state.channelsAllowed) state.host.allowChannels()
                },
                TvWelcomeEntry(
                    R.string.tv_pref_web_images, R.string.tv_pref_web_images_note, store.webImages, false
                ) { store.webImages = !store.webImages },
                entry(R.string.tv_welcome_continue, null, ::next)
            )
            Step.HOME -> listOf(
                entry(R.string.tv_welcome_home_set, null, ::chooseHome),
                entry(R.string.tv_welcome_later, R.string.tv_welcome_later_note, ::finish)
            )
        }
    }

    private fun entry(label: Int, note: Int?, action: () -> Unit) = TvWelcomeEntry(label, note, null, false, action)

    fun move(dy: Int) {
        index = (index + dy).coerceIn(0, entries().lastIndex)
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
        position = (position + 1).coerceAtMost(steps.lastIndex)
        index = 0
    }

    private fun finish() {
        state.store.welcomeDone = true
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
        }
    }
}
