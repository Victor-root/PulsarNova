package com.supernova.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.supernova.launcher.data.ChoicePref
import com.supernova.launcher.data.Pref
import com.supernova.launcher.data.PrefSpec
import com.supernova.launcher.data.PrefWrite
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class LabReceiver : BroadcastReceiver() {
    @Suppress("UNCHECKED_CAST")
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra("page")?.let { page ->
            val id = context.resources.getIdentifier(page, "string", context.packageName)
            context.startActivity(Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SECTION_TITLE_RES, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            return
        }
        if (intent.hasExtra("themes")) {
            context.startActivity(Intent(context, com.supernova.launcher.themes.ThemesActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            return
        }
        intent.getStringExtra("launch")?.let { key ->
            runBlocking { repeat(4) { context.appGraph.preferences.recordLaunch(key) } }
            return
        }
        intent.getStringExtra("place")?.let { place ->
            runBlocking {
                val prefs = context.appGraph.preferences
                val now = com.supernova.launcher.ui.SearchBarConfig.decode(prefs.flow.first().searchBarConfig)
                val drawer = now.drawer.copy(placement = place, enabled = place != "HIDDEN")
                prefs.setAll(listOf(PrefWrite(Pref.searchBarConfig as PrefSpec<Any>, now.copy(drawer = drawer).encode())))
            }
            return
        }
        val (name, raw) = intent.getStringExtra("set")!!.split("=", limit = 2)
        val spec = Pref::class.java.declaredFields.onEach { it.isAccessible = true }
            .mapNotNull { runCatching { it.get(Pref) }.getOrNull() as? PrefSpec<*> }.first { it.key.name == name }
        val value: Any = if (spec is ChoicePref<*>) spec.choices.first { (it as Enum<*>).name == raw }
        else when {
            raw == "true" || raw == "false" -> raw.toBoolean()
            raw.endsWith("f") -> raw.toFloat()
            else -> raw.toIntOrNull() ?: raw
        }
        runBlocking { context.appGraph.preferences.setAll(listOf(PrefWrite(spec as PrefSpec<Any>, value))) }
    }
}
