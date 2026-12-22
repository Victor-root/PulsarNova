package com.supernova.launcher.ui

import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.Insets
import androidx.core.widget.ImageViewCompat
import com.supernova.launcher.R
import com.supernova.launcher.data.IconGlass
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.databinding.ViewSearchOverlayBinding
import com.supernova.launcher.ui.theme.ResolvedSurface

// The look of the search overlay's top row: the window's header, or the
// full-screen sheet's pill.
class SearchHeaderStyle(private val root: View) {

    // The window's header: no pill, the app search logo and a hint on the
    // panel itself, and Play Store search at the end.
    fun window(ui: ViewSearchOverlayBinding, resolved: ResolvedSurface, hint: Boolean) {
        shape(ui, Room(WINDOW_BAR_DP, WINDOW_ICON_DP, WINDOW_ICON_GAP_DP, Insets.NONE, WINDOW_TEXT_SP))
        ui.searchPill.setPaddingRelative(root.dp(WINDOW_PAD_START_DP), 0, root.dp(WINDOW_PAD_END_DP), 0)
        ui.searchPill.background = null
        ui.searchPill.elevation = 0f
        val logo = LayerDrawable(arrayOf(part(R.drawable.ic_search_apps_dots), part(R.drawable.ic_search_apps_lens)))
        ImageViewCompat.setImageTintList(ui.searchIcon, null)
        ui.searchIcon.setImageDrawable(logo)
        // Tinted once in place: a view whose own tint is cleared clears its
        // drawable's too, and may swap the layers for copies.
        logo.getDrawable(0).setTint(resolved.text)
        logo.getDrawable(1).setTint(resolved.accent)
        ImageViewCompat.setImageTintList(ui.searchPlay, ColorStateList.valueOf(resolved.text))
        ImageViewCompat.setImageTintList(ui.searchClear, ColorStateList.valueOf(resolved.text))
        ui.searchInput.hint = if (hint) root.context.getString(R.string.search_window_hint) else null
        paintFields(ui, resolved.text, WINDOW_HINT_ALPHA)
        ui.searchTabs.setColors(resolved.text, resolved.accent)
    }

    // The full-screen sheet's pill: the home bar opened up.
    fun sheet(ui: ViewSearchOverlayBinding, prefs: LauncherPrefs, bar: ResolvedSurface) {
        val margin = Insets.of(SHEET_PILL_SIDE_DP, SHEET_PILL_TOP_DP, SHEET_PILL_SIDE_DP, SHEET_PILL_BOTTOM_DP)
        shape(ui, Room(SHEET_PILL_DP, SHEET_ICON_DP, SHEET_ICON_GAP_DP, margin, SHEET_TEXT_SP))
        ui.searchPill.setPaddingRelative(root.dp(SHEET_PILL_SIDE_DP), 0, root.dp(SHEET_PILL_SIDE_DP), 0)
        ui.searchPill.background = barBackground(prefs, bar)
        ui.searchPill.elevation = barElevation(prefs)
        ui.searchIcon.setImageResource(R.drawable.ic_search)
        ImageViewCompat.setImageTintList(ui.searchIcon, ColorStateList.valueOf(SearchBarButtons.iconTint(bar.text)))
        ImageViewCompat.setImageTintList(ui.searchClear, ColorStateList.valueOf(SearchBarButtons.iconTint(bar.text)))
        ui.searchInput.hint = if (prefs.searchWindowHint) root.context.getString(R.string.search_hint) else null
        paintFields(ui, bar.text, SHEET_HINT_ALPHA)
    }

    // The pill's room and its icon's, in dp, and the text's size.
    private class Room(
        val height: Int,
        val icon: Int,
        val iconGap: Int,
        val margin: Insets,
        val textSp: Float
    )

    private fun part(@DrawableRes id: Int): Drawable =
        checkNotNull(ContextCompat.getDrawable(root.context, id)).mutate()

