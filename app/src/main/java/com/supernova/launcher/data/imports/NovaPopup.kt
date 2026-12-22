package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.ui.PopupExtraRow
import com.supernova.launcher.ui.PopupMenuStyle
import com.supernova.launcher.ui.PopupRows

// The long-press menu as a backup sets it: its look and its optional rows.
internal object NovaPopup {

    fun applied(nova: Map<String, String>, prefs: LauncherPrefs): LauncherPrefs = rows(style(prefs, nova), nova)

    // The popup menu: "card:group shortcuts:corner radius:...". Without its
    // card, the menu is a bubble to each row. The colours are the popup
    // surface's, imported with the others.
    private fun style(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val config = nova["popup_menu_style_config"]?.split(':') ?: return prefs
        val card = config.getOrNull(CARD)?.toBooleanStrictOrNull()
        val radius = config.getOrNull(RADIUS)?.toIntOrNull()
        return prefs.copy(
            popupStyle = card?.let { if (it) PopupMenuStyle.BLOCK else PopupMenuStyle.PILLS } ?: prefs.popupStyle,
            popupGroupShortcuts = config.getOrNull(GROUP)?.toBooleanStrictOrNull() ?: prefs.popupGroupShortcuts,
            popupCornerRadius = radius?.let(Pref.popupCornerRadius::clamped) ?: prefs.popupCornerRadius
        )
    }

    // The menu's optional rows, a pair each: "{home:drawer}:{home:drawer}...".
    // A shorter list leaves the later ones at their defaults.
    private fun rows(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val pairs = nova["popup_menu_item_visibility"]?.trim('{', '}')?.split("}:{") ?: return prefs
        val shown = ROWS.zip(pairs).mapNotNull { (row, pair) ->
            row?.let { it to pair.split(':').map(String::toBoolean) }
        }
        fun encoded(side: Int, defaults: Set<PopupExtraRow>): String {
            val (on, off) = shown.partition { (_, places) -> places.getOrElse(side) { false } }
            return PopupRows.encode(defaults + on.map { it.first } - off.map { it.first }.toSet())
        }
        return prefs.copy(
            popupItemsHome = encoded(0, PopupRows.homeDefaults), popupItemsDrawer = encoded(1, PopupRows.drawerDefaults)
        )
    }

    // In the backup's order; the one before Hide is unknown.
    private val ROWS = listOf(
        PopupExtraRow.UNINSTALL, PopupExtraRow.PLAY_STORE, PopupExtraRow.CLOSE_APP, PopupExtraRow.RELAUNCH,
        PopupExtraRow.SAVE_APK, null, PopupExtraRow.HIDE
    )
    private const val CARD = 0
    private const val GROUP = 1
    private const val RADIUS = 2
}
