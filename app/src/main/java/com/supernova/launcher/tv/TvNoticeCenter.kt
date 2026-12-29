package com.supernova.launcher.tv

import android.app.PendingIntent
import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supernova.launcher.R

// A button of a notification: what tapping it does, one of its app's own
// actions, or the way to dismiss it.
internal sealed interface TvNoticeButton {
    data object Open : TvNoticeButton
    class Act(val action: TvNoticeAction) : TvNoticeButton
    data object Dismiss : TvNoticeButton
}

// What the panel asks of the screen it is on.
internal interface TvNoticeHost {
    fun ask(access: TvAccess)
    // False when what [from] had left to do can't be done any more.
    fun send(intent: PendingIntent, from: String): Boolean
}

// The notifications panel: what it lists, and where the focus is in it.
// [onOpened] once one of them has opened its app.
internal class TvNoticeCenter(
    private val store: TvStore,
    private val host: TvNoticeHost,
    private val onOpened: () -> Unit
) {

    // Android lets PulsarNova read the notifications, and draw over apps.
    var allowed by mutableStateOf(false)
        private set
    var overlayAllowed by mutableStateOf(false)
        private set
    // And hear the remote's keys whatever is on screen.
    var keysAllowed by mutableStateOf(false)
        private set

    fun refresh(context: Context) {
        allowed = TvAccess.NOTICES.given(context)
        overlayAllowed = TvAccess.OVERLAY.given(context)
        keysAllowed = TvAccess.KEYS.given(context)
    }

    // The ones that can be dismissed, then the lasting ones.
    var notices by mutableStateOf<List<TvNotice>>(emptyList())
        private set
    val count by derivedStateOf { notices.count { !it.lasting } }

    // The focused notification (-1 for the "clear all" button) and its button.
    var index by mutableIntStateOf(0)
        private set
    var button by mutableIntStateOf(0)
        private set

    // The list changes under the focus: it stays with its notification, or
    // takes the one that came in its place.
    fun update(list: List<TvNotice>) {
        val focused = notices.getOrNull(index)?.key
        notices = list.sortedBy { it.lasting }
        val now = notices.indexOfFirst { it.key == focused }
        when {
            now >= 0 -> index = now
            index >= 0 || count == 0 -> {
                index = index.coerceIn(0, (notices.size - 1).coerceAtLeast(0))
                button = 0
            }
        }
        val last = notices.getOrNull(index)?.let { buttons(it).lastIndex } ?: 0
        button = button.coerceIn(0, last.coerceAtLeast(0))
    }

    fun reset() {
        index = 0
        button = 0
    }

    fun buttons(notice: TvNotice): List<TvNoticeButton> = buildList {
        if (notice.open != null) add(TvNoticeButton.Open)
        notice.actions.forEach { add(TvNoticeButton.Act(it)) }
        if (!notice.lasting) add(TvNoticeButton.Dismiss)
    }

    fun move(dx: Int, dy: Int) {
        if (!allowed) return
        if (dy != 0) {
            val next = (index + dy).coerceIn(if (count > 0) -1 else 0, (notices.size - 1).coerceAtLeast(0))
            if (next != index) {
                index = next
                button = 0
            }
        } else {
            val last = notices.getOrNull(index)?.let { buttons(it).lastIndex } ?: return
            button = (button + dx).coerceIn(0, last.coerceAtLeast(0))
        }
    }

    fun activate() {
        val notice = notices.getOrNull(index)
        when {
            !allowed -> host.ask(TvAccess.NOTICES)
            index < 0 -> TvNotices.dismiss(notices.filter { !it.lasting })
            notice != null -> press(notice, buttons(notice).getOrNull(button))
        }
    }

    private fun press(notice: TvNotice, button: TvNoticeButton?) {
        when (button) {
            // Android leaves it to who shows a notification to clear it once opened.
            TvNoticeButton.Open -> if (notice.open != null && host.send(notice.open, notice.app.label)) {
                if (notice.autoCancel) TvNotices.dismiss(listOf(notice))
                onOpened()
            }
            is TvNoticeButton.Act -> host.send(button.action.intent, notice.app.label)
            TvNoticeButton.Dismiss -> TvNotices.dismiss(listOf(notice))
            null -> Unit
        }
    }

    // Popups need both permissions: turning them on asks for the first one
    // missing.
    val popupsOn get() = store.popups && allowed && overlayAllowed

    fun setPopups(on: Boolean) {
        store.popups = on
        when {
            !on -> Unit
            !allowed -> host.ask(TvAccess.NOTICES)
            !overlayAllowed -> host.ask(TvAccess.OVERLAY)
        }
    }

    // The same for the key that opens the panel over any app.
    val anywhereOn get() = store.noticesAnywhere && allowed && keysAllowed

    fun setAnywhere(on: Boolean) {
        store.noticesAnywhere = on
        when {
            !on -> Unit
            !allowed -> host.ask(TvAccess.NOTICES)
            !keysAllowed -> host.ask(TvAccess.KEYS)
        }
    }
}

// The apps whose notifications pop up: those seen posting some, then the
// others that can be opened.
internal class TvNoticeApps(private val state: TvHomeState) {

    var posting by mutableStateOf<List<TvNoticeApp>>(emptyList())
    var index by mutableIntStateOf(0)
        private set

    fun reset() {
        index = 0
    }

    val entries by derivedStateOf {
        val first = posting.map { Triple(it.packageName, it.label, TvEntryIcon(it.icon, it.adaptiveIcon)) }
        val known = first.mapTo(HashSet()) { it.first }
        val others = state.apps.filter { it.packageName !in known }
            .map { Triple(it.packageName, it.label, TvEntryIcon(it.icon, it.adaptiveIcon)) }
        first.map { entry(it, R.string.tv_popup_app_posted) } + others.map { entry(it, null) }
    }

    private fun entry(app: Triple<String, String, TvEntryIcon>, note: Int?): TvCustomEntry {
        val (pkg, label, icon) = app
        val store = state.store
        val on = pkg !in store.popupsMuted
        return TvCustomEntry(TvLabel.Text(label), note?.let(TvLabel::Res), icon, on) {
            store.popupsMuted = if (on) store.popupsMuted + pkg else store.popupsMuted - pkg
        }
    }

    fun move(dx: Int, dy: Int) {
        if (dy != 0) index = (index + dy).coerceIn(0, (entries.size - 1).coerceAtLeast(0))
        else if (dx > 0) activate()
    }

    fun activate() {
        entries.getOrNull(index)?.action?.invoke()
    }
}
