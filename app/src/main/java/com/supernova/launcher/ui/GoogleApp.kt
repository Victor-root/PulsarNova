package com.supernova.launcher.ui

import android.content.Context
import com.supernova.launcher.runLogged

// The Google app, which the home bar can open in place of the launcher's own
// search.
object GoogleApp {
    private const val PACKAGE = "com.google.android.googlequicksearchbox"

    // Whether it opened; false when the phone has no such app.
    fun open(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(PACKAGE) ?: return false
        return runLogged("open the Google app") { context.startActivity(intent) }.isSuccess
    }
}
