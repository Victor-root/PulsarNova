package com.supernova.launcher.tv

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.supernova.launcher.R

@Immutable
internal class TvEntryIcon(val image: ImageBitmap, val adaptive: Boolean)

// One line of a panel's list: a switch (a row of the home, an app), or a way
// in (an app's rows, a permission to give).
@Immutable
internal class TvCustomEntry(
    val label: TvLabel,
    val note: TvLabel?,
    val icon: TvEntryIcon?,
    val on: Boolean?,
    val action: () -> Unit
)

// The apps' rows to add and remove: what the panel lists, and where the focus
// is in it.
internal class TvCustomizer(private val state: TvHomeState) {

    // The app whose rows are listed, if any, and the entry the focus is on.
    var app by mutableStateOf<String?>(null)
        private set
    var index by mutableIntStateOf(0)
        private set

    fun reset() {
        app = null
        index = 0
    }

    // Back from an app's rows to the list of apps.
    fun up() {
        app = null
    }

    // The permission to ask for, or the "up next" row and the apps that
    // publish rows, or one app's rows.
    fun entries(): List<TvCustomEntry> {
        val shown = app
        return when {
            !state.channelsAllowed -> listOf(
                TvCustomEntry(
                    TvLabel.Res(R.string.tv_custom_allow), TvLabel.Res(R.string.tv_pref_channels_allow_note),
                    null, null, state.host::allowChannels
                )
            )
            shown != null -> state.listings.channels.filter { it.packageName == shown }.map { channel ->
                val on = state.channelShown(channel)
                TvCustomEntry(TvLabel.Text(channel.name), null, null, on) { show(channel, !on) }
            }
            else -> listOf(sectionEntry(TvStore.Section.RESUME, R.string.tv_pref_resume_note),
                sectionEntry(TvStore.Section.CONTINUE, R.string.tv_pref_continue_note)) + apps()
        }
    }

    private fun apps(): List<TvCustomEntry> =
        state.listings.channels.groupBy { it.packageName }.mapNotNull { (pkg, channels) ->
            val owner = state.appOf(pkg) ?: return@mapNotNull null
            val shown = channels.count(state::channelShown)
            val icon = TvEntryIcon(owner.icon, owner.adaptiveIcon)
            TvCustomEntry(TvLabel.Text(owner.label), TvLabel.Shown(shown, channels.size), icon, null) {
                app = pkg
                index = 0
            }
        }

    private fun sectionEntry(section: TvStore.Section, note: Int): TvCustomEntry {
        val on = section in state.store.sections
        return TvCustomEntry(TvLabel.Res(section.title), TvLabel.Res(note), null, on) { state.setSection(section, !on) }
    }

    private fun show(channel: TvChannel, shown: Boolean) {
        state.store.showChannel(channel.key, shown)
        state.clampFocus()
    }

    // Up and down along the entries, right acts on one, left leaves an app.
    fun move(dx: Int, dy: Int) {
        val all = entries()
        when {
            dy != 0 -> index = (index + dy).coerceIn(0, (all.size - 1).coerceAtLeast(0))
            dx < 0 && app != null -> up()
            dx > 0 -> all.getOrNull(index)?.action?.invoke()
        }
    }

    fun activate() {
        entries().getOrNull(index)?.action?.invoke()
    }
}
