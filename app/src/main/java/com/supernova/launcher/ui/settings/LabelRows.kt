package com.supernova.launcher.ui.settings

import androidx.annotation.StringRes
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.ui.LabelConfig
import com.supernova.launcher.ui.LabelContext
import com.supernova.launcher.ui.LabelFont
import com.supernova.launcher.ui.LabelStyler
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.labelConfigWith
import com.supernova.launcher.ui.labelShadowed
import com.supernova.launcher.ui.labelSingleLine

// The Label group of the Home screen, Dock, App drawer and Folders pages. The
// home screen's options are the ones the others follow until given their own.

private const val SIZE_MIN = 9
private const val SIZE_MAX = 18

private val insideLabels = listOf(
    R.string.label_size, R.string.label_font, R.string.label_shadow, R.string.label_single_line
)

internal fun desktopLabels(rows: SettingsCatalogue.Rows): SettingItem = SettingItem.LabelGroup(
    R.string.label_group,
    shown = { it.showLabels },
    setShown = { rows.viewModel.set(Pref.showLabels, it) },
    sizeMin = SIZE_MIN, sizeMax = SIZE_MAX,
    size = { it.labelSize },
    setSize = { rows.viewModel.set(Pref.labelSize, it) },
    sizeDisplay = { rows.context.getString(R.string.label_size_value, it) },
    font = { rows.context.getString(EnumLabels.of(it.labelFont)) },
    pickFont = {
        rows.fontPick(rows.viewModel.state.value.prefs.labelFont) { rows.viewModel.set(Pref.labelFont, it) }
    },
    shadow = { it.labelShadow },
    setShadow = { rows.viewModel.set(Pref.labelShadow, it) },
    singleLine = { it.labelSingleLine },
    setSingleLine = { rows.viewModel.set(Pref.labelSingleLine, it) },
    previewSize = { p, v -> p.copy(labelSize = v) },
    searchTitles = listOf(R.string.show_labels) + insideLabels
)

internal fun surfaceLabels(
    rows: SettingsCatalogue.Rows,
    surface: LabelContext,
    @StringRes title: Int,
    shown: (LauncherPrefs) -> Boolean,
    setShown: (Boolean) -> Unit
): SettingItem.LabelGroup {
    val viewModel = rows.viewModel
    fun font(prefs: LauncherPrefs): LabelFont =
        LabelConfig.decode(prefs.labelConfig).of(surface).font?.let(LabelFont::fromName) ?: prefs.labelFont
    return SettingItem.LabelGroup(
        title,
        shown = shown,
        setShown = setShown,
        sizeMin = SIZE_MIN, sizeMax = SIZE_MAX,
        size = { LabelStyler.sizeFor(surface, it) },
        setSize = { size -> viewModel.updateLabelOverride(surface) { it.copy(size = size) } },
        sizeDisplay = { rows.context.getString(R.string.label_size_value, it) },
        font = { rows.context.getString(EnumLabels.of(font(it))) },
        pickFont = {
            rows.fontPick(font(viewModel.state.value.prefs)) { font ->
                viewModel.updateLabelOverride(surface) { it.copy(font = font.name) }
            }
        },
        shadow = { labelShadowed(surface, it) },
        setShadow = { on -> viewModel.updateLabelOverride(surface) { it.copy(shadow = on) } },
        singleLine = { labelSingleLine(surface, it) },
        setSingleLine = { on -> viewModel.updateLabelOverride(surface) { it.copy(singleLine = on) } },
        previewSize = { prefs, size ->
            prefs.copy(labelConfig = labelConfigWith(prefs, surface) { it.copy(size = size) }.encode())
        },
        searchTitles = insideLabels
    )
}

// The page's even row spacing (#347), with its labels: it only does something
// where they show and may take two lines, so it greys while they don't and
// leads to the group that says so.
internal fun evenRowsItem(
    viewModel: LauncherViewModel,
    surface: LabelContext,
    @StringRes labels: Int,
    shown: (LauncherPrefs) -> Boolean
): SettingItem = SettingItem.Toggle(
    R.string.label_even_rows,
    get = { LabelStyler.evenRows(surface, it) },
    set = { on ->
        viewModel.setAll(LabelStyler.evenRowsWrites(surface, on, viewModel.state.value.prefs))
    },
    subtitle = R.string.label_even_rows_summary
).boxed().nested().waitsOn(labels) { !shown(it) || labelSingleLine(surface, it) }
