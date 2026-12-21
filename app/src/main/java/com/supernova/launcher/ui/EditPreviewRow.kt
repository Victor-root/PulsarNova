package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.transition.TransitionManager
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.LinearLayout
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.databinding.ItemIconBinding
import com.supernova.launcher.ui.settings.preview.copied
import kotlin.math.min
import kotlin.math.roundToInt

// The Edit sheet's preview: the very row the item sits in, on the home
// screen, in the dock, in its folder or in the drawer, laid out and styled as
// that place draws it, on that place's own background. The item being edited
// stands out among its neighbours, which are dimmed. Only to look at: it
// takes no touch.
class EditPreviewRow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ViewGroup(context, attrs) {

    // One icon of the row: its middle, as a share of the row's width.
    private class Cell(val view: ItemIconBinding, val center: Float, val widthPx: Int)

    private val cells = mutableListOf<Cell>()
    private var edited: ItemIconBinding? = null
    private var prefs = LauncherPrefs()
    private var labelled = true
    // The row's width where it really is, shrunk here to fit.
    private var rowPx = 0

    init {
        clipChildren = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, WallpaperWell.RADIUS_DP * density)
            }
        }
    }

    private val density: Float get() = resources.displayMetrics.density

    override fun dispatchTouchEvent(event: MotionEvent): Boolean = false

    // The row around a placed item.
    fun bind(viewModel: LauncherViewModel, item: LauncherItem) =
        fill(viewModel, EditRows(context, viewModel).around(item))

    // The row around an app in the drawer.
    fun bind(viewModel: LauncherViewModel, app: LaunchableApp) =
        fill(viewModel, EditRows(context, viewModel).around(app))

    // What the edited item draws and is named now. The row keeps its height
    // and glides to its new middle as the name comes and goes.
    fun show(label: String, hideLabel: Boolean) {
        val view = edited ?: return
        view.label.text = label
        val hidden = hideLabel || label.isEmpty()
        if (!labelled || view.label.isInvisible == hidden) return
        val glide = Animations.duration(prefs, GLIDE_MS)
        if (isLaidOut && glide > 0) {
            TransitionManager.beginDelayedTransition(
                this,
                android.transition.AutoTransition().setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER)
                    .setDuration(glide).setInterpolator(Motion.OUT)
            )
        }
        view.label.isInvisible = hidden
        requestLayout()
    }

    fun showIcon(icon: Drawable?) {
        edited?.icon?.setImageDrawable(icon)
    }

    private fun fill(viewModel: LauncherViewModel, row: EditRow) {
        prefs = viewModel.state.value.prefs
        rowPx = row.widthPx
        labelled = row.labelled
        row.background?.let(::setBackgroundColor)
        val icons = ItemIcons(context, viewModel)
        for (entry in row.entries) {
            val item = entry.item
            val view = ItemIconBinding.inflate(LayoutInflater.from(context), this, false)
            val override = viewModel.overrideFor(item)
            view.label.text = override?.customLabel ?: item.shownLabel
            row.style(view, item)
            view.label.isVisible = labelled
            if (labelled) view.label.isInvisible = override?.hideLabel == true || item.hideLabel
            fun picture(onLate: () -> Unit): Drawable? =
                icons.withPlacedBadge(icons.placedIcon(item, onLate)?.copied(resources), item)
            view.icon.setImageDrawable(picture { if (!entry.edited) view.icon.setImageDrawable(picture {}) })
            if (entry.edited) edited = view else view.root.alpha = NEIGHBOUR_ALPHA
            cells += Cell(view, entry.center, row.cellPx)
            addView(view.root)
        }
    }

    private fun scaleFor(width: Int): Float = if (rowPx > 0) min(1f, width / rowPx.toFloat()) else 1f

    // As tall as the row with every name shown, so nothing under the preview
    // moves when one is hidden.
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val scale = scaleFor(width)
        for (cell in cells) {
            cell.view.root.measure(
                MeasureSpec.makeMeasureSpec(cell.widthPx, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            )
        }
        val tallest = cells.maxOfOrNull { it.view.root.measuredHeight } ?: 0
        val wanted = (tallest * scale).roundToInt() + 2 * context.dp(VERTICAL_ROOM_DP)
        setMeasuredDimension(width, maxOf(wanted, context.dp(MIN_HEIGHT_DP)))
    }

    // Icons share a top, and what the row draws sits in the card's middle.
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val scale = scaleFor(width)
        val drawn = cells.maxOfOrNull { drawnHeight(it.view) } ?: 0
        val y = ((height - drawn * scale) / 2).roundToInt()
        val start = (width - rowPx * scale) / 2
        for (cell in cells) {
            val root = cell.view.root
            root.pivotX = 0f
            root.pivotY = 0f
            root.scaleX = scale
            root.scaleY = scale
            val x = (start + (cell.center * rowPx - cell.widthPx / 2f) * scale).roundToInt()
            root.layout(x, y, x + root.measuredWidth, y + root.measuredHeight)
        }
    }

    // A tile's height down to its name, or its icon alone.
    private fun drawnHeight(view: ItemIconBinding): Int = when {
        view.label.isGone || view.label.isVisible -> view.root.measuredHeight
        view.root.orientation == LinearLayout.HORIZONTAL -> view.root.measuredHeight
        else -> view.root.paddingTop + view.icon.measuredHeight + view.root.paddingBottom
    }

    private companion object {
        const val NEIGHBOUR_ALPHA = 0.5f
        const val VERTICAL_ROOM_DP = 20
        const val MIN_HEIGHT_DP = 136
        const val GLIDE_MS = 200L
    }
}
