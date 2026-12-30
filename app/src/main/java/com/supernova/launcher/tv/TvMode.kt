package com.supernova.launcher.tv

import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

// One APK for phones and TVs. On a TV, the TV home answers the Home key
// (the TvHome alias) and the phone one (LauncherActivity) stays out of the
// way; a phone keeps the manifest's defaults, which are the other way round.
internal object TvMode {

    fun isTv(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            context.getSystemService(UiModeManager::class.java)?.currentModeType ==
            Configuration.UI_MODE_TYPE_TELEVISION

    fun apply(context: Context) {
        if (!isTv(context)) return
        enable(context, "com.supernova.launcher.tv.TvHome", true)
        enable(context, "com.supernova.launcher.LauncherActivity", false)
        val service = TvHomeService::class.java.name
        if (enable(context, service, TvRecents.needsHomeService(context))) relistServices(context)
    }

    // Android lists the accessibility services anew when an app as a whole
    // changes, not for one of its parts: until a restart it would not know
    // the one just turned on. The two states mean the same for the app.
    private fun relistServices(context: Context) {
        val pm = context.packageManager
        val now = pm.getApplicationEnabledSetting(context.packageName)
        val other = if (now == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }
        pm.setApplicationEnabledSetting(context.packageName, other, PackageManager.DONT_KILL_APP)
    }

    // True when it was not already so.
    private fun enable(context: Context, className: String, on: Boolean): Boolean {
        val pm = context.packageManager
        val component = ComponentName(context.packageName, className)
        val wanted = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if (pm.getComponentEnabledSetting(component) == wanted) return false
        pm.setComponentEnabledSetting(component, wanted, PackageManager.DONT_KILL_APP)
        return true
    }
}
