package com.supernova.launcher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.os.UserManager
import com.supernova.launcher.runLogged

// Every app shortcut on the home screen is pinned to this launcher (see
// LauncherActivity.pinShortcut). A restored layout's pins are gone when the
// layout comes from another install - Android drops a launcher's pins with
// it - so they are asked for again. Only a shortcut the app still offers
// (dynamic or manifest) can be pinned again; a pin-only one (an app's "add
// to home screen") went with the old install and only its app can make it
// again; its icon is dropped from the home screen.
internal object ShortcutPins {

    data class Owner(val packageName: String, val userSerial: Long)

    // The app shortcuts a layout holds, by app and user. Launcher actions
    // and intent items (intentUri) are no app shortcuts.
    fun wanted(items: List<LauncherItem>): Map<Owner, Set<String>> =
        items.mapNotNull(::target)
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() }

    private fun target(item: LauncherItem): Pair<Owner, String>? {
        val pkg = item.packageName
        val id = item.shortcutId
        val pinned = item.itemType == ItemType.SHORTCUT && item.intentUri == null
        return if (pinned && pkg != null && id != null) {
            Owner(pkg, item.userSerial) to id
        } else {
            null
        }
    }

    // pinShortcuts sets an app's whole pinned list, so it is the list already
    // pinned plus the missing ones; ids the app no longer has are skipped by
    // the system. Needs the home role, so it is a no-op until then.
    // Returns the items whose shortcut is still not pinned afterwards, as long
    // as their app was there to ask: the app has no such shortcut any more,
    // and the home screen drops them as the reference does.
    fun repin(context: Context, items: List<LauncherItem>): List<LauncherItem> {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        val users = context.getSystemService(UserManager::class.java)
        val isHome = runCatching { launcherApps?.hasShortcutHostPermission() }.getOrNull() == true
        if (launcherApps == null || users == null || !isHome) return emptyList()
        val gone = HashSet<Pair<Owner, String>>()
        wanted(items).forEach { (owner, ids) ->
            val user = users.getUserForSerialNumber(owner.userSerial) ?: return@forEach
            val askable = users.isUserUnlocked(user) && !users.isQuietModeEnabled(user) &&
                launcherApps.isPackageEnabled(owner.packageName, user)
            runLogged("re-pin shortcuts") {
                fun pinnedIds() = launcherApps.getShortcuts(
                    LauncherApps.ShortcutQuery()
                        .setPackage(owner.packageName)
                        .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED),
                    user
                ).orEmpty().map { it.id }
                val pinned = pinnedIds()
                val missing = ids - pinned.toSet()
                if (missing.isNotEmpty()) {
                    launcherApps.pinShortcuts(owner.packageName, pinned + missing, user)
                    if (askable) {
                        val now = pinnedIds().toSet()
                        missing.filterNot { it in now }.forEach { gone += owner to it }
                    }
                }
            }
        }
        return items.filter { target(it) in gone }
    }
}
