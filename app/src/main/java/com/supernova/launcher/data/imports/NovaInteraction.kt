package com.supernova.launcher.data.imports

import com.supernova.launcher.data.WIDGET_PADDING_DP
import com.supernova.launcher.data.LauncherPrefs

// A .novabackup's switches for drag and drop, items over one another, undoing
// a removal, animations and what goes with the home screen's edges. One the
// backup leaves out has its default; what that launcher always does is set too:
// it keeps the page the user left.
internal object NovaInteraction {

    fun applied(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs = prefs.copy(
        dropTargets = flag(nova, "show_drop_targets", false),
        undoRemove = flag(nova, "show_undo_bar", true),
        disableAnimations = flag(nova, "disable_animations", false),
        hideStatusBar = !flag(nova, "show_notification_bar", true),
        homeReturnToDefaultPage = false,
        widgetPadding = WIDGET_PADDING_DP,
        widgetOverlap = flag(nova, "widget_overlap", false),
        overlapWhenPlacing = flag(nova, "widget_overlap_when_placing", false),
        showScrims = flag(nova, "dock_show_shadow", false),
        wallpaperZoom = flag(nova, "wallpaper_zoom_effects", true),
        transparentStatus = flag(nova, "notification_bar_transparency", true),
        transparentNav = flag(nova, "navigation_bar_transparency", true)
    )

    private fun flag(nova: Map<String, String>, key: String, default: Boolean): Boolean =
        nova[key]?.toBooleanStrictOrNull() ?: default
}
