package com.supernova.launcher.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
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
    const val MARK_DP = 32

    // Up to this many providers share the search line; more are a row of
    // marks under "Search with".
    const val LINE_MAX = 3

    // Tags the marks added to the end of a search line, to take them off again.
    const val LINE_TAG = "provider-mark"

    private const val LINE_MARK_DP = 28

    // item_search_row's icon: the size every other row keeps.
    private const val ROW_ICON_DP = 40
    private const val LINE_BUTTON_DP = 55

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
        sizeIcon(binding, LINE_MARK_DP)
        val chips = look.chips
        val lead = chips.firstOrNull()?.let { markFor(context, it, look.renderer, look.accent) }
        binding.resultIcon.setImageDrawable(lead)
        binding.resultLabel.text = context.getString(R.string.search_query_row, query)
        binding.resultLabel.setTextColor(look.text)
        binding.root.contentDescription = binding.resultLabel.text
        binding.root.setOnClickListener { onSearch() }
        val density = context.resources.displayMetrics.density
        val pad = ((LINE_BUTTON_DP - LINE_MARK_DP) / 2 * density).toInt()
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

    // The icon of a row at a size, in dp; a row that isn't the search line puts
    // it back (resetIcon).
    private fun sizeIcon(binding: ItemSearchRowBinding, dp: Int) {
        val px = (dp * binding.root.resources.displayMetrics.density).toInt()
        binding.resultIcon.layoutParams = binding.resultIcon.layoutParams.apply {
            width = px
            height = px
        }
    }

    fun resetIcon(binding: ItemSearchRowBinding) = sizeIcon(binding, ROW_ICON_DP)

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
    ): Drawable {
        val key = "${chip.name}|${renderer.iconSizePx}|${renderer.shadow}|${renderer.glass}|" +
            "${renderer.reshapeLegacy}|${renderer.normalizeSize}"
        val known = synchronized(rendered) { key in rendered }
        val installed = if (known) {
            synchronized(rendered) { rendered[key] }?.newDrawable(context.resources)
        } else {
            renderInstalled(context, chip, renderer).also { mark ->
                // A mark that can't be copied is rendered again next time.
                val state = mark?.constantState
                if (mark == null || state != null) synchronized(rendered) { rendered[key] = state }
            }
        }
        if (installed != null) return installed
        val label = labelOf(context, chip)
        return MonogramDrawable(
            label.take(1).uppercase(),
            (0x33 shl 24) or (accentColor and 0xFFFFFF),
            accentColor.takeIf { it != 0 } ?: context.getColor(R.color.textPrimary)
        )
    }

    // Circles regardless of the icon-shape pref: these read as buttons in a
    // row of their own, not as launcher icons.
    private fun renderInstalled(context: Context, chip: SearchChip, renderer: IconRenderer): Drawable? =
        chip.iconPackage
            ?.let { pkg -> runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrNull() }
            ?.let { renderer.render(it, shape = IconShape.CIRCLE) }
}
