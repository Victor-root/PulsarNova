package com.supernova.launcher.data.imports

import com.supernova.launcher.data.BadgeLimits
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.ui.BadgeDrawable
import com.supernova.launcher.ui.BadgePosition
import com.supernova.launcher.ui.BadgeStyle

// A .novabackup's notification badges as Supernova's: on or off, the style,
// the corner, the size, and for Numeric dots the corner radius, the outline
// and the colours. A setting the backup does not state stays as it was.
internal object NovaBadges {

    fun applied(nova: Map<String, String>, prefs: LauncherPrefs): LauncherPrefs {
        // "outline:surface:text:size:radius": the size is 12, 14 or 16 (Small,
        // Medium, Large), the radius 0 to 8, the outline a colour or "#0".
        val look = nova["unread_count_badge_style"]?.split(':')
        val colours = colours(nova)
        return prefs.copy(
            badges = nova["unread_count"]?.toBooleanStrictOrNull() ?: prefs.badges,
            badgeStyle = STYLES[nova["unread_count_provider"]]?.name ?: prefs.badgeStyle,
            badgePosition = BadgePosition.entries.firstOrNull { it.name == nova["unread_count_position"] }
                ?: prefs.badgePosition,
            badgeScale = look?.getOrNull(SIZE)?.toFloatOrNull()?.let { Pref.badgeScale.clamped(it / SMALL_SIZE) }
                ?: prefs.badgeScale,
            badgeCornerRadius = look?.getOrNull(RADIUS)?.toIntOrNull()
                ?.let { Pref.badgeCornerRadius.clamped(it * BadgeLimits.CORNER_ROUND / MAX_RADIUS) }
                ?: prefs.badgeCornerRadius,
            badgeOutline = look?.getOrNull(OUTLINE)?.let { it != NO_OUTLINE } ?: prefs.badgeOutline,
            badgeColor = colours?.first?.unlessDefault(BadgeDrawable.DEFAULT_NUMERIC_COLOR) ?: prefs.badgeColor,
            badgeTextColor = colours?.second?.unlessDefault(BadgeDrawable.DEFAULT_TEXT_COLOR) ?: prefs.badgeTextColor,
            popupNotifications = nova["popup_menu_include_notifications"]?.toBooleanStrictOrNull()
                ?: prefs.popupNotifications
        )
    }

    // A colour that is the badge's own default is left unset, so Dots stay the
    // icon's colour.
    private fun String.unlessDefault(default: Int): String =
        takeUnless { it.equals("#%08X".format(default), ignoreCase = true) }.orEmpty()

    // The badge's surface and text are a slot of the surface colours, night's
    // first; only plain colours carry over, a tile of the system palette stays
    // the default.
    private fun colours(nova: Map<String, String>): Pair<String, String>? =
        listOf("color_scheme_night", "color_scheme_day").firstNotNullOfOrNull { key ->
            val block = NovaColors.blocks(nova[key]).getOrNull(SLOT)
            val surface = block?.let { NovaColors.spec(it[NovaColors.SURFACE]).fixed }
            val text = block?.let { NovaColors.spec(it[NovaColors.TEXT]).fixed }
            if (surface != null && text != null) surface to text else null
        }

    // The provider key: Dynamic badges are "COUNTLESS".
    private val STYLES = mapOf(
        "DOTS" to BadgeStyle.DOTS, "NUMERIC" to BadgeStyle.NUMERIC, "COUNTLESS" to BadgeStyle.DYNAMIC
    )

    private const val OUTLINE = 0
    private const val SIZE = 3
    private const val RADIUS = 4
    private const val NO_OUTLINE = "#0"
    private const val SMALL_SIZE = 12f
    private const val MAX_RADIUS = 8
    private const val SLOT = 12
}
