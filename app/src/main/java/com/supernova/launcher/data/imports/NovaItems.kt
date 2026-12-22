package com.supernova.launcher.data.imports

import com.supernova.launcher.data.AppIconSource
import com.supernova.launcher.data.AppOverride
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.GestureAction

// A placed item as the backup's own columns say it: a folder opens on a swipe
// or on a tap, its icon is a picture the user picked, its first item or its
// preview, an app keeps the icon picked for it, and icons carry swipes. The
// drawer's own edits of its apps with them.
internal class NovaItems(private val backup: NovaBackup?, private val phone: LayoutConverter.Phone) {

    fun item(source: ForeignItem, placed: LauncherItem): LauncherItem {
        val row = backup?.rows?.get(source.id) ?: return placed
        val folder = placed.itemType == ItemType.FOLDER
        val swipeToOpen = folder && row.swipeToOpen
        val up = action(row.swipeUp).takeUnless { swipeToOpen }
        val down = action(row.swipeDown)
        val drawn = when {
            folder -> folderIcon(row, placed)
            placed.itemType == ItemType.APP && row.customIcon -> placed.copy(
                appEdit = edit(NovaIcon(row.iconApp, source.icon), placed.userSerial).takeUnless { it.isEmpty() }
            )
            // Its cells' padding, taken off this one.
            placed.itemType == ItemType.WIDGET && row.unpadded -> placed.copy(widgetPadding = 0)
            else -> placed
        }
        return drawn.copy(
            swipeToOpen = swipeToOpen,
            swipeAction = up?.first ?: placed.swipeAction,
            swipeLabel = up?.second ?: placed.swipeLabel,
            swipeActionDown = down?.first ?: placed.swipeActionDown,
            swipeLabelDown = down?.second ?: placed.swipeLabelDown
        )
    }

    // A folder's icon: none but its preview unless one was picked; a picked
    // app's own icon as an app icon pick, while the app is installed; the
    // backup's picture of it otherwise.
    private fun folderIcon(row: NovaRow, folder: LauncherItem): LauncherItem {
        val app = row.iconApp?.takeIf { row.customIcon }?.let { ownIconOf(it, folder.userSerial) }
        return when {
            app != null -> folder.copy(iconBase64 = null, customIconPack = AppIconSource.PACK, customIconName = app)
            row.customIcon -> folder
            else -> folder.copy(iconBase64 = null)
        }
    }

    // The drawer's renamed apps and picked icons, by the apps' keys.
    fun drawerEdits(): Map<String, AppOverride> = backup?.apps.orEmpty().mapNotNull { edited ->
        val app = edited.app
        val key = phone.activityFor(app.packageName, app.className, app.userSerial)
            ?.let { "${app.userSerial}/${app.packageName}/$it" }
        key?.to(edit(edited.icon, app.userSerial).copy(customLabel = edited.title))
    }.filterNot { (_, edit) -> edit.isEmpty() }.toMap()

    private fun edit(icon: NovaIcon?, userSerial: Long): AppOverride {
        val app = icon?.app?.let { ownIconOf(it, userSerial) }
        return if (app != null) {
            AppOverride(iconPackPackage = AppIconSource.PACK, iconDrawableName = app)
        } else {
            AppOverride(iconBase64 = icon?.let(NovaIcons::whole)?.let(phone.encodeIcon))
        }
    }

    // An installed app's own icon, as an icon pick names it.
    private fun ownIconOf(pkg: String, userSerial: Long): String? =
        phone.activityFor(pkg, null, userSerial)?.let { cls ->
            AppIconSource.nameFor(LaunchableApp(pkg, cls, label = "", userSerial = userSerial))
        }

    // A swipe as "label$intent": an app as its component, one of the
    // launcher's own actions as Supernova's.
    private fun action(raw: String?): Pair<String, String>? {
        val intent = IntentText.parse(raw) ?: return null
        val label = raw.orEmpty().substringBefore(LABEL_END, "")
        val own = intent.extras[LayoutConverter.OWN_ACTION]
        return when {
            own == FIRST_ITEM -> ActionShortcut.encode(GestureAction.LAUNCH_FOLDER_ITEM, "0") to label
            own != null ->
                LayoutConverter.ownAction(own, intent.extras[LayoutConverter.PAGE_NUMBER])?.let { it to label }
            else -> intent.component?.let { (pkg, cls) -> "$pkg/$cls" to label }
        }
    }

    private companion object {
        const val LABEL_END = "$#Intent"
        const val FIRST_ITEM = "FIRST_ITEM_IN_FOLDER"
    }
}
