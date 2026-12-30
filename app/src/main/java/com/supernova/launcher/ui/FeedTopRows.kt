package com.supernova.launcher.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.isNotEmpty
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.ui.theme.ResolvedSurface

// What the feed page has over its cards: the apps opened most, in rows of the
// drawer's columns, then the shortcuts opened most as chips. A row keeps its
// room while there are fewer apps than it could hold.
class FeedTopRows(
    private val context: Context,
    private val viewModel: LauncherViewModel,
    private val host: Host
) {

    interface Host {
        // The drawer's column count, and how it draws an app in a row this tall.
        fun rowLook(rowPx: Int): Pair<Int, FrequentAppsRowView.CellLook>
        fun iconFor(app: LaunchableApp): Drawable?
        fun openApp(view: View, app: LaunchableApp)
        fun holdApp(view: View, app: LaunchableApp)

        // Null once its app dropped it.
        fun shortcutLabel(shortcut: ShortcutRef): CharSequence?
        fun openShortcut(view: View, shortcut: ShortcutRef)
    }

    private val rows = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        setPadding(0, context.dp(TOP_DP), 0, context.dp(BOTTOM_DP))
    }

    // The rows as the settings have them; null for none.
    fun view(page: ResolvedSurface): View? {
        val prefs = viewModel.state.value.prefs
        rows.removeAllViews()
        if (prefs.feedShowFrequent) addApps(prefs.feedFrequentRows, page)
        if (prefs.feedShowShortcuts) addShortcuts(prefs.feedShortcutRows, page)
        return rows.takeIf { it.isNotEmpty() }
    }

    private fun addApps(count: Int, page: ResolvedSurface) {
        val rowPx = context.dp(ROW_DP)
        val (columns, look) = host.rowLook(rowPx)
        val apps = viewModel.frequentApps(columns * count)
        if (apps.isEmpty()) {
            val empty = FrequentAppsRowView(context)
            empty.bindEmpty(
                context.getString(R.string.drawer_no_frequent_apps), page.text,
                heightPx = rowPx * count, lowerPx = context.dp(EMPTY_LOWER_DP)
            )
            rows.addView(empty)
            return
        }
        for (row in 0 until count) {
            val entries = apps.drop(row * columns).take(columns).map { app ->
                FrequentAppsRowView.Entry(
                    app.label, host.iconFor(app), onLongPress = { view -> host.holdApp(view, app) }
                ) { view -> host.openApp(view, app) }
            }
            val line = FrequentAppsRowView(context)
            line.bindLabeled(entries, page.text, columns, sidePaddingDp = 0, look = look)
            rows.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowPx))
        }
    }

    private fun addShortcuts(count: Int, page: ResolvedSurface) {
        val catalog = viewModel.appCatalog()
        val apps = viewModel.state.value.apps
        val chips = viewModel.frequentShortcuts().mapNotNull { shortcut ->
            val label = host.shortcutLabel(shortcut) ?: return@mapNotNull null
            val app = apps.firstOrNull {
                it.packageName == shortcut.packageName && it.userSerial == shortcut.userSerial
            }
            ShortcutChip(label.toString(), app?.let(catalog::iconFor)) { view -> host.openShortcut(view, shortcut) }
        }
        if (chips.isEmpty()) return
        val flow = FlowLayout(context).apply {
            horizontalGap = context.dp(ShortcutChip.GAP_DP)
            verticalGap = context.dp(ShortcutChip.GAP_DP)
            maxLines = count
            if (rows.isNotEmpty()) setPadding(0, context.dp(CHIPS_TOP_DP), 0, 0)
        }
        val fill = ShortcutChip.veil(page.accent)
        chips.forEach { flow.addView(ShortcutChip.view(context, it, fill, page.text)) }
        rows.addView(flow)
    }

    // As measured on the reference.
    private companion object {
        const val TOP_DP = 10
        const val BOTTOM_DP = 16
        const val ROW_DP = 134
        const val CHIPS_TOP_DP = 8
        const val EMPTY_LOWER_DP = 9
    }
}
