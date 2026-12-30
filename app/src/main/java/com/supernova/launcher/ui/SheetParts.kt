package com.supernova.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.VelocityTracker
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.ColorUtils
import com.supernova.launcher.R

// The pieces of the bottom-sheet long-press menu (PopupMenuStyle.SHEET): a
// grab handle, the item's name over its icon, and the actions as labelled
// tiles, four to a row.
internal object SheetParts {

    const val CORNER_DP = 28
    // What is above the sheet: the screen, dimmed.
    const val SCRIM = 0x6B000000

    private const val COLUMNS = 4
    private const val TILE_HEIGHT_DP = 68
    private const val TILE_GAP_DP = 8
    private const val TILE_CORNER_DP = 16
    private const val TILE_WASH_ALPHA = 0x14
    private const val GLYPH_DP = 24
    private const val GRAB_WIDTH_DP = 36
    private const val GRAB_HEIGHT_DP = 4
    private const val GRAB_ALPHA = 0x40
    private const val HEAD_ICON_DP = 40
    private const val LABEL_SP = 11f
    private const val NAME_SP = 15f
    private const val CLOSE_FRACTION = 0.3f
    private const val CLOSE_VELOCITY = 1000f
    private const val PER_SECOND_MS = 1000
    private const val SETTLE_MS = 180L
    private const val OPAQUE = 255
    private const val GRAB_TOP_DP = 2
    private const val GRAB_BOTTOM_DP = 10
    private const val HEAD_SIDE_DP = 4
    private const val HEAD_BOTTOM_DP = 12
    private const val HEAD_GAP_DP = 12
    private const val TILE_SIDE_DP = 2
    private const val LABEL_GAP_DP = 4

    // The sheet's own line drawings of the launcher's menu glyphs.
    private val GLYPHS = mapOf(
        R.drawable.ic_menu_edit to R.drawable.ic_sheet_edit,
        R.drawable.ic_menu_info to R.drawable.ic_sheet_info,
        R.drawable.ic_menu_widgets to R.drawable.ic_sheet_widgets,
        R.drawable.ic_menu_remove to R.drawable.ic_sheet_remove,
        R.drawable.ic_menu_remove_item to R.drawable.ic_sheet_remove_item,
        R.drawable.ic_menu_sort to R.drawable.ic_sheet_sort,
        R.drawable.ic_menu_resize to R.drawable.ic_sheet_resize,
        R.drawable.ic_menu_large_icon to R.drawable.ic_sheet_large_icon,
        R.drawable.ic_menu_uninstall to R.drawable.ic_sheet_uninstall,
        R.drawable.ic_menu_hide to R.drawable.ic_sheet_hide,
        R.drawable.ic_menu_show to R.drawable.ic_sheet_show,
        R.drawable.ic_menu_store to R.drawable.ic_sheet_store,
        R.drawable.ic_menu_close_app to R.drawable.ic_sheet_close_app,
        R.drawable.ic_menu_relaunch to R.drawable.ic_sheet_relaunch,
        R.drawable.ic_menu_save to R.drawable.ic_sheet_save,
        R.drawable.ic_menu_export to R.drawable.ic_sheet_save,
        R.drawable.ic_menu_open to R.drawable.ic_sheet_open,
        R.drawable.ic_menu_add to R.drawable.ic_sheet_add,
        R.drawable.ic_menu_select_apps to R.drawable.ic_sheet_select_apps,
        R.drawable.ic_menu_settings to R.drawable.ic_sheet_settings,
        R.drawable.ic_menu_paste to R.drawable.ic_sheet_paste
    )

    @DrawableRes
    fun glyph(@DrawableRes menuIcon: Int): Int = GLYPHS[menuIcon] ?: menuIcon

    private fun ripple(context: Context): Drawable? {
        val value = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
        return if (value.resourceId != 0) AppCompatResources.getDrawable(context, value.resourceId) else null
    }

    fun wash(textColor: Int): Int = ColorUtils.setAlphaComponent(textColor, TILE_WASH_ALPHA)

    // [TL, TR, BR, BL]: the top corners are round, the bottom ones run off the screen.
    fun cornerRadii(context: Context): FloatArray {
        val radius = context.dp(CORNER_DP).toFloat()
        return floatArrayOf(radius, radius, 0f, 0f)
    }

