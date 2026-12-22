package com.supernova.launcher.widget

import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import com.supernova.launcher.data.SearchBarItem

// The launcher's search bar as the picker and a drag carry a widget: by a
// provider's description. No such provider is installed, so nothing but its
// name and spans may be read.
object SearchBarWidget {
    private val PROVIDER = ComponentName.unflattenFromString(SearchBarItem.PROVIDER)

    fun info(): AppWidgetProviderInfo = AppWidgetProviderInfo().apply { provider = PROVIDER }

    fun isIt(info: AppWidgetProviderInfo): Boolean = info.provider == PROVIDER
}
