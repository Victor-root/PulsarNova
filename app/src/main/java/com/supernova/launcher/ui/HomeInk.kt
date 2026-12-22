package com.supernova.launcher.ui

import android.content.Context
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs

// The colour of what is written straight on the wallpaper.
object HomeInk {

    // What reads on the wallpaper: light, or dark where the system says dark
    // text reads on it.
    fun onWallpaper(context: Context): Int = context.getColor(
        if (WallpaperStatusIcons.darkText(context)) R.color.onLightWallpaper else R.color.onWallpaper
    )

    // The home labels' colour, for the marks drawn with them.
    fun of(context: Context, prefs: LauncherPrefs): Int = LabelStyler.parseColor(prefs.labelColor, onWallpaper(context))
}
