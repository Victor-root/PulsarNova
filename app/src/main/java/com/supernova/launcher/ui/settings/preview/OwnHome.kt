package com.supernova.launcher.ui.settings.preview

import android.content.Context
import android.content.res.Resources
import android.graphics.drawable.Drawable
import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.WorkspaceGeometry
import com.supernova.launcher.ui.ItemIcons
import com.supernova.launcher.ui.LauncherViewModel

// Cache-shared drawables have exactly one bounds; every preview draw at
// non-standard bounds must work on its own copy.
internal fun Drawable.copied(resources: Resources): Drawable =
    constantState?.newDrawable(resources)?.mutate() ?: this

// What the previews show of the user's own home screen: its pages, its apps
// and one of its folders.
internal class OwnHome(context: Context, private val viewModel: LauncherViewModel) {

    private val resources = context.resources
    private val icons = ItemIcons(context, viewModel)

    // An item's icon with its badge, as the home screen draws it; null while
    // it renders, when onLate runs once it is in.
    fun icon(item: LauncherItem, onLate: () -> Unit): Drawable? =
        icons.withPlacedBadge(bareIcon(item, onLate), item)

    // The same without its badge.
    fun bareIcon(item: LauncherItem, onLate: () -> Unit): Drawable? =
        icons.placedIcon(item, onLate)?.copied(resources)

    fun label(item: LauncherItem): String = viewModel.overrideFor(item)?.customLabel ?: item.shownLabel

    // The desktop's items on the grid in use, by page.
    fun pages(prefs: LauncherPrefs): Map<Int, List<LauncherItem>> =
        WorkspaceGeometry.fitted(viewModel.state.value.model, prefs.gridCols, prefs.gridRows).items
            .filter { it.container == ContainerType.WORKSPACE }
            .groupBy { it.page }

    fun pageCount(): Int {
        val model = viewModel.state.value.model
        val last = model.items.filter { it.container == ContainerType.WORKSPACE }.maxOfOrNull { it.page } ?: 0
        return maxOf(model.pageCount, last + 1)
    }

    // The page the home screen opens on when it has icons, else the one with
    // the most.
    fun mainPage(pages: Map<Int, List<LauncherItem>>): Int {
        fun icons(page: Int) = pages[page].orEmpty().count { it.itemType != ItemType.WIDGET }
        return viewModel.state.value.model.defaultPage.takeIf { icons(it) > 0 } ?: pages.keys.maxByOrNull(::icons) ?: 0
    }

    // The apps placed on the home screen, its main page's first, then the
    // dock's, each once.
    fun apps(): List<LaunchableApp> {
        val state = viewModel.state.value
        val pages = pages(state.prefs)
        val main = mainPage(pages)
        val placed = pages[main].orEmpty().sortedWith(compareBy({ it.cellY }, { it.cellX })) +
            pages.filterKeys { it != main }.toSortedMap().values.flatten() + viewModel.dockItems()
        val installed = state.apps.associateBy { Triple(it.userSerial, it.packageName, it.className) }
        return placed.filter { it.itemType == ItemType.APP }
            .mapNotNull { installed[Triple(it.userSerial, it.packageName, it.className)] }
            .distinct()
    }

    // The home screen's fullest folder that draws its members, so the folder
    // settings show on it; null without one worth showing.
    fun folder(): LauncherItem? = viewModel.state.value.model.items
        .filter { it.itemType == ItemType.FOLDER && it.container != ContainerType.FOLDER }
        .filter { it.iconBase64.isNullOrEmpty() && it.customIconName == null && !it.swipeToOpen }
        .maxByOrNull { viewModel.folderMembers(it.id).size }
        ?.takeIf { viewModel.folderMembers(it.id).size >= FOLDER_MIN_MEMBERS }

    private companion object {
        const val FOLDER_MIN_MEMBERS = 3
    }
}
