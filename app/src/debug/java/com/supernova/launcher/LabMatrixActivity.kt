package com.supernova.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.settings.Choice
import com.supernova.launcher.ui.settings.SettingItem
import com.supernova.launcher.ui.settings.SettingsCatalogue
import com.supernova.launcher.ui.settings.preview.SettingsPreviewView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class LabMatrixActivity : AppCompatActivity() {
    private val viewModel: LauncherViewModel by viewModels { LauncherViewModel.Factory(appGraph) }
    private var choice: Choice? = null
    private var color: ((String) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val host = FrameLayout(this); setContentView(host)
        val preview = SettingsPreviewView(this); host.addView(preview)
        val only = intent.getStringExtra("only")
        lifecycleScope.launch {
            viewModel.state.first { it.loaded && it.iconsReady }
            delay(1500)
            val sections = SettingsCatalogue.sections(this@LabMatrixActivity, viewModel, SettingsCatalogue.Actions(
                pickChoice = { choice = it }, pickColor = { _, _, _, p -> color = p }))
            for (s in sections) {
                val kind = s.items.filterIsInstance<SettingItem.Preview>().firstOrNull()?.kind ?: continue
                val name = getString(s.title)
                if (only != null && only != kind.name) continue
                for (item in s.items) {
                    val p0 = viewModel.state.value.prefs
                    if (item is SettingItem.Preview || item is SettingItem.Header || item is SettingItem.Accordion) continue
                    val label = getString(item.title)
                    if (!item.shownIn(p0)) { log(name, label, "HIDDEN"); continue }
                    val base = shot(preview, kind, p0)
                    val tries: List<() -> Unit> = when (item) {
                        is SettingItem.Toggle -> listOf({ item.set(!item.get(p0)) })
                        is SettingItem.Slider -> listOf(item.min, item.max).filter { it != item.get(p0) }.map { v -> { item.set(v) } }
                        is SettingItem.Row -> {
                            choice = null; color = null
                            if (listOf("Icon pack", "Reset").none { label.contains(it) }) runCatching { item.onClick() }
                            val c = choice; val k = color
                            when {
                                c != null -> c.labels.indices.filter { it != c.selected }.map { i -> { c.onPick(i) } }
                                k != null -> listOf({ k("#FF00FF00") })
                                else -> emptyList()
                            }
                        }
                        else -> emptyList()
                    }
                    if (tries.isEmpty()) { log(name, label, "MANUAL ${item::class.simpleName}"); continue }
                    val diffs = mutableListOf<Int>()
                    for (t in tries) {
                        t(); withTimeoutOrNull(1500) { viewModel.state.first { it.prefs != p0 } }; delay(120)
                        withTimeoutOrNull(3000) { viewModel.state.first { it.iconsReady } }
                        diffs += diff(base, shot(preview, kind, viewModel.state.value.prefs))
                        restore(p0)
                    }
                    log(name, label, (if (diffs.all { it > 0 }) "OK" else if (diffs.any { it > 0 }) "PARTIAL" else "NONE") + " $diffs")
                }
            }
            Log.i("MATRIX", "END")
        }
    }

    private suspend fun restore(p: LauncherPrefs) {
        appGraph.preferences.writeAll(p)
        withTimeoutOrNull(1500) { viewModel.state.first { it.prefs == p } }; delay(80)
    }

    private fun log(s: String, l: String, r: String) = Log.i("MATRIX", "$s | $l | $r")

    private fun shot(v: SettingsPreviewView, kind: com.supernova.launcher.ui.settings.PreviewKind, p: LauncherPrefs): Bitmap {
        v.bind(kind, p, viewModel)
        val w = resources.displayMetrics.widthPixels - 96
        fun lay() {
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, 0))
            v.layout(0, 0, w, v.measuredHeight)
        }
        lay(); v.tick(p); lay()
        val b = Bitmap.createBitmap(w, v.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b)); return b
    }

    private fun diff(a: Bitmap, b: Bitmap): Int {
        if (a.width != b.width || a.height != b.height) return 999999
        val x = IntArray(a.width * a.height); val y = IntArray(x.size)
        a.getPixels(x, 0, a.width, 0, 0, a.width, a.height); b.getPixels(y, 0, a.width, 0, 0, a.width, a.height)
        return x.indices.count { x[it] != y[it] }
    }
}
