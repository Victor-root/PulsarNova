package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs

// A .novabackup's switches for drag and drop, undoing a removal, animations
// and the system bars over the home screen. One the backup leaves out has its
// default.
internal object NovaInteraction {

    fun applied(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs = prefs.copy(
        dropTargets = flag(nova, "show_drop_targets", false),
        undoRemove = flag(nova, "show_undo_bar", true),
        disableAnimations = flag(nova, "disable_animations", false),
        hideStatusBar = !flag(nova, "show_notification_bar", true),
        transparentStatus = flag(nova, "notification_bar_transparency", true),
        transparentNav = flag(nova, "navigation_bar_transparency", true)
    )

    private fun flag(nova: Map<String, String>, key: String, default: Boolean): Boolean =
        nova[key]?.toBooleanStrictOrNull() ?: default
}
