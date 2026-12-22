package com.supernova.launcher.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.updateLayoutParams
import com.supernova.launcher.R
import com.supernova.launcher.data.IconRenderer
import com.supernova.launcher.data.IconShape
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.databinding.ItemSearchRowBinding
import com.supernova.launcher.search.SearchChip

// The providers' brand marks, in the "Search with" row both search surfaces
// show and beside the search row. Shared so the app drawer and the global
// overlay answer a search identically.
object SearchMarks {

    // Deliberately below FrequentAppsRowView.APP_ICON_DP: these are providers,
    // not apps, and the size difference is what says so.
    const val MARK_DP = 24

    // Up to this many providers share the search line; more are a row of
    // marks under "Search with".
    const val LINE_MAX = 3

    // Tags the marks added to the end of a search line, to take them off again.
    const val LINE_TAG = "provider-mark"

    private const val LINE_BUTTON_DP = 48

    fun labelOf(context: Context, chip: SearchChip): String =
        chip.brand ?: context.getString(R.string.search_web_custom)

    // The configured providers, in the user's order; none with every one unticked.
    fun chipsFor(prefs: LauncherPrefs?): List<SearchChip> = SearchChip.decode(prefs?.searchChips.orEmpty())

    fun entries(
        context: Context,
        prefs: LauncherPrefs?,
        renderer: IconRenderer,
        accentColor: Int,
        onTap: (SearchChip) -> Unit
    ): List<FrequentAppsRowView.Entry> = chipsFor(prefs).map { chip ->
        FrequentAppsRowView.Entry(
            labelOf(context, chip),
            markFor(context, chip, renderer, accentColor)
        ) { onTap(chip) }
    }

    // The providers, and how their marks and the label are drawn.
    class Look(val chips: List<SearchChip>, val renderer: IconRenderer, val accent: Int, val text: Int)

    // The search line: Search "query"… with the first provider's mark leading
    // it, a tap searching there, and the other providers' marks at its end,
    // each taking the search to its own. With no provider listed the line
    // stands without a mark, for the web.
    fun bindLine(
        binding: ItemSearchRowBinding,
        look: Look,
        query: String,
        onSearch: () -> Unit,
        onChip: (SearchChip) -> Unit
    ) {
        val context = binding.root.context
        val root = binding.root as ViewGroup
        for (index in root.childCount - 1 downTo 0) {
            if (root.getChildAt(index).tag == LINE_TAG) root.removeViewAt(index)
        }
        sizeRow(binding, LINE)
        val chips = look.chips
        val lead = chips.firstOrNull()?.let { markFor(context, it, look.renderer, look.accent) }
        binding.resultIcon.setImageDrawable(lead)
        binding.resultLabel.text = context.getString(R.string.search_query_row, query)
        binding.resultLabel.setTextColor(look.text)
        binding.root.contentDescription = binding.resultLabel.text
        binding.root.setOnClickListener { onSearch() }
        val density = context.resources.displayMetrics.density
        val pad = ((LINE_BUTTON_DP - MARK_DP) / 2 * density).toInt()
        chips.drop(1).forEach { chip ->
            val button = ImageButton(context).apply {
                tag = LINE_TAG
                setImageDrawable(markFor(context, chip, look.renderer, look.accent))
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(pad, pad, pad, pad)
                background = PressScale.borderlessRipple(context)
                PressScale.attach(this)
                contentDescription = labelOf(context, chip)
                setOnClickListener { onChip(chip) }
            }
            val size = (LINE_BUTTON_DP * density).toInt()
            root.addView(button, ViewGroup.LayoutParams(size, size))
        }
    }

    // A row's sizes, in dp: its icon, what is before it and after the label,
    // the gap between them, its least height, and the label in sp.
    private class RowSizes(val icon: Int, val start: Int, val end: Int, val gap: Int, val height: Int, val label: Float)

