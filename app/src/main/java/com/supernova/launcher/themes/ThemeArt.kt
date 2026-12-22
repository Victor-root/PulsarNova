package com.supernova.launcher.themes

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.runLogged
import com.supernova.launcher.ui.LauncherViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

// What the gallery's phones are drawn from: the themes' wallpapers at a
// phone's size, and the user's apps in each theme's look.
internal class ThemeArt(context: Context, private val viewModel: LauncherViewModel) {

    private val context = context.applicationContext
    private val icons = ThemeIcons(this.context)
    private val wallpapers = ConcurrentHashMap<LookTheme, Bitmap>()

    fun sample(): ThemeSample = ThemeSample(context, viewModel)

    fun drawnWallpaper(theme: LookTheme): Bitmap? = wallpapers[theme]

    suspend fun wallpaper(theme: LookTheme): Bitmap = withContext(Dispatchers.Default) {
        wallpapers[theme] ?: theme.wallpaper.draw(WALLPAPER_WIDTH, WALLPAPER_HEIGHT).also { wallpapers[theme] = it }
    }

    suspend fun look(
        theme: LookTheme, prefs: LauncherPrefs, sample: ThemeSample, components: List<String>
    ): ThemePhoneView.Look = withContext(Dispatchers.Default) {
        val worn = theme.on(prefs)
        ThemePhoneView.Look(worn, sample, icons.draw(theme, worn, components))
    }

    // The home screen's wallpaper only; the lock screen keeps its own.
    suspend fun setAsWallpaper(theme: LookTheme, width: Int, height: Int) {
        val done = withContext(Dispatchers.IO) {
            runLogged("set a theme's wallpaper") {
                val manager = WallpaperManager.getInstance(context)
                check(manager.isSetWallpaperAllowed) { "setting the wallpaper is not allowed" }
                val picture = theme.wallpaper.draw(width, height)
                manager.setBitmap(picture, null, true, WallpaperManager.FLAG_SYSTEM)
                picture.recycle()
            }.isSuccess
        }
        if (!done) Toast.makeText(context, R.string.wallpaper_set_failed, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val WALLPAPER_WIDTH = 540
        const val WALLPAPER_HEIGHT = 1026
    }
}
