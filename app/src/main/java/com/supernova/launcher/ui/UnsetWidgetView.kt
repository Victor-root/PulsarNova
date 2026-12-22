package com.supernova.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.supernova.launcher.R
import com.supernova.launcher.ui.theme.ResolvedSurface

// A widget with nothing to draw: its app's icon on a card, over the line that
// says a tap finishes its setup, or over its name when there is none to finish.
class UnsetWidgetView(context: Context, look: ResolvedSurface, radiusPx: Float) : FrameLayout(context) {

    private val card = FrameLayout(context)
    private val gear = ImageView(context)
    private val icon = ImageView(context)
    private val line = TextView(context)

    init {
        card.background = GradientDrawable().apply {
            setColor(look.surface or OPAQUE)
            cornerRadius = radiusPx
        }
        card.clipToOutline = true
        val inset = context.dp(INSET_DP)
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
            setMargins(inset, inset, inset, inset)
        })
        gear.setImageResource(R.drawable.ic_menu_settings)
        gear.imageTintList = ColorStateList.valueOf(look.accent)
        val gearSize = context.dp(GEAR_DP)
        val gearAt = context.dp(GEAR_INSET_DP)
        card.addView(gear, LayoutParams(gearSize, gearSize).apply {
            leftMargin = gearAt
            topMargin = gearAt
        })
        line.setTextColor(look.text)
        line.textSize = LINE_SP
        line.gravity = Gravity.CENTER
        line.maxLines = 2
        line.setPadding(context.dp(INSET_DP), context.dp(LINE_GAP_DP), context.dp(INSET_DP), 0)
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(icon, LinearLayout.LayoutParams(context.dp(ICON_DP), context.dp(ICON_DP)))
            addView(line)
        }
        card.addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun show(name: String, picture: Drawable?, finishable: Boolean) {
        icon.setImageDrawable(picture)
        icon.visibility = if (picture == null) View.GONE else View.VISIBLE
        gear.visibility = if (finishable) View.VISIBLE else View.GONE
        line.text = if (finishable) context.getString(R.string.widget_finish_setup) else name
        contentDescription = if (finishable) "$name. ${line.text}" else name
        if (finishable) card.foreground = PressScale.ripple(line.currentTextColor, 0f)
    }

    // One cell holds the icon alone, cut to what it leaves.
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val roomy = minOf(width, height) >= context.dp(ROOMY_DP)
        gear.alpha = if (roomy) 1f else 0f
        line.visibility = if (roomy || icon.visibility == View.GONE) View.VISIBLE else View.GONE
        val side = (minOf(width, height) - context.dp(INSET_DP) * SMALL_ROOM).coerceIn(0, context.dp(ICON_DP))
        icon.layoutParams.width = side
        icon.layoutParams.height = side
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private companion object {
        const val OPAQUE = 0xFF shl 24
        const val INSET_DP = 8
        const val GEAR_DP = 24
        const val GEAR_INSET_DP = 9
        const val ICON_DP = 57
        const val LINE_SP = 14f
        const val LINE_GAP_DP = 8
        const val ROOMY_DP = 112
        // The card's insets and as much again inside it, both sides.
        const val SMALL_ROOM = 4
    }
}
