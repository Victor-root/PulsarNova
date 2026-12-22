package com.supernova.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.widget.ImageViewCompat
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.ui.theme.ResolvedSurface

// The home bar's buttons as the reference draws them: glyphs of their own, in
// the bar's text colour or in colour, the Assistant one in Gemini's form on
// request, the date as text or as a calendar page. The drawer field and the
// feed bar keep SearchBarButtons' plain ones.
object HomeBarButtons {

    class Look(val monochrome: Boolean, val gemini: Boolean, val date: SearchBarDate)

    fun look(config: DesktopSearchBarConfig) = Look(
        config.logoMonochrome, config.assistantGemini, SearchBarDate.fromName(config.dateStyle)
    )

    // The app search mark: the dots in the text colour, the lens in the
    // accent even in a monochrome bar.
    fun appSearchLogo(context: Context, bar: ResolvedSurface): Drawable =
        LayerDrawable(
            arrayOf(
                tinted(context, R.drawable.ic_search_apps_dots, bar.text),
                tinted(context, R.drawable.ic_search_apps_lens, bar.accent)
            )
        )

    // The logo on a bar's left: the magnifier, the Google mark or the app
    // search mark, in the text colour or in their own.
    fun showLogo(icon: ImageView, logo: SearchBarLogo, bar: ResolvedSurface, monochrome: Boolean) {
        // A colour filter, not an image tint: a tint list, even a cleared one,
        // is passed to every layer of the app search mark and wipes theirs.
        icon.clearColorFilter()
        when (logo) {
            SearchBarLogo.SEARCH -> {
                icon.setImageResource(R.drawable.ic_search)
                icon.setColorFilter(bar.text)
            }
            SearchBarLogo.GOOGLE -> {
                icon.setImageResource(R.drawable.ic_bar_google)
                if (monochrome) icon.setColorFilter(bar.text)
            }
            SearchBarLogo.APPS -> icon.setImageDrawable(appSearchLogo(icon.context, bar))
            SearchBarLogo.APPS_FRAMED ->
                icon.setImageDrawable(tinted(icon.context, R.drawable.ic_search_apps_framed, bar.text))
        }
    }

    fun view(context: Context, chip: SearchBarChip, bar: ResolvedSurface, look: Look, onClick: () -> Unit): View {
        val pad = context.dp(PAD_DP)
        val view = when {
            chip == SearchBarChip.DATE && look.date == SearchBarDate.ICON ->
                glyphView(context, pad).apply {
                    setImageDrawable(CalendarGlyph(context, bar.text.takeIf { look.monochrome }))
                }
            chip == SearchBarChip.DATE -> dateView(context, bar.text, look.date)
            chip == SearchBarChip.APP_SEARCH ->
                glyphView(context, pad).apply {
                    setImageDrawable(appSearchLogo(context, bar))
                    setPadding(pad, 0, context.dp(APP_SEARCH_END_PAD_DP), 0)
                }
            else -> glyphView(context, pad).apply {
                setImageResource(glyph(chip, look))
                if (look.monochrome) ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(bar.text))
            }
        }
        view.contentDescription = context.getString(SearchBarButtons.label(chip))
        view.background = SearchBarButtons.borderlessRipple(context)
        view.setOnClickListener { onClick() }
        return view
    }

    private fun glyphView(context: Context, pad: Int) = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER
        setPadding(pad, 0, pad, 0)
    }

    private fun dateView(context: Context, color: Int, date: SearchBarDate) = TextView(context).apply {
        textSize = SearchBarButtons.DATE_SP
        maxLines = 1
        gravity = Gravity.CENTER
        setPadding(context.dp(SearchBarButtons.DATE_PAD_DP), 0, context.dp(DATE_END_PAD_DP), 0)
        setTextColor(color)
        text = SearchBarButtons.dateText(context, date.skeleton ?: AppFormat.MONTH_DAY)
    }

    // Room each side of a button's glyph.
    private const val PAD_DP = 4
    private const val APP_SEARCH_END_PAD_DP = 6
    private const val DATE_END_PAD_DP = 9

    @DrawableRes
    private fun glyph(chip: SearchBarChip, look: Look): Int = when (chip) {
        SearchBarChip.VOICE -> R.drawable.ic_bar_voice
        SearchBarChip.ASSISTANT -> if (look.gemini) R.drawable.ic_bar_gemini else R.drawable.ic_bar_assistant
        SearchBarChip.PLAY_STORE -> R.drawable.ic_bar_play
        else -> checkNotNull(SearchBarButtons.icon(chip))
    }

    private fun tinted(context: Context, @DrawableRes id: Int, color: Int): Drawable =
        checkNotNull(AppCompatResources.getDrawable(context, id)).mutate().apply { setTint(color) }
}
