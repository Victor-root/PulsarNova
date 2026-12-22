package com.supernova.launcher.themes

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Drawable
import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LabelOrder
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherModel
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.ThemedGlyph
import com.supernova.launcher.data.ThemedIconPainter
import com.supernova.launcher.onboarding.PreviewIcons
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.settings.preview.OwnHome
import com.supernova.launcher.ui.theme.PaletteFactory
import com.supernova.launcher.ui.theme.ThemeEngine
import com.supernova.launcher.ui.theme.ThemedColors

// The user's own apps, as the gallery's little phones show them: the ones on
// the home screen first.
internal class ThemeSample(context: Context, viewModel: LauncherViewModel) {

    private val apps: List<LaunchableApp> =
        (OwnHome(context, viewModel).apps() + viewModel.visibleApps()).distinct().take(DRAWER_APPS)

    val components: List<String> = apps.map(::componentOf).distinct()

    // The dock's own apps, then others to fill it.
    val dock: List<LaunchableApp> = (viewModel.dockItems().mapNotNull { item ->
        apps.firstOrNull { it.packageName == item.packageName && it.className == item.className }
    } + apps.drop(COLUMNS - 1 + FOLDER_APPS) + apps).distinct().take(COLUMNS)
    private val others: List<LaunchableApp> = (apps - dock.toSet()).ifEmpty { apps }
    val row: List<LaunchableApp> = others.take(COLUMNS - 1)
    val folder: List<LaunchableApp> = others.drop(row.size).take(FOLDER_APPS).ifEmpty { row }

    // What the home screen alone shows, for the gallery's cards.
    val homeComponents: List<String> = (row + folder + dock).map(::componentOf).distinct()
    val drawer: List<LaunchableApp> = LabelOrder.sorted(apps) { it.label }

    // A row of three apps and a folder at the foot of a page, over the dock.
    val model: LauncherModel = LauncherModel(
        items = row.mapIndexed { index, app -> app.asItem(ContainerType.WORKSPACE, index).copy(cellY = ROWS - 1) } +
            LauncherItem(
                id = FOLDER_ID, itemType = ItemType.FOLDER, cellX = COLUMNS - 1, cellY = ROWS - 1
            ) + dock.mapIndexed { index, app -> app.asItem(ContainerType.DOCK, index) }
    )

    private fun LaunchableApp.asItem(container: ContainerType, index: Int) = LauncherItem(
        id = "${container.name}$index", itemType = ItemType.APP, container = container, cellX = index, rank = index,
        label = label, packageName = packageName, className = className, userSerial = userSerial
    )

    companion object {
        const val COLUMNS = 4
        const val ROWS = 5
        const val FOLDER_ID = "folder"
        private const val FOLDER_APPS = 6
        private const val DRAWER_APPS = 28

        fun componentOf(app: LaunchableApp): String = "${app.packageName}/${app.className}"
    }
}

// The sample's icons in each theme's look, drawn once.
internal class ThemeIcons(private val context: Context) {

    private val plain = PreviewIcons(context, ::iconOf)
    private val themed = HashMap<LookTheme, PreviewIcons>()

    // Off the main thread: a few milliseconds an icon.
    fun draw(theme: LookTheme, prefs: LauncherPrefs, components: List<String>): Map<String, Drawable> {
        val drawer = if (prefs.themedIcons) themedFor(theme, prefs) else plain
        // The renderer leaves packs and themed icons to the launcher; here
        // the themed ones come tinted already.
        val look = prefs.copy(themedIcons = false, iconPack = "")
        drawer.render(components, look)
        return drawer.cached(components, look).orEmpty()
    }

    @Synchronized
    private fun themedFor(theme: LookTheme, prefs: LauncherPrefs): PreviewIcons = themed.getOrPut(theme) {
        val night = ThemeEngine.isNight(context, prefs)
        val fallback = ThemeEngine.accentColor(context, prefs.accentColor)
        val palette = PaletteFactory.resolve(context, prefs.paletteSource, prefs.paletteSeed, fallback)
        val painter = ThemedIconPainter(
            context.resources, ThemedColors.plate(night).of(palette), ThemedColors.glyph(night).of(palette)
        )
        PreviewIcons(context) { component ->
            iconOf(component)?.let { painter.themedLayer(it, ThemedGlyph::forApp) ?: painter.tintedCopy(it) }
        }
    }

    private fun iconOf(component: String): Drawable? = ComponentName.unflattenFromString(component)?.let { name ->
        runCatching { context.packageManager.getActivityIcon(name) }.getOrNull()
    }
}
