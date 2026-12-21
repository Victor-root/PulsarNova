package com.supernova.launcher.tv

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification

// Turns what the notification listener reads into the TV home's list, and
// shows the popups. Runs on the listener's own thread.
internal class TvNoticeFeed(private val context: Context) {

    private val store = TvStore.of(context)
    private val popup = TvNoticePopup(context)
    private val reader = TvNoticeReader(context)

    fun refresh(all: List<StatusBarNotification>) {
        val active = all.filterNot(::isAboutPopup)
        val facts = active.map(::factsOf)
        val listed = TvNoticeRules.listed(facts)
        val before = TvNotices.list.value.associateBy { it.key }
        val notices = active.filter { it.key in listed }
            .mapNotNull { sbn -> before[sbn.key]?.takeIf { it.time == sbn.postTime } ?: reader.read(sbn) }
            .sortedByDescending { it.time }
        store.rememberNoticeApps(notices.map { it.app.packageName })
        val summaries = facts.filter { it.summary && it.key !in listed }.associate { it.groupKey to it.key }
        TvNotices.publish(notices, summaries, store.noticeApps.mapNotNull(reader::appOf))
    }

    fun posted(sbn: StatusBarNotification, ranking: RankingMap?) {
        val wanted = store.popups && !TvNotices.watched && sbn.packageName !in store.popupsMuted && !isAboutPopup(sbn)
        if (!wanted || !Settings.canDrawOverlays(context) || !screenOn()) return
        val notification = sbn.notification
        val extras = notification.extras
        val before = TvNotices.list.value.firstOrNull { it.key == sbn.key }
        val post = TvNoticeRules.Post(
            clearable = sbn.isClearable,
            summary = notification.has(Notification.FLAG_GROUP_SUMMARY),
            important = important(sbn, ranking) && !notification.isRecommendation,
            onlyAlertOnce = notification.has(Notification.FLAG_ONLY_ALERT_ONCE),
            words = extras.words(),
            wordsBefore = before?.let { words(it.title, it.text) }
        )
        if (TvNoticeRules.popsUp(post)) reader.read(sbn)?.let(popup::show)
    }

    fun removed(sbn: StatusBarNotification) = popup.forget(sbn.key)

    fun disconnected() = TvNotices.disconnect()

    // Android's own notice that we draw over other apps, up for as long as a
    // popup is.
    private fun isAboutPopup(sbn: StatusBarNotification) =
        sbn.packageName == SYSTEM && sbn.tag.orEmpty().endsWith("AlertWindowNotification - " + context.packageName)

    private fun screenOn() = context.getSystemService(PowerManager::class.java).isInteractive

    private fun important(sbn: StatusBarNotification, ranking: RankingMap?): Boolean {
        val rank = Ranking()
        if (ranking?.getRanking(sbn.key, rank) != true) return true
        return rank.importance >= NotificationManager.IMPORTANCE_DEFAULT && rank.matchesInterruptionFilter()
    }

    private fun factsOf(sbn: StatusBarNotification) = TvNoticeRules.Facts(
        key = sbn.key,
        groupKey = sbn.groupKey.orEmpty(),
        summary = sbn.notification.has(Notification.FLAG_GROUP_SUMMARY),
        hasContent = sbn.notification.extras.words().isNotBlank(),
        recommendation = sbn.notification.isRecommendation
    )

    private companion object {
        const val SYSTEM = "android"
    }
}
