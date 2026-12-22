package com.supernova.launcher.ui.settings

import android.content.Context
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import com.supernova.launcher.ui.theme.ThemeEngine
import kotlin.math.roundToInt

// The Dock's and the App drawer's background opacity is one value, the
// page's "Background opacity" pref, set from that page or from the Style
// sheet. The sheet used to store its own (style.alpha), which then overrode
// the page's slider for good; a stored one is cleared as either is moved.
// Values here are percents, as both sliders show them. An alpha is stored by
// day and by night; the one in force is the one read and cleared.
object SurfaceOpacity {

    fun handles(id: SurfaceId): Boolean = id == SurfaceId.DOCK || id == SurfaceId.DRAWER

    // What is drawn: an alpha the sheet stored before, else the pref.
    fun effective(context: Context, prefs: LauncherPrefs, id: SurfaceId): Int =
        ((stored(context, prefs, id) ?: pref(prefs, id)) * PERCENT).roundToInt()

    // The alpha stored for the surface in the mode in force, day or night.
    fun stored(context: Context, prefs: LauncherPrefs, id: SurfaceId): Float? =
        StyleConfig.decode(prefs.styleConfig).styleFor(id, ThemeEngine.isNight(context, prefs)).alpha

    // The page's slider before anything was set: Default in the sheet.
    fun defaultPercent(id: SurfaceId): Int = (pref(LauncherPrefs(), id) * PERCENT).roundToInt()

    // From the page's slider.
    fun set(context: Context, viewModel: LauncherViewModel, id: SurfaceId, percent: Int) {
        val prefs = viewModel.state.value.prefs
        setPref(viewModel, id, percent)
        if (stored(context, prefs, id) != null) {
            viewModel.set(Pref.styleConfig, withoutAlpha(context, prefs, id))
        }
    }

    // The sheet clears style.alpha itself, in the config it is editing.
    fun setPref(viewModel: LauncherViewModel, id: SurfaceId, percent: Int) {
        val value = percent / PERCENT
        when (id) {
            SurfaceId.DOCK -> viewModel.set(Pref.dockBgOpacity, value)
            SurfaceId.DRAWER -> viewModel.set(Pref.drawerBgOpacity, value)
            else -> Unit
        }
    }

    // A slider position drawn before it is written: the page's live preview,
    // the sheet's strip.
    fun preview(context: Context, prefs: LauncherPrefs, id: SurfaceId, percent: Int): LauncherPrefs {
        val cleared = prefs.copy(styleConfig = withoutAlpha(context, prefs, id))
        val value = percent / PERCENT
        return when (id) {
            SurfaceId.DOCK -> cleared.copy(dockBgOpacity = value)
            SurfaceId.DRAWER -> cleared.copy(drawerBgOpacity = value)
            else -> prefs
        }
    }

    private fun pref(prefs: LauncherPrefs, id: SurfaceId): Float =
        if (id == SurfaceId.DRAWER) prefs.drawerBgOpacity else prefs.dockBgOpacity

    private fun withoutAlpha(context: Context, prefs: LauncherPrefs, id: SurfaceId): String {
        val config = StyleConfig.decode(prefs.styleConfig)
        val night = id in config.night && ThemeEngine.isNight(context, prefs)
        return config.with(id, config.styleFor(id, night).copy(alpha = null), night).encode()
    }

    private const val PERCENT = 100f
}
