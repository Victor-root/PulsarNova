package com.supernova.launcher.onboarding

import android.content.Context
import android.graphics.drawable.Drawable
import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherModel
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.settings.preview.OwnHome

// The items the live preview stands for: the home screen's first page and
// its dock.
internal fun LauncherModel.previewed(): List<LauncherItem> = items.filter {
    it.container == ContainerType.DOCK || it.container == ContainerType.WORKSPACE && it.page == 0
}

// An app drawn with its own icon, which PreviewIcons can redraw in any look.
internal fun LauncherItem.isPlainApp(): Boolean = itemType == ItemType.APP && appEdit == null

// The icons the preview takes from the home screen as they are: folders,
// shortcuts and icons picked by hand, which a quick start run again meets.
internal class PlacedIcons(context: Context, viewModel: LauncherViewModel) {

    private val home = OwnHome(context, viewModel)

    // By item id; onLate runs once an icon missing here has been drawn.
    fun of(model: LauncherModel, onLate: () -> Unit): Map<String, Drawable> = model.previewed()
        .filterNot { it.isPlainApp() || it.itemType == ItemType.WIDGET }
        .mapNotNull { item -> home.bareIcon(item, onLate)?.let { item.id to it } }
        .toMap()
}
