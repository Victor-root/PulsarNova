package com.supernova.launcher.data

// The search bar placed on a page: a widget item of the launcher's own, drawn
// by the launcher rather than hosted, so it never has a widget id.
object SearchBarItem {
    // Shaped like a provider's name, in no app's package: the same in every
    // build, so a layout keeps its bar from one to the other.
    const val PROVIDER = "pulsarnova/search_bar"
    const val SPAN_X = 4
    const val SPAN_Y = 1
}

// A widget's inset in its cells unless set.
const val WIDGET_PADDING_DP = 8

// How far a widget stands from its cells' edges. The search bar keeps its own.
fun LauncherItem.widgetInsetDp(prefs: LauncherPrefs): Int = if (isSearchBar) 0 else widgetPadding ?: prefs.widgetPadding

val LauncherItem.isSearchBar: Boolean
    get() = itemType == ItemType.WIDGET && widgetProvider == SearchBarItem.PROVIDER
