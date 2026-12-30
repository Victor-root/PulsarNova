package com.supernova.launcher.tv

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.WorkerThread
import androidx.core.content.edit

// The apps used last, as Android keeps count of them (its "usage access"),
// for the list that two presses of Home open over any app.
internal object TvRecents {

    // An app and when it was last on screen.
    data class Used(val packageName: String, val time: Long)

    private const val DAY_MS = 86_400_000L
    private const val LOOK_BACK_MS = 7 * DAY_MS
    private const val MOST = 10
    // The value of the system setting read below that opens its own list.
    private const val SYSTEM_LIST = 1
    // An app is still seen leaving the screen a moment after it was closed.
    private const val CLOSING_MS = 3000L

    // The home can wait unseen behind an app from Android 11 on.
    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.R)
    fun available(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    // Some TVs have a list of their own on two presses, that this one then
    // takes the place of (TvHomeService).
    @SuppressLint("DiscouragedApi")
    fun needsHomeService(context: Context): Boolean {
        val setting = context.resources.getIdentifier("config_doubleTapOnHomeBehavior", "integer", "android")
        return available() && setting != 0 && context.resources.getInteger(setting) == SYSTEM_LIST
    }

    // What it still has to be given.
    fun missing(context: Context): List<TvAccess> =
        (if (needsHomeService(context)) listOf(TvAccess.USAGE, TvAccess.HOME_KEY) else listOf(TvAccess.USAGE))
            .filterNot { it.given(context) }

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.R)
    fun on(context: Context): Boolean =
        available() && TvStore.of(context).recents && missing(context).isEmpty()

    // Everything seen on screen these last days, the latest first: apps, but
    // system screens too.
    @WorkerThread
    fun used(context: Context): List<Used> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val now = System.currentTimeMillis()
        return context.getSystemService(UsageStatsManager::class.java)
            .queryAndAggregateUsageStats(now - LOOK_BACK_MS, now)
            .values.filter { it.lastTimeVisible > 0 && it.packageName != context.packageName }
            .map { Used(it.packageName, it.lastTimeVisible) }
            .sortedByDescending { it.time }
    }

    // What the list shows of [used]: apps that can be opened, the ones closed
    // from it left out until they are used again.
    fun listed(used: List<Used>, apps: Set<String>, closed: Map<String, Long>): List<Used> =
        used.filter { it.packageName in apps && it.time > (closed[it.packageName] ?: -CLOSING_MS) + CLOSING_MS }
            .take(MOST)

    private fun prefs(context: Context) = context.getSharedPreferences("tv_recents", Context.MODE_PRIVATE)

    fun closed(context: Context): Map<String, Long> =
        prefs(context).all.mapNotNull { (name, time) -> (time as? Long)?.let { name to it } }.toMap()

    // Stops the app, outright with Shizuku; without it, Android stops what it
    // had left running. Either way it leaves the list.
    @WorkerThread
    fun close(context: Context, packageName: String) {
        prefs(context).edit { putLong(packageName, System.currentTimeMillis()) }
        TvShots.forget(context, packageName)
        val stopped = TvShizuku.open("am", "force-stop", packageName)?.use { it.readBytes() } != null
        if (!stopped) context.getSystemService(ActivityManager::class.java).killBackgroundProcesses(packageName)
    }

    // An uninstalled app leaves no trace behind.
    fun forget(context: Context, packageName: String) {
        prefs(context).edit { remove(packageName) }
        TvShots.forget(context, packageName)
    }
}
