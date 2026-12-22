package com.supernova.launcher.themes

import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityThemesBinding
import com.supernova.launcher.ui.Motion
import com.supernova.launcher.ui.dp

// One theme's page: the home screen, the drawer and a folder in it, the
// wallpaper to go with it, and Apply.
internal class ThemePage(private val binding: ActivityThemesBinding, onApply: (LookTheme, Boolean) -> Unit) {

    private val context = binding.root.context
    private val scenes = Scenes()

    var theme: LookTheme? = null
        private set

    // Whether the theme's wallpaper comes with it.
    var withWallpaper: Boolean
        get() = binding.themeWallpaper.checkedButtonId == R.id.themeWallpaperTheme
        set(value) = binding.themeWallpaper.check(if (value) R.id.themeWallpaperTheme else R.id.themeWallpaperOwn)

    init {
        binding.themeScenes.layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
        binding.themeScenes.adapter = scenes
        binding.themeScenes.itemAnimator = null
        LinearSnapHelper().attachToRecyclerView(binding.themeScenes)
        binding.themeWallpaper.addOnButtonCheckedListener { _, _, checked ->
            if (checked) showWallpaperChoice()
        }
        binding.themeApply.setOnClickListener { theme?.let { onApply(it, withWallpaper) } }
        if (context.resources.configuration.screenHeightDp < LOW_SCREEN_DP) placeSideBySide()
        showWallpaperChoice()
    }

    fun open(theme: LookTheme, wallpaper: Bitmap?, durationMs: Long) {
        this.theme = theme
        binding.themeName.setText(theme.labelRes)
        scenes.look = null
        scenes.wallpaper = wallpaper
        scenes.redraw()
        binding.themeScenes.scrollToPosition(0)
        val page = binding.themePage
        page.animate().cancel()
        page.isVisible = true
        page.translationX = if (durationMs > 0) away() else 0f
        page.animate().translationX(0f).setDuration(durationMs).setInterpolator(Motion.OUT)
            .withEndAction { binding.themesPage.isVisible = false }.start()
    }

    fun setArt(look: ThemePhoneView.Look, wallpaper: Bitmap) {
        scenes.look = look
        scenes.wallpaper = wallpaper
        scenes.redraw()
    }

    fun close(durationMs: Long) {
        theme = null
        binding.themesPage.isVisible = true
        binding.themePage.animate().translationX(away()).setDuration(durationMs).setInterpolator(Motion.OUT)
            .withEndAction { binding.themePage.isVisible = false }.start()
    }

    private fun away(): Float {
        val rtl = binding.root.layoutDirection == View.LAYOUT_DIRECTION_RTL
        return binding.root.width.toFloat() * if (rtl) -1 else 1
    }

    private fun showWallpaperChoice() {
        binding.themeWallpaperHint.setText(
            if (withWallpaper) R.string.theme_wallpaper_replaces else R.string.theme_wallpaper_keeps
        )
        scenes.redraw()
    }

    private fun placeSideBySide() {
        binding.themeBody.orientation = LinearLayout.HORIZONTAL
        binding.themeScenesFrame.layoutParams =
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        binding.themeChoices.layoutParams =
            LinearLayout.LayoutParams(context.dp(CHOICES_WIDTH_DP), ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private inner class Scenes : RecyclerView.Adapter<Scenes.Holder>() {

        inner class Holder(val phone: ThemePhoneView) : RecyclerView.ViewHolder(phone)

        var look: ThemePhoneView.Look? = null
        var wallpaper: Bitmap? = null

        fun redraw() = notifyItemRangeChanged(0, itemCount)

        override fun getItemCount(): Int = ThemePhoneView.Scene.entries.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
            ThemePhoneView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
                ).apply { setMargins(context.dp(GAP_DP), 0, context.dp(GAP_DP), 0) }
            }
        )

        override fun onBindViewHolder(holder: Holder, position: Int) = holder.phone.show(
            ThemePhoneView.Scene.entries[position], look, wallpaper, ownWallpaper = !withWallpaper
        )
    }

    private companion object {
        const val LOW_SCREEN_DP = 480
        const val CHOICES_WIDTH_DP = 320
        const val GAP_DP = 8
    }
}
