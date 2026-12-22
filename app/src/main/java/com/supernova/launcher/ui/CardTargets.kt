package com.supernova.launcher.ui

import android.graphics.drawable.Drawable
import com.supernova.launcher.data.LaunchTarget
import com.supernova.launcher.data.LaunchableApp

// What a card's launch target is on this phone: its app, its icon, its name.
class CardTargets(private val viewModel: LauncherViewModel) {

    // A shortcut's is its app. An uninstalled one is still named by its target.
    fun app(target: String): LaunchableApp? {
        val (body, serial) = LaunchTarget.split(target)
        val shortcut = body.contains('|')
        val pkg = body.substringBefore(if (shortcut) '|' else '/')
        val cls = if (shortcut) "" else body.substringAfter('/', "")
        if (pkg.isEmpty()) return null
        return viewModel.state.value.apps.firstOrNull {
            it.packageName == pkg && (cls.isEmpty() || it.className == cls) && it.userSerial == serial
        } ?: LaunchableApp(pkg, cls, "", serial)
    }

    fun icon(target: String): Drawable? {
        val app = app(target) ?: return null
        return shortcut(app, target)?.let(viewModel.appCatalog()::shortcutIcon) ?: viewModel.appCatalog().iconFor(app)
    }

    // The app's name, or the shortcut's; null when the target no longer
    // resolves (uninstalled).
    fun label(target: String): String? = app(target)?.let { shortcutLabel(it, target) ?: appLabel(it) }

    // The same with a shortcut's app before it, for a list of them.
    fun fullLabel(target: String): String? = app(target)?.let { app ->
        listOfNotNull(appLabel(app), shortcutLabel(app, target)).joinToString(": ").ifEmpty { null }
    }

    private fun appLabel(app: LaunchableApp): String? = app.label.takeIf { it.isNotBlank() }
        ?: viewModel.state.value.apps.firstOrNull {
            it.packageName == app.packageName && it.userSerial == app.userSerial
        }?.label

    private fun shortcutLabel(app: LaunchableApp, target: String): String? =
        shortcut(app, target)?.let { it.shortLabel ?: it.longLabel }?.toString()

    private fun shortcut(app: LaunchableApp, target: String) =
        LaunchTarget.split(target).first.takeIf { it.contains('|') }?.substringAfter('|')?.let { id ->
            viewModel.shortcutsFor(app.packageName, app.userSerial).firstOrNull { it.id == id }
        }
}
