package com.supernova.launcher.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp

// Horizontal strip of the most-launched apps for the search overlay's
// zero-query state. Icons come from the shared catalog cache; each gets a
// constantState copy because ImageView assigns its own bounds and the cached
// instance is simultaneously drawn at drawer bounds.
class FrequentAppsRowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    init {
        orientation = HORIZONTAL
        val horizontal = dp(12)
        setPadding(horizontal, dp(4), horizontal, dp(4))
    }

    // One cell: apps and search providers both reduce to this. onLongPress,
    // when set, gets the cell (the drawer's rows: menu and drag); it comes
    // before onTap so every caller keeps passing the tap as a trailing lambda.
    // The grid's icon box in px, and how it styles a label. rowPx > 0: the
    // grid's rows have a height of their own and a cell is one of them,
    // its content paddingPx under its top; 0: the cell wraps its content.
    class CellLook(
        val iconSizePx: Int,
        val rowPx: Int = 0,
        val paddingPx: Int = 0,
        val styleIcon: (ImageView) -> Unit = {},
        val styleLabel: (FadingTextView) -> Unit
    )

    class Entry(
        val label: String,
        val icon: Drawable?,
        val onLongPress: ((View) -> Unit)? = null,
        val onTap: (View) -> Unit
    )

    fun bind(
        apps: List<LaunchableApp>,
        iconFor: (LaunchableApp) -> Drawable?,
        onTap: (View, LaunchableApp) -> Unit
    ) = bind(apps.map { app -> Entry(app.label, iconFor(app)) { view -> onTap(view, app) } })

    // iconSizeDp lets the "Search with" marks sit smaller than app icons, so a
    // row of providers never reads as a row of apps.
    fun bind(entries: List<Entry>, iconSizeDp: Int = APP_ICON_DP) {
        removeAllViews()
        val iconSize = dp(iconSizeDp)
        val cellPadding = dp(8)
        entries.take(MAX_ITEMS).forEach { entry ->
            val cell = ImageView(context).apply {
                PressScale.attach(this)
                setPadding(cellPadding, cellPadding, cellPadding, cellPadding)
                contentDescription = entry.label
                foreground = context.getDrawable(R.drawable.ripple_icon)
                val icon = entry.icon
                setImageDrawable(
                    icon?.constantState?.newDrawable(resources)?.mutate() ?: icon
                )
                setOnClickListener { entry.onTap(it) }
                entry.onLongPress?.let { onLongPress ->
                    setOnLongClickListener {
                        onLongPress(it)
                        true
                    }
                }
            }
            addView(cell, LayoutParams(0, iconSize + cellPadding * 2, 1f))
        }
    }

    // The feed row: larger icons with labels in fixed cells from the
    // left, up to five, instead of the overlay's icon-only strip.
    // columns > 0 lines the cells up with a grid of that many columns under
    // the row (the drawer, the search window): one cell per column, the
    // grid's icon size, the grid's side padding. A CellLook lets a grid
    // with its own icon scale and label style (the drawer) size and style
    // the row's cells exactly like its tiles.
    fun bindLabeled(
        entries: List<Entry>,
        textColor: Int,
        columns: Int = 0,
        sidePaddingDp: Int = 12,
        look: CellLook? = null
    ) {
        removeAllViews()
        val gridAligned = columns > 0
        val rowPx = look?.rowPx ?: 0
        // Room above and below, clear of the field or pills over the row and
        // the hairline or pills under it; a grid row brings its own.
        val vertical = if (rowPx > 0) 0 else dp(LABELED_ROW_VERTICAL_DP)
        setPadding(dp(sidePaddingDp), vertical, dp(sidePaddingDp), vertical)
        val iconSize = look?.iconSizePx ?: dp(if (gridAligned) APP_ICON_DP else LABELED_ICON_DP)
        val shown = entries.take(if (gridAligned) columns else MAX_LABELED)
        shown.forEach { entry ->
            addView(
                labeledCell(entry, textColor, iconSize, rowPx, look),
                if (gridAligned) LayoutParams(0, if (rowPx > 0) rowPx else LayoutParams.WRAP_CONTENT, 1f)
                else LayoutParams(dp(LABELED_CELL_DP), LayoutParams.WRAP_CONTENT)
            )
        }
        // Empty columns keep the filled ones at the grid's width.
        if (gridAligned) repeat(columns - shown.size) { addView(View(context), LayoutParams(0, 1, 1f)) }
    }

    private fun labeledCell(entry: Entry, textColor: Int, iconSize: Int, rowPx: Int, look: CellLook?): LinearLayout {
        val cell = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            val cellVertical = if (rowPx > 0) look?.paddingPx ?: 0 else dp(6)
            setPadding(dp(4), cellVertical, dp(4), cellVertical)
            // The icon's shadow falls outside its image view, into this
            // padding (data/ShadowedIconDrawable); clipped, it was cut
            // square at the icon's edges.
            clipChildren = false
            clipToPadding = false
            contentDescription = entry.label
            foreground = context.getDrawable(R.drawable.focus_icon)
            setOnClickListener { entry.onTap(it) }
            entry.onLongPress?.let { onLongPress ->
                setOnLongClickListener {
                    onLongPress(it)
                    true
                }
            }
        }
        val icon = ImageView(context).apply {
            // The drawer tile's id: a drag lifts its picture from it, and
            // a launch opens out of the icon rather than the whole cell.
            id = R.id.appIcon
            PressScale.attachIcon(this)
            val drawable = entry.icon
            setImageDrawable(drawable?.constantState?.newDrawable(resources)?.mutate() ?: drawable)
        }
        cell.addView(icon, LayoutParams(iconSize, iconSize))
        look?.styleIcon?.invoke(icon)
        cell.addView(
            FadingTextView(context).apply {
                text = entry.label
                setTextColor(textColor)
                textSize = 12f
                maxLines = if (look != null) 2 else 1
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                setPadding(dp(LABEL_SIDE_PADDING_DP), 0, dp(LABEL_SIDE_PADDING_DP), 0)
                look?.styleLabel?.invoke(this)
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = resources.getDimensionPixelSize(R.dimen.icon_label_gap)
            }
        )
        return cell
    }

    // The row with nothing to show yet: a dimmed line, as tall as a row of
    // apps; in a taller row than the drawer's it stands `lowerPx` lower.
    fun bindEmpty(message: String, textColor: Int, heightPx: Int, lowerPx: Int = 0) {
        removeAllViews()
        setPadding(0, 0, 0, 0)
        addView(
            android.widget.TextView(context).apply {
                text = message
                textSize = EMPTY_TEXT_SP
                setTextColor(androidx.core.graphics.ColorUtils.setAlphaComponent(textColor, EMPTY_TEXT_ALPHA))
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                setPadding(0, resources.getDimensionPixelSize(R.dimen.drawer_empty_text_top) + lowerPx, 0, 0)
            },
            LayoutParams(LayoutParams.MATCH_PARENT, heightPx)
        )
    }

    private companion object {
        const val EMPTY_TEXT_SP = 18f
        const val EMPTY_TEXT_ALPHA = 0x76
        const val MAX_ITEMS = 8
        const val APP_ICON_DP = 48
        const val MAX_LABELED = 4
        const val LABELED_ICON_DP = 56
        const val LABELED_CELL_DP = 88
        const val LABELED_ROW_VERTICAL_DP = 12
        // As item_icon.xml and item_drawer_app.xml give their labels.
        const val LABEL_SIDE_PADDING_DP = 2
    }
}