    fun grab(context: Context, textColor: Int): View = View(context).apply {
        background = GradientDrawable().apply {
            setColor(ColorUtils.setAlphaComponent(textColor, GRAB_ALPHA))
            cornerRadius = context.dp(GRAB_HEIGHT_DP).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(context.dp(GRAB_WIDTH_DP), context.dp(GRAB_HEIGHT_DP)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = context.dp(GRAB_TOP_DP)
            bottomMargin = context.dp(GRAB_BOTTOM_DP)
        }
    }

    // What the menu is for: the item's icon and name.
    fun header(context: Context, icon: Drawable?, label: CharSequence, textColor: Int): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(HEAD_SIDE_DP), 0, context.dp(HEAD_SIDE_DP), context.dp(HEAD_BOTTOM_DP))
            if (icon != null) {
                addView(
                    ImageView(context).apply {
                        setImageDrawable(icon.constantState?.newDrawable()?.mutate() ?: icon)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    },
                    LinearLayout.LayoutParams(context.dp(HEAD_ICON_DP), context.dp(HEAD_ICON_DP)).apply {
                        marginEnd = context.dp(HEAD_GAP_DP)
                    }
                )
            }
            addView(
                TextView(context).apply {
                    text = label
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, NAME_SP)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
        }

    // An action: its glyph over its name, on a faint tile.
    fun tile(
        context: Context,
        label: CharSequence,
        @DrawableRes icon: Int,
        textColor: Int,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(context.dp(TILE_SIDE_DP), 0, context.dp(TILE_SIDE_DP), 0)
        background = GradientDrawable().apply {
            setColor(wash(textColor))
            cornerRadius = context.dp(TILE_CORNER_DP).toFloat()
        }
        foreground = ripple(context)
        clipToOutline = true
        contentDescription = label
        addView(
            ImageView(context).apply {
                setImageResource(glyph(icon))
                imageTintList = ColorStateList.valueOf(textColor)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            LinearLayout.LayoutParams(context.dp(GLYPH_DP), context.dp(GLYPH_DP))
        )
        addView(
            TextView(context).apply {
                text = label
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, LABEL_SP)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = context.dp(LABEL_GAP_DP) }
        )
        setOnClickListener { onClick() }
    }

    // The tiles in rows of four, each as wide as the others, the last row
    // left-aligned.
    fun grid(context: Context, tiles: List<View>): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val gap = context.dp(TILE_GAP_DP)
        tiles.chunked(COLUMNS).forEachIndexed { index, row ->
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    repeat(COLUMNS) { column ->
                        val view = row.getOrNull(column) ?: View(context)
                        (view.parent as? android.view.ViewGroup)?.removeView(view)
                        addView(
                            view,
                            LinearLayout.LayoutParams(0, context.dp(TILE_HEIGHT_DP), 1f).apply {
                                if (column > 0) marginStart = gap
                            }
                        )
                    }
                },
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (index > 0) topMargin = gap }
            )
        }
    }

    // Dragging the top of the sheet down takes it with the finger, the scrim
    // fading as it goes; let go far enough, or with a flick, and it closes,
    // else it comes back.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    fun dragToClose(handle: View, sheet: View, scrim: View, onClose: () -> Unit) {
        var startY = 0f
        var tracker: VelocityTracker? = null
        fun follow(dy: Float) {
            sheet.translationY = dy
            val shown = 1f - (dy / sheet.height).coerceIn(0f, 1f)
            scrim.background?.alpha = (OPAQUE * shown).toInt()
        }
        handle.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startY = ev.rawY
                    tracker = VelocityTracker.obtain().also { it.addMovement(ev) }
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(ev)
                    follow(maxOf(0f, ev.rawY - startY))
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.apply {
                        addMovement(ev)
                        computeCurrentVelocity(PER_SECOND_MS)
                    }
                    val flick = (tracker?.yVelocity ?: 0f) > CLOSE_VELOCITY
                    tracker?.recycle()
                    tracker = null
                    val close = ev.actionMasked == MotionEvent.ACTION_UP &&
                        (flick || sheet.translationY > sheet.height * CLOSE_FRACTION)
                    val target = if (close) sheet.height.toFloat() else 0f
                    android.animation.ValueAnimator.ofFloat(sheet.translationY, target).apply {
                        duration = SETTLE_MS
                        interpolator = android.view.animation.DecelerateInterpolator()
                        addUpdateListener { follow(it.animatedValue as Float) }
                        addListener(object : android.animation.AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: android.animation.Animator) {
                                if (close) onClose()
                            }
                        })
                    }.start()
                }
            }
            true
        }
    }
}