    private fun shape(ui: ViewSearchOverlayBinding, room: Room) {
        (ui.searchPill.layoutParams as LinearLayout.LayoutParams).let { params ->
            params.height = root.dp(room.height)
            val margin = room.margin
            params.setMargins(root.dp(margin.left), root.dp(margin.top), root.dp(margin.right), root.dp(margin.bottom))
            ui.searchPill.layoutParams = params
        }
        (ui.searchIcon.layoutParams as LinearLayout.LayoutParams).let { params ->
            params.width = root.dp(room.icon)
            params.height = root.dp(room.icon)
            params.marginEnd = root.dp(room.iconGap)
            ui.searchIcon.layoutParams = params
        }
        ui.searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, room.textSp)
        ui.searchGhost.setTextSize(TypedValue.COMPLEX_UNIT_SP, room.textSp)
    }

    private fun paintFields(ui: ViewSearchOverlayBinding, text: Int, hintAlpha: Int) {
        ui.searchInput.setTextColor(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ui.searchInput.textCursorDrawable?.mutate()?.setTint(text)
        ui.searchInput.setHintTextColor((hintAlpha shl ALPHA_SHIFT) or (text and RGB))
        ui.searchGhost.setTextColor((GHOST_ALPHA shl ALPHA_SHIFT) or (text and RGB))
        ui.searchGhost.typeface = ui.searchInput.typeface
    }

    // The home bar's shadow, as SearchBarView draws it: none on glass, which
    // would show it through (#324: the window took the bar's shape but not
    // its shadow).
    private fun barElevation(prefs: LauncherPrefs): Float {
        val config = SearchBarConfig.decode(prefs.searchBarConfig).desktop
        val shadow = config.shadow && IconGlass.fromName(config.glass) == IconGlass.OFF
        return if (shadow) root.dp(BAR_SHADOW_DP) else 0f
    }

    // The sheet's bar is the home bar opened up: the same glass or fill,
    // radius, opacity, outline and shadow.
    private fun barBackground(prefs: LauncherPrefs, bar: ResolvedSurface): Drawable {
        val config = SearchBarConfig.decode(prefs.searchBarConfig).desktop
        val radius = root.dp(config.radius.coerceIn(0, DesktopSearchBarConfig.MAX_RADIUS).toFloat())
        val alpha = (config.alpha.coerceIn(0f, 1f) * OPAQUE).toInt()
        val glass = IconGlass.fromName(config.glass)
        if (glass != IconGlass.OFF) {
            return GlassPillDrawable(glass, radius).also { it.alpha = alpha }
        }
        return GradientDrawable().apply {
            cornerRadius = radius
            if (config.wireframe) {
                val width = root.dp(DesktopSearchBarConfig.WIREFRAME_DP.toFloat()).toInt()
                setStroke(width, bar.surface or (OPAQUE shl ALPHA_SHIFT))
            } else {
                setColor((alpha shl ALPHA_SHIFT) or (bar.surface and RGB))
            }
        }
    }

    companion object {
        // The window's header, as measured on the reference.
        const val WINDOW_BAR_DP = 48
        private const val WINDOW_ICON_DP = 30
        private const val WINDOW_ICON_GAP_DP = 18
        private const val WINDOW_PAD_START_DP = 16
        private const val WINDOW_PAD_END_DP = 12
        private const val WINDOW_TEXT_SP = 18f
        private const val WINDOW_HINT_ALPHA = 0x80

        private const val SHEET_PILL_DP = 48
        private const val SHEET_ICON_DP = 22
        private const val SHEET_ICON_GAP_DP = 16
        private const val SHEET_PILL_SIDE_DP = 16
        private const val SHEET_PILL_TOP_DP = 8
        private const val SHEET_PILL_BOTTOM_DP = 4
        private const val SHEET_TEXT_SP = 16f
        private const val SHEET_HINT_ALPHA = 0x99

        private const val GHOST_ALPHA = 0x80
        private const val OPAQUE = 255
        private const val ALPHA_SHIFT = 24
        private const val RGB = 0xFFFFFF
        private const val BAR_SHADOW_DP = 4f
    }
}
