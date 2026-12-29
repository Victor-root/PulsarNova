package com.supernova.launcher.tv

import android.app.PendingIntent
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// An app that posts notifications, launchable or not (a system service).
@Immutable
internal class TvNoticeApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap,
    val adaptiveIcon: Boolean
)

@Immutable
internal class TvNoticeAction(
    val title: String,
    val intent: PendingIntent,
    // Only for a player's: Android shows those as icons, up to five of them,
    // and the others as words.
    val icon: ImageBitmap? = null
)

// One notification as the TV home shows it. [body] is its long text, shown
// once it has the focus. A [lasting] one (a VPN, a cast) can't be dismissed.
@Immutable
@Suppress("LongParameterList")
internal class TvNotice(
    val key: String,
    val groupKey: String,
    val app: TvNoticeApp,
    val title: String,
    val text: String,
    val body: String,
    val time: Long,
    val lasting: Boolean,
    val picture: ImageBitmap? = null,
    val progress: Float? = null,
    val open: PendingIntent? = null,
    val autoCancel: Boolean = false,
    val actions: List<TvNoticeAction> = emptyList()
) {
    val hasIconButtons = actions.isNotEmpty() && actions.all { it.icon != null }
}

// The notifications of the TV, between the listener service that reads them
// (TvNoticeFeed) and the home that shows them.
internal object TvNotices {

    private val current = MutableStateFlow<List<TvNotice>>(emptyList())
    private val known = MutableStateFlow<List<TvNoticeApp>>(emptyList())

    // Newest first.
    val list: StateFlow<List<TvNotice>> = current

    // Every app that has posted something since the home was installed.
    val apps: StateFlow<List<TvNoticeApp>> = known

    // The summaries left out of the list, by group.
    @Volatile
    private var summaries: Map<String, String> = emptyMap()

    @Volatile
    private var cancel: ((String) -> Unit)? = null

    // The panel is on screen: a popup would only repeat it.
    @Volatile
    var watched = false

    fun connect(cancel: (String) -> Unit) {
        this.cancel = cancel
    }

    fun disconnect() {
        cancel = null
        current.value = emptyList()
    }

    fun publish(notices: List<TvNotice>, summaries: Map<String, String>, apps: List<TvNoticeApp>) {
        this.summaries = summaries
        current.value = notices
        known.value = apps
    }

    // A group's summary goes with the last of its notifications, or it would
    // take their place in the list.
    fun dismiss(notices: List<TvNotice>) {
        val cancel = cancel ?: return
        val gone = notices.mapTo(HashSet()) { it.key }
        val groupsLeft = current.value.filter { it.key !in gone }.mapTo(HashSet()) { it.groupKey }
        val emptied = notices.mapTo(HashSet()) { it.groupKey } - groupsLeft
        (gone + emptied.mapNotNull(summaries::get)).forEach(cancel)
    }
}
