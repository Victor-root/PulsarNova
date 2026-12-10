package com.supernova.launcher.ui

import android.content.Context
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.SettingEnumSerializer

@kotlinx.serialization.Serializable(with = DrawerStyle.Names::class)
enum class DrawerStyle(val sideMarginDp: Int) {
    VERTICAL_GRID(SIDE_MARGIN_DP),
    PAGED_GRID(PAGES_SIDE_MARGIN_DP),
    VERTICAL_LIST(SIDE_MARGIN_DP);

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<DrawerStyle>("DrawerStyle", entries, VERTICAL_GRID)

    companion object {
        fun fromName(name: String): DrawerStyle = Names.parse(name)
    }
}

// The room the drawer keeps at each side of its columns, whatever the
// settings; the sides padding adds to it.
private const val SIDE_MARGIN_DP = 8
private const val PAGES_SIDE_MARGIN_DP = 16

fun com.supernova.launcher.data.LauncherPrefs.drawerSideDp(): Int = drawerStyle.sideMarginDp + drawerPaddingH

@kotlinx.serialization.Serializable(with = DrawerSort.Names::class)
enum class DrawerSort {
    ALPHA,
    ALPHA_REVERSE,
    INSTALL_DATE,
    MOST_USED,
    RECENTLY_USED;

    // Only the name orders have letters to scroll by.
    val byName: Boolean get() = this == ALPHA || this == ALPHA_REVERSE

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<DrawerSort>("DrawerSort", entries, ALPHA)

    companion object {
        fun fromName(name: String): DrawerSort = Names.parse(name)
    }
}

// Where the drawer's group tab bar renders. NONE hides it entirely, which
// makes group tabs unreachable - the drawer then always shows the All list.
@kotlinx.serialization.Serializable(with = DrawerTabBar.Names::class)
enum class DrawerTabBar {
    TOP,
    BOTTOM,
    NONE;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<DrawerTabBar>("DrawerTabBar", entries, TOP)

    companion object {
        fun fromName(name: String): DrawerTabBar = Names.parse(name)
    }
}

// The Tab type for the drawer's group tabs.
@kotlinx.serialization.Serializable(with = DrawerTabStyle.Names::class)
enum class DrawerTabStyle {
    PILLS,
    CLASSIC,
    BUBBLE;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<DrawerTabStyle>("DrawerTabStyle", entries, PILLS)

    companion object {
        fun fromName(name: String): DrawerTabStyle = Names.parse(name)
    }
}

// What each drawer tab shows: its name, its icon, or the icon before the name.
@kotlinx.serialization.Serializable(with = DrawerTabContent.Names::class)
enum class DrawerTabContent {
    LABEL,
    ICON,
    LABEL_AND_ICON;

    val showsIcon: Boolean get() = this != LABEL
    val showsLabel: Boolean get() = this != ICON

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<DrawerTabContent>("DrawerTabContent", entries, LABEL)
}

// Where the drawer's tabs sit in their row while they don't fill it.
@kotlinx.serialization.Serializable(with = DrawerTabAlign.Names::class)
enum class DrawerTabAlign {
    START,
    CENTER;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<DrawerTabAlign>("DrawerTabAlign", entries, START)
}

// The All tab's name: the one set for it, else the stock one.
fun LauncherPrefs.allTabName(context: Context): String =
    drawerAllTabName.ifEmpty { context.getString(R.string.drawer_all) }
