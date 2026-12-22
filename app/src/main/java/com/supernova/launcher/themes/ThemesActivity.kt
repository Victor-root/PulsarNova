package com.supernova.launcher.themes

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.GridLayoutManager
import com.supernova.launcher.R
import com.supernova.launcher.appGraph
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.databinding.ActivityThemesBinding
import com.supernova.launcher.ui.Animations
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.theme.CustomAccent
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.SurfaceId
import com.supernova.launcher.ui.theme.ThemeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The theme gallery (LookTheme): every theme on a little phone with the
// user's own apps, and a page to look closer at one and put it on.
class ThemesActivity : AppCompatActivity() {

    private val viewModel: LauncherViewModel by viewModels { LauncherViewModel.Factory(appGraph) }
    private lateinit var binding: ActivityThemesBinding
    private lateinit var page: ThemePage
    private lateinit var art: ThemeArt
    private val adapter = ThemesAdapter(onOpen = { openTheme(it) }, onRestore = ::restore)

    // The accent and text this screen was made with; others recreate it.
    private var appliedColors: Pair<Int, Int?>? = null
    private var pageArt: Job? = null
    private val slideMs get() = Animations.duration(viewModel.state.value.prefs, SLIDE_MS)

    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = closeTheme()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = viewModel.state.value.prefs
        appliedColors = ThemeEngine.applySettingsAccent(this, prefs) to CustomAccent.settingsText(this, prefs)
        binding = ActivityThemesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpWindow()
        art = ThemeArt(this, viewModel)
        page = ThemePage(binding, ::apply)
        binding.themesList.adapter = adapter
        binding.themesList.itemAnimator = null
        binding.themesBack.setOnClickListener { finish() }
        binding.themeBack.setOnClickListener { closeTheme() }
        onBackPressedDispatcher.addCallback(this, back)
        LookTheme.entries.firstOrNull { it.name == savedInstanceState?.getString(STATE_THEME) }?.let {
            page.withWallpaper = savedInstanceState?.getBoolean(STATE_WALLPAPER) == true
            openTheme(it, animate = false)
        }
        observe()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_THEME, page.theme?.name)
        outState.putBoolean(STATE_WALLPAPER, page.withWallpaper)
    }

    // Edge to edge, over the wallpaper, which the phones that keep the
    // current one show through a hole.
    private fun setUpWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setFormat(PixelFormat.TRANSLUCENT)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        val lightBars = resources.getBoolean(R.bool.lightSystemBars)
        WindowCompat.getInsetsController(window, binding.root).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
        val columns = (resources.configuration.screenWidthDp / CARD_DP).coerceIn(FEWEST_COLUMNS, MOST_COLUMNS)
        binding.themesList.layoutManager = GridLayoutManager(this, columns).apply {
            spanSizeLookup = adapter.spans(columns)
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            binding.themesPage.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            binding.themesList.updatePadding(bottom = bars.bottom)
            binding.themePage.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    private fun observe() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.filter { it.loaded }.map { it.prefs }.distinctUntilChanged().collect(::wear)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.filter { it.loaded && it.apps.isNotEmpty() }.map { it.prefs to it.apps }
                    .distinctUntilChanged().collectLatest { (prefs, _) -> drawCards(prefs) }
            }
        }
    }

    // The screen in the settings it changes: its own mode and colours, the
    // tick, and the way back.
    private fun wear(prefs: LauncherPrefs) {
        ThemeEngine.applyMode(this, prefs)
        val accent = CustomAccent.settingsAccent(this, prefs) ?: ThemeEngine.accentColor(this, prefs.accentColor)
        if (accent to CustomAccent.settingsText(this, prefs) != appliedColors) return recreate()
        val surface = Styles.resolve(this, prefs).of(SurfaceId.SETTINGS).surface
        listOf(binding.root, binding.themesPage, binding.themePage).forEach { it.setBackgroundColor(surface) }
        adapter.show(LookTheme.of(prefs), LookHistory.before(prefs) != null)
    }

    // The wallpapers first, which are the quick part, then the icons.
    private suspend fun drawCards(prefs: LauncherPrefs) {
        LookTheme.entries.forEach { adapter.setArt(it, art.wallpaper(it), null) }
        val sample = withContext(Dispatchers.Default) { art.sample() }
        LookTheme.entries.forEach {
            adapter.setArt(it, art.wallpaper(it), art.look(it, prefs, sample, sample.homeComponents))
        }
    }

    private fun openTheme(theme: LookTheme, animate: Boolean = true) {
        back.isEnabled = true
        page.open(theme, art.drawnWallpaper(theme), if (animate) slideMs else 0L)
        pageArt?.cancel()
        pageArt = lifecycleScope.launch {
            viewModel.state.filter { it.loaded && it.apps.isNotEmpty() }.map { it.prefs to it.apps }
                .distinctUntilChanged().collectLatest { (prefs, _) ->
                    val sample = withContext(Dispatchers.Default) { art.sample() }
                    page.setArt(art.look(theme, prefs, sample, sample.components), art.wallpaper(theme))
                }
        }
    }

    private fun closeTheme() {
        back.isEnabled = false
        pageArt?.cancel()
        page.close(slideMs)
    }

    private fun apply(theme: LookTheme, withWallpaper: Boolean) {
        viewModel.setAll(LookHistory.applying(theme, viewModel.state.value.prefs))
        // In the view model's scope: the theme's colours may recreate the
        // screen while the picture is still on its way.
        val height = maxOf(binding.root.width, binding.root.height)
        val width = minOf(binding.root.width, binding.root.height)
        if (withWallpaper) viewModel.viewModelScope.launch { art.setAsWallpaper(theme, width, height) }
        binding.themesList.scrollToPosition(0)
        closeTheme()
    }

    private fun restore() {
        LookHistory.before(viewModel.state.value.prefs)?.let { viewModel.setAll(LookHistory.restoring(it)) }
    }

    companion object {
        private const val STATE_THEME = "theme"
        private const val STATE_WALLPAPER = "wallpaper"
        private const val SLIDE_MS = 260L
        private const val CARD_DP = 180
        private const val FEWEST_COLUMNS = 2
        private const val MOST_COLUMNS = 6

        fun open(context: Context) = context.startActivity(Intent(context, ThemesActivity::class.java))
    }
}
