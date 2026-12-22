package com.supernova.launcher.ui

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.res.Resources
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.AttributeSet
import android.util.Size
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.view.updateLayoutParams
import com.supernova.launcher.R
import com.supernova.launcher.runLogged

// One widget's preview in the add list, at the size it will take on the page:
// the live layout its app ships for that, else its picture. Its touches are
// the cell's, never the widget's.
class WidgetPreviewFrame(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {

    // What a drag lifts: the widget as drawn, or its picture.
    var content: View = this
        private set

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    // False when the app ships no live preview.
    fun showLive(widget: WidgetPickerEntry.Widget, roomPx: Int): Boolean {
        val live = livePreview(context, widget) ?: return false
        val shrink = (roomPx.toFloat() / widget.widthPx).coerceAtMost(1f)
        val width = (widget.widthPx * shrink).toInt()
        val height = (widget.heightPx * shrink).toInt()
        val gap = (2 * dp(WIDGET_GAP_DP) * shrink).toInt()
        // A preview with a size of its own is scaled whole to the widget's
        // cells; any other fills them.
        val own = live.ownSize()
        val scale = if (own == null) shrink
        else minOf((width - gap).toFloat() / own.width, (height - gap).toFloat() / own.height)
        removeAllViews()
        live.scaleX = scale
        live.scaleY = scale
        val size = own ?: Size(((width - gap) / scale).toInt(), ((height - gap) / scale).toInt())
        addView(live, LayoutParams(size.width, size.height, Gravity.CENTER))
        resize(width, height)
        content = this
        clipToWidget(live, dp(widget.radiusDp) * shrink)
        return true
    }

    // Rounded as on the page, where the widget draws: a preview may fill less
    // than its cells. One with a shape of its own keeps it.
    private fun clipToWidget(live: ViewGroup, radiusPx: Float) {
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val drawn = Rect()
                val shown = live.findViewById(android.R.id.background) ?: live.drawnPart()
                if (shown.clipToOutline) return outline.setRect(0, 0, view.width, view.height)
                shown.getDrawingRect(drawn)
                live.offsetDescendantRectToMyCoords(shown, drawn)
                val onFrame = RectF(drawn)
                live.matrix.mapRect(onFrame)
                onFrame.offset(live.left.toFloat(), live.top.toFloat())
                onFrame.round(drawn)
                outline.setRoundRect(drawn, radiusPx)
            }
        }
        clipToOutline = true
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        invalidateOutline()
    }

    // At its own size, shrunk to the widget's width when wider.
    fun showPicture(widthPx: Int, roomPx: Int): ImageView {
        val picture = ImageView(context).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            maxWidth = minOf(widthPx, roomPx)
            minimumHeight = resources.getDimensionPixelSize(R.dimen.widget_preview_icon)
        }
        removeAllViews()
        clipToOutline = false
        addView(picture, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        resize(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
        content = picture
        return picture
    }

    private fun resize(width: Int, height: Int) = updateLayoutParams {
        this.width = width
        this.height = height
    }

    private companion object {
        // Around a widget on the page.
        const val WIDGET_GAP_DP = 8
    }
}

private fun livePreview(context: Context, widget: WidgetPickerEntry.Widget): AppWidgetHostView? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val info = widget.info
    val generated = generatedPreview(context, info)
    val shipped = info.previewLayout != Resources.ID_NULL
    return if (generated == null && !shipped) null else runLogged("widget preview") {
        AppWidgetHostView(context).apply {
            setAppWidget(
                AppWidgetManager.INVALID_APPWIDGET_ID,
                info.clone().apply { if (shipped) initialLayout = previewLayout }
            )
            // The frame leaves the room around it.
            setPadding(0, 0, 0, 0)
            updateAppWidget(generated)
        }
    }.getOrNull()
}

// Android 15 and up: what the app last drew for the picker itself.
private fun generatedPreview(context: Context, info: AppWidgetProviderInfo): android.widget.RemoteViews? {
    val home = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM ||
        info.generatedPreviewCategories and home == 0
    ) {
        return null
    }
    return runLogged("generated widget preview") {
        AppWidgetManager.getInstance(context).getWidgetPreview(info.provider, info.profile, home)
    }.getOrNull()
}

private fun ViewGroup.ownSize(): Size? {
    val asked = getChildAt(0)?.layoutParams ?: return null
    val fills = ViewGroup.LayoutParams.MATCH_PARENT.let { asked.width == it || asked.height == it }
    val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    measure(free, free)
    return Size(measuredWidth, measuredHeight).takeIf { !fills && it.width > 0 && it.height > 0 }
}

// The outermost view that draws something, inside those that only space it.
private fun View.drawnPart(): View =
    if (this is ViewGroup && background == null && childCount == 1) getChildAt(0).drawnPart() else this

internal fun widgetPicture(context: Context, info: AppWidgetProviderInfo): Drawable? =
    runCatching { info.loadPreviewImage(context, 0) }.getOrNull()
