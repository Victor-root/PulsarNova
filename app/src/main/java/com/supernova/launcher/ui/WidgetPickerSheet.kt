package com.supernova.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.supernova.launcher.R
import com.supernova.launcher.databinding.SheetWidgetPickerBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The standalone add-widget sheet (the popup menu's per-app "Widgets" row).
// The home edit mode hosts the same adapter in an in-activity sheet.
object WidgetPickerSheet {

    fun show(
        activity: AppCompatActivity,
        cellWidthPx: Int,
        cellHeightPx: Int,
        cols: Int,
        rows: Int,
        // Non-null narrows the sheet to one app (the popup-menu "Widgets"
        // row); the empty state then means "this app has none".
        filterPackage: String? = null,
        // Narrows the list further (Replace offers search widgets only).
        filter: ((AppWidgetProviderInfo) -> Boolean)? = null,
        onPicked: (AppWidgetProviderInfo) -> Unit,
        onPickShortcut: ((ShortcutTarget) -> Unit)? = null,
        // How the sheet draws its icons; the launcher's own customizations.
        icons: WidgetPickerIcons = WidgetPickerIcons()
    ) {
        val surface = activity.getColor(R.color.widgetSheet)
        val binding = SheetWidgetPickerBinding.inflate(LayoutInflater.from(readableContext(activity, surface)))
        // The sheet runs under the nav bar; its list pads out.
        val dialog = BottomSheetDialog(activity, R.style.ThemeOverlay_Supernova_BottomSheet_EdgeToEdge)
        OpenDialogs.track(dialog)
        dialog.setContentView(binding.root)
        val singleApp = filterPackage != null
        fitToBars(binding, tall = singleApp)
        if (singleApp) dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED

        val adapter = WidgetPickerAdapter(
            onPickWidget = { info ->
                dialog.dismiss()
                onPicked(info)
            },
            onPickShortcut = { target ->
                dialog.dismiss()
                onPickShortcut?.invoke(target)
            }
        )
        binding.widgetPickerRecycler.layoutManager = LinearLayoutManager(activity)
        binding.widgetPickerRecycler.adapter = adapter
        binding.widgetPickerRecycler.itemAnimator = null

        // A single-app picker has nothing to browse: its app's name takes the
        // search's place. The general picker is searchable and starts collapsed.
        adapter.singleApp = singleApp
        binding.widgetPickerTitle.isVisible = singleApp
        binding.widgetSearch.visibility = if (singleApp) View.GONE else View.VISIBLE
        binding.widgetSearch.doAfterTextChanged { adapter.filter(it?.toString().orEmpty()) }
        sayNoMatches(activity, binding, adapter)
        // Searching opens the sheet fully, above the keyboard.
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        binding.widgetSearch.setOnFocusChangeListener { _, focused ->
            if (focused) dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        }

        activity.lifecycleScope.launch {
            // The launcher's own row goes where its shortcuts can: not among
            // search widgets, nor in a card. It heads the list, so it shows
            // at once while the apps load.
            val own = if (singleApp || filter != null || onPickShortcut == null) null
            else withContext(Dispatchers.Default) { WidgetPickerGroups.launcherGroup(activity, icons) }
            own?.let { adapter.submit(listOf(it), expandAll = false) }
            val groups = withContext(Dispatchers.Default) {
                listOfNotNull(own) + WidgetPickerGroups.build(
                    activity, cellWidthPx, cellHeightPx, cols, rows, filterPackage, filter, icons
                )
            }
            if (singleApp) binding.widgetPickerTitle.text = groups.firstOrNull()?.label
            if (groups.isEmpty()) {
                binding.widgetPickerEmpty.visibility = View.VISIBLE
                binding.widgetSearch.visibility = View.GONE
            }
            adapter.submit(groups, expandAll = singleApp)
        }

        dialog.show()
    }

    // tall: open to a little under the status bar whatever the list holds.
    private fun fitToBars(binding: SheetWidgetPickerBinding, tall: Boolean) {
        val list = binding.widgetPickerRecycler
        val listPadding = list.paddingBottom
        if (tall) {
            list.updateLayoutParams<LinearLayout.LayoutParams> {
                height = 0
                weight = 1f
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            list.updatePadding(bottom = listPadding + bars.bottom)
            if (tall) {
                val height = root.rootView.height - bars.top - root.dp(TOP_GAP_DP)
                if (height != root.layoutParams.height) root.updateLayoutParams { this.height = height }
            }
            insets
        }
    }

    private const val TOP_GAP_DP = 9

    // A search that found nothing says so, in the line an empty picker uses.
    private fun sayNoMatches(
        activity: AppCompatActivity,
        binding: SheetWidgetPickerBinding,
        adapter: WidgetPickerAdapter
    ) {
        adapter.onNoMatches = { none ->
            if (!adapter.isEmpty) {
                binding.widgetPickerEmpty.text = activity.getString(
                    R.string.widget_search_no_matches, binding.widgetSearch.text.toString().trim()
                )
                binding.widgetPickerEmpty.visibility = if (none) View.VISIBLE else View.GONE
            }
        }
    }

    // The picker's text and icons are the theme's: a dark sheet in light mode
    // got dark grey text on it (#498). Views made from this context take them
    // from the day or the night resources, whichever reads on the sheet's own
    // color. The theme is applied afresh (not
    // the activity's own), so what layouts read through it comes from the
    // chosen resources too.
    fun readableContext(context: Context, surface: Int): Context {
        val dark = com.supernova.launcher.ui.theme.Styles.DARK_TEXT
        val night = com.supernova.launcher.ui.theme.Contrast.readableOn(surface, dark, Color.WHITE) != dark
        // The whole configuration, so the app's own language (an override
        // of the activity's on Android 12 and older) carries over.
        val config = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        return ContextThemeWrapper(context, R.style.Theme_Supernova).apply { applyOverrideConfiguration(config) }
    }
}
