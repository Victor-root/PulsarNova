package com.supernova.launcher.ui

import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs

// The drawer's search field around its text: its hint, and at its right end
// the buttons it was given, or, once something is typed, the cross that
// clears it.
internal class DrawerFieldEnd(
    private val field: LinearLayout,
    private val input: EditText,
    private val clear: ImageView,
    private val onButton: (View, SearchBarChip) -> Unit
) {
    private var buttons: List<View> = emptyList()
    private var hintAtRest = true

    init {
        clear.setOnClickListener { input.text?.clear() }
    }

    // The buttons of these settings, in the text's colour. The Date one, if
    // it is there, for the day to be kept right.
    fun style(prefs: LauncherPrefs, color: Int, hint: Boolean): TextView? {
        buttons.forEach(field::removeView)
        val size = field.context.dp(SearchBarButtons.BUTTON_DP)
        var date: TextView? = null
        buttons = SearchBarButtons.decode(prefs.drawerActionButtons).map { button ->
            lateinit var view: View
            view = SearchBarButtons.view(field.context, button, color) { onButton(view, button) }
            val isDate = button == SearchBarChip.DATE
            val width = if (isDate) ViewGroup.LayoutParams.WRAP_CONTENT else size
            field.addView(view, LinearLayout.LayoutParams(width, size))
            if (isDate) date = view as TextView
            view
        }
        clear.imageTintList = ColorStateList.valueOf(color)
        hintAtRest = hint
        update()
        return date
    }

    // After the text or the focus changed.
    fun update() {
        val typed = !input.text.isNullOrEmpty()
        clear.isVisible = typed
        buttons.forEach { it.isVisible = !typed }
        // Buttons carry their own touch padding, so the field's end inset shrinks.
        val end = field.context.dp(if (typed || buttons.isNotEmpty()) END_WITH_BUTTONS_DP else END_DP)
        if (field.paddingEnd != end) {
            field.setPaddingRelative(field.paddingStart, field.paddingTop, end, field.paddingBottom)
        }
        // With no text at rest, the field still says what it is for once it
        // takes the typing.
        val name = field.context.getString(R.string.search_apps)
        val shown = hintAtRest || input.hasFocus()
        input.hint = name.takeIf { shown }
        input.contentDescription = name.takeUnless { shown }
    }

    private companion object {
        const val END_DP = 16
        const val END_WITH_BUTTONS_DP = 4
    }
}
