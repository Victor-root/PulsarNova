package com.supernova.launcher.ui.settings.preview

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.view.View
import com.supernova.launcher.appGraph
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.isSearchBar
import com.supernova.launcher.runLogged
import com.supernova.launcher.ui.SearchBarItemView
import com.supernova.launcher.ui.UnsetWidgetView
import com.supernova.launcher.ui.dp
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.SurfaceId
import com.supernova.launcher.widget.SupernovaWidgetHost

// The home screen's widgets as their providers last drew them, in views of
// their own beside the home screen's, which goes on hearing the updates.
internal class PreviewWidgets(private val context: Context) {

    private val host by lazy { SupernovaWidgetHost(context.applicationContext, SupernovaWidgetHost.HOST_ID) }
    private val views = mutableMapOf<Int, AppWidgetHostView>()

    // Null for a widget still to be set up again.
    fun infoOf(item: LauncherItem): AppWidgetProviderInfo? =
        item.appWidgetId?.let(AppWidgetManager.getInstance(context)::getAppWidgetInfo)

    fun viewOf(item: LauncherItem, prefs: LauncherPrefs): View {
        if (item.isSearchBar) return searchBar(prefs)
        val info = infoOf(item)
        val id = item.appWidgetId
        val hosted = if (info == null || id == null) null else views[id] ?: create(id, info)
        return hosted ?: unset(item, prefs)
    }

    private fun searchBar(prefs: LauncherPrefs) = SearchBarItemView(context).apply {
        bar.interactive = false
        style(prefs)
    }

    // The application context for WidgetController's reason.
    private fun create(id: Int, info: AppWidgetProviderInfo): View? =
        runLogged("create preview widget") { host.createView(context.applicationContext, id, info) }.getOrNull()
            ?.also { views[id] = it }

    // As the home screen shows a widget with nothing to draw, but for the
    // tap that would finish its setup.
    private fun unset(item: LauncherItem, prefs: LauncherPrefs): View = UnsetWidgetView(
        context, Styles.resolve(context, prefs).of(SurfaceId.CARDS), context.dp(prefs.widgetCornerRadius).toFloat()
    ).apply {
        val app = item.widgetProvider?.let(ComponentName::unflattenFromString)?.packageName
        show(item.label, app?.let { context.appGraph.catalog.appIconFor(it, item.userSerial) }, finishable = false)
    }
}
