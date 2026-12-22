package com.supernova.launcher.themes

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.supernova.launcher.R
import com.supernova.launcher.data.CustomShapeSpec
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.onboarding.HomePreviewView
import com.supernova.launcher.ui.FadingTextView
import com.supernova.launcher.ui.FolderIconDrawable
import com.supernova.launcher.ui.LabelContext
import com.supernova.launcher.ui.LabelStyler
import com.supernova.launcher.ui.dp
import com.supernova.launcher.ui.settings.preview.copied
import com.supernova.launcher.ui.theme.ResolvedSurface
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.SurfaceId

// The three screens a little phone shows, in a theme's look and at the size
// of the real one.
internal class ThemeScreens(
    private val context: Context,
    private val look: ThemePhoneView.Look,
    private val screenWidth: Int
) {
    private val resources = context.resources

    fun home(screenHeight: Int): View {
        val prefs = look.prefs.copy(
            gridCols = ThemeSample.COLUMNS, gridRows = ThemeSample.ROWS, dockCount = ThemeSample.COLUMNS,
            iconScale = ICON_SCALE, dockIconScale = ICON_SCALE, showLabels = true,
            dockLabels = false, dockEnabled = true
        )
        val icons = look.sample.model.items.mapNotNull { item ->
            val icon = if (item.id == ThemeSample.FOLDER_ID) {
                folderIcon()
            } else {
                look.icons["${item.packageName}/${item.className}"]?.copied(resources)
            }
            icon?.let { item.id to it }
        }.toMap()
        return HomePreviewView(context).apply {
            homeWidth = screenWidth
            homeHeight = screenHeight
            topInset = context.dp(TOP_INSET_DP)
            bottomInset = context.dp(BOTTOM_INSET_DP)
            bind(prefs, look.sample.model, icons)
        }
    }

    private fun folderIcon(): Drawable {
        val prefs = look.prefs
        val window = Styles.resolve(context, prefs).of(SurfaceId.FOLDER)
        return FolderIconDrawable(
            look.sample.folder.mapNotNull { iconOf(it) }, context.dp(FOLDER_ICON_DP),
            style = prefs.folderPreviewStyle,
            plateColor = FolderIconDrawable.plateColor(
                prefs.folderMatchWindowColor, prefs.folderPlateColor, window.surface
            ),
            shape = FolderIconDrawable.plateShape(prefs.folderIconShape, prefs),
            customSpec = CustomShapeSpec.decode(prefs.iconShapeCustom),
            glass = FolderIconDrawable.glassFor(prefs),
            shadow = prefs.iconShadow
        )
    }

    fun openFolder(): View {
        val window = Styles.resolve(context, look.prefs).of(SurfaceId.FOLDER)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(window.surface, window.cornerRadiiDp?.firstOrNull() ?: FOLDER_RADIUS_DP)
            elevation = context.dp(FOLDER_ELEVATION_DP).toFloat()
            val pad = context.dp(FOLDER_PAD_DP)
            setPadding(pad, pad, pad, pad)
        }
        fillGrid(card, look.sample.folder, FOLDER_COLUMNS, LabelContext.FOLDER, context.dp(FOLDER_CELL_DP))
        card.layoutParams = FrameLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER
        )
        return card
    }

    fun drawer(): View {
        val styles = Styles.resolve(context, look.prefs)
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(styles.of(SurfaceId.DRAWER).surface)
            val side = context.dp(DRAWER_SIDE_DP)
            setPadding(side, context.dp(DRAWER_TOP_DP), side, 0)
        }
        page.addView(
            searchField(styles.of(SurfaceId.DRAWER_SEARCH_BAR)),
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, context.dp(FIELD_DP)).apply {
                bottomMargin = context.dp(FIELD_GAP_DP)
                marginStart = context.dp(DRAWER_SIDE_DP)
                marginEnd = context.dp(DRAWER_SIDE_DP)
            }
        )
        val cell = (screenWidth - 2 * context.dp(DRAWER_SIDE_DP)) / ThemeSample.COLUMNS
        fillGrid(page, look.sample.drawer, ThemeSample.COLUMNS, LabelContext.DRAWER, cell)
        return page
    }

    private fun searchField(field: ResolvedSurface): View = TextView(context).apply {
        background = rounded(field.surface, FIELD_DP / 2f)
        gravity = Gravity.CENTER_VERTICAL
        setText(R.string.search_hint)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, FIELD_TEXT_SP)
        setTextColor(field.text)
        alpha = FIELD_ALPHA
        val icon = ResourcesCompat.getDrawable(resources, R.drawable.ic_search, context.theme)?.mutate()
        icon?.setTint(field.accent)
        setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
        compoundDrawablePadding = context.dp(FIELD_ICON_GAP_DP)
        setPadding(context.dp(FIELD_ICON_GAP_DP), 0, context.dp(FIELD_ICON_GAP_DP), 0)
    }

    private fun fillGrid(
        into: LinearLayout,
        apps: List<LaunchableApp>,
        columns: Int,
        labels: LabelContext,
        cellPx: Int
    ) {
        apps.chunked(columns).forEach { members ->
            val row = LinearLayout(context)
            members.forEach { app ->
                row.addView(tile(app, labels), LinearLayout.LayoutParams(cellPx, context.dp(CELL_HEIGHT_DP)))
            }
            into.addView(row)
        }
    }

    private fun tile(app: LaunchableApp, labels: LabelContext): View {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
        }
        val size = context.dp(TILE_ICON_DP)
        column.addView(
            ImageView(context).apply { setImageDrawable(iconOf(app)) }, LinearLayout.LayoutParams(size, size)
        )
        val label = FadingTextView(context)
        label.text = app.label
        label.maxLines = 1
        label.gravity = Gravity.CENTER_HORIZONTAL
        label.setPadding(0, context.dp(LABEL_GAP_DP), 0, 0)
        LabelStyler.apply(label, look.prefs, onWallpaper = false, context = labels, inGrid = false)
        label.maxLines = 1
        column.addView(label, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        return column
    }

    private fun iconOf(app: LaunchableApp): Drawable? =
        look.icons[ThemeSample.componentOf(app)]?.copied(resources)

    private fun rounded(color: Int, radiusDp: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusDp * resources.displayMetrics.density
    }

    private companion object {
        const val ICON_SCALE = 1.2f
        const val TOP_INSET_DP = 24
        const val BOTTOM_INSET_DP = 12
        const val FOLDER_ICON_DP = 58
        const val FOLDER_RADIUS_DP = 24f
        const val FOLDER_ELEVATION_DP = 8
        const val FOLDER_PAD_DP = 12
        const val FOLDER_COLUMNS = 3
        const val FOLDER_CELL_DP = 88
        const val DRAWER_SIDE_DP = 8
        const val DRAWER_TOP_DP = 36
        const val FIELD_DP = 48
        const val FIELD_GAP_DP = 12
        const val FIELD_ICON_GAP_DP = 14
        const val FIELD_TEXT_SP = 16f
        const val FIELD_ALPHA = 0.95f
        const val CELL_HEIGHT_DP = 100
        const val TILE_ICON_DP = 58
        const val LABEL_GAP_DP = 6
    }
}