    private val LINE = RowSizes(MARK_DP, start = 12, end = 0, gap = 12, height = 48, label = 18f)

    // item_search_row's own, which every other row keeps.
    private val ROW = RowSizes(icon = 40, start = 12, end = 12, gap = 12, height = 56, label = 16f)

    private fun sizeRow(binding: ItemSearchRowBinding, sizes: RowSizes) {
        val context = binding.root.context
        val icon = context.dp(sizes.icon)
        binding.resultIcon.updateLayoutParams { width = icon; height = icon }
        (binding.resultLabel.parent as View).updateLayoutParams<LinearLayout.LayoutParams> {
            marginStart = context.dp(sizes.gap)
        }
        binding.resultLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizes.label)
        binding.root.minimumHeight = context.dp(sizes.height)
        val vertical = if (sizes === LINE) 0 else context.resources.getDimensionPixelSize(R.dimen.space_sm)
        binding.root.setPaddingRelative(context.dp(sizes.start), vertical, context.dp(sizes.end), vertical)
    }

    // A row that isn't the search line any more.
    fun resetRow(binding: ItemSearchRowBinding) = sizeRow(binding, ROW)

    // Rendered marks, by chip and the renderer's look: the row rebinds on
    // every keystroke, and loading and rendering each provider's icon again
    // was most of a keystroke's main-thread time. A null value is a provider
    // that isn't installed. Cleared when apps change (forget).
    private val rendered = HashMap<String, Drawable.ConstantState?>()

    fun forget() = synchronized(rendered) { rendered.clear() }

    fun markFor(
        context: Context,
        chip: SearchChip,
        renderer: IconRenderer,
        accentColor: Int
    ): Drawable = drawnMarks[chip]?.let { AppCompatResources.getDrawable(context, it) }
        ?: installedMark(context, chip, renderer)
        ?: MonogramDrawable(
            labelOf(context, chip).take(1).uppercase(),
            (0x33 shl 24) or (accentColor and 0xFFFFFF),
            accentColor.takeIf { it != 0 } ?: context.getColor(R.color.textPrimary)
        )

    private fun installedMark(context: Context, chip: SearchChip, renderer: IconRenderer): Drawable? {
        val key = "${chip.name}|${renderer.iconSizePx}|${renderer.shadow}|${renderer.glass}|" +
            "${renderer.reshapeLegacy}|${renderer.normalizeSize}"
        val known = synchronized(rendered) { key in rendered }
        if (known) return synchronized(rendered) { rendered[key] }?.newDrawable(context.resources)
        return renderInstalled(context, chip, renderer).also { mark ->
            // A mark that can't be copied is rendered again next time.
            val state = mark?.constantState
            if (mark == null || state != null) synchronized(rendered) { rendered[key] = state }
        }
    }

    // The marks drawn here, the same whether or not the app is installed.
    private val drawnMarks = mapOf(
        SearchChip.GOOGLE to R.drawable.ic_bar_google,
        SearchChip.GOOGLE_WEB to R.drawable.ic_bar_google,
        SearchChip.PLAY_STORE to R.drawable.ic_mark_play,
        SearchChip.WIKIPEDIA to R.drawable.ic_mark_wikipedia,
        SearchChip.MAPS to R.drawable.ic_mark_maps,
        SearchChip.YOUTUBE to R.drawable.ic_mark_youtube,
        SearchChip.DUCKDUCKGO to R.drawable.ic_mark_duckduckgo,
        SearchChip.TRANSLATE to R.drawable.ic_mark_translate
    )

    // Circles regardless of the icon-shape pref: these read as buttons in a
    // row of their own, not as launcher icons.
    private fun renderInstalled(context: Context, chip: SearchChip, renderer: IconRenderer): Drawable? =
        chip.iconPackage
            ?.let { pkg -> runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrNull() }
            ?.let { renderer.render(it, shape = IconShape.CIRCLE) }
}
