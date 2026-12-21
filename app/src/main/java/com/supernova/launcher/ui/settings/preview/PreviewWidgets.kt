package com.supernova.launcher.ui.settings.preview

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.TextView
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.runLogged
import com.supernova.launcher.widget.SupernovaWidgetHost

// The home screen's widgets as their providers last drew them, in views of
// their own beside the home screen's, which goes on hearing the updates.
internal class PreviewWidgets(private val context: Context) {

    private val host by lazy { SupernovaWidgetHost(context.applicationContext, SupernovaWidgetHost.HOST_ID) }
    private val views = mutableMapOf<Int, AppWidgetHostView>()

    // Null for a widget still to be set up again.
    fun infoOf(item: LauncherItem): AppWidgetProviderInfo? =
        item.appWidgetId?.let(AppWidgetManager.getInstance(context)::getAppWidgetInfo)

    fun viewOf(item: LauncherItem): View {
        val info = infoOf(item)
        val id = item.appWidgetId
        return if (info == null || id == null) named(item) else views[id] ?: create(id, info) ?: named(item)
    }

    // The application context for WidgetController's reason.
    private fun create(id: Int, info: AppWidgetProviderInfo): View? =
        runLogged("create preview widget") { host.createView(context.applicationContext, id, info) }.getOrNull()
            ?.also { views[id] = it }

    // A widget with nothing to draw, by its name.
    private fun named(item: LauncherItem): View = TextView(context).apply {
        setBackgroundResource(R.drawable.bg_widget_fallback)
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        text = item.label
    }
}
