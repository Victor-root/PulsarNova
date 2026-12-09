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
// preview, an app's name is its own or the user's, and icons carry swipes.
internal class NovaItems(private val backup: NovaBackup?, private val phone: LayoutConverter.Phone) {

    fun item(source: ForeignItem, placed: LauncherItem): LauncherItem {
        val row = backup?.rows?.get(source.id) ?: return placed
        val folder = placed.itemType == ItemType.FOLDER
        val swipeToOpen = folder && row.swipeToOpen
        val app = placed.itemType == ItemType.APP
        val up = action(row.swipeUp).takeUnless { swipeToOpen }
        val down = action(row.swipeDown)
        val named = when {
            folder -> folderIcon(row, placed)
            app -> appName(row, placed)
            else -> placed
        }
        return named.copy(
            swipeToOpen = swipeToOpen,
            previewIcon = swipeToOpen && !row.firstItemIcon,
            swipeAction = up?.first ?: placed.swipeAction,
            swipeLabel = up?.second ?: placed.swipeLabel,
            swipeActionDown = down?.first ?: placed.swipeActionDown,
            swipeLabelDown = down?.second ?: placed.swipeLabelDown
        )
    }

    // An app keeps following its own label; a title the user typed stays as
    // that copy's rename.
    private fun appName(row: NovaRow, app: LauncherItem): LauncherItem {
        val own = app.packageName?.let { pkg ->
            app.className?.let { phone.appLabel(pkg, it, app.userSerial) }
        }
        return when {
            row.customTitle -> app.copy(label = own ?: app.label, appEdit = AppOverride(customLabel = app.label))
            own != null -> app.copy(label = own)
            else -> app
        }
    }

    // A folder's icon: none but its preview unless one was picked; a picked
    // app's own icon as an app icon pick, while the app is installed; the
    // backup's picture of it otherwise.
    private fun folderIcon(row: NovaRow, folder: LauncherItem): LauncherItem {
        val app = row.iconApp?.takeIf { row.customIcon }?.let { pkg ->
            phone.activityFor(pkg, null, folder.userSerial)?.let { cls ->
                AppIconSource.nameFor(LaunchableApp(pkg, cls, label = "", userSerial = folder.userSerial))
            }
        }
        return when {
            app != null -> folder.copy(iconBase64 = null, customIconPack = AppIconSource.PACK, customIconName = app)
            row.customIcon -> folder
            else -> folder.copy(iconBase64 = null)
        }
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
