package com.supernova.launcher.tv

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.core.content.res.ResourcesCompat
import com.supernova.launcher.R
import com.supernova.launcher.runLogged

// A notification shown for a few seconds in a corner of the screen, over any
// app. It never takes the remote: the keys stay with what is on screen.
internal class TvNoticePopup(private val context: Context) {

    private val main = Handler(Looper.getMainLooper())
    private val waiting = ArrayDeque<TvNotice>()
    private var shown: Shown? = null

    private class Shown(val key: String, val window: FrameLayout, val windows: WindowManager)

    fun show(notice: TvNotice) {
        main.post {
            waiting.removeAll { it.key == notice.key }
            waiting += notice
            while (waiting.size > MOST_WAITING) waiting.removeFirst()
            val current = shown
            // A newer version of the one on screen takes its place at once.
            if (current == null) next() else if (current.key == notice.key) leave(current)
        }
    }

    // Dismissed before its turn, or while on screen.
    fun forget(key: String) {
        main.post {
            waiting.removeAll { it.key == key }
            shown?.takeIf { it.key == key }?.let(::leave)
        }
    }

    private fun next() {
        val notice = waiting.removeFirstOrNull() ?: return
        val corner = TvStore.of(context).popupCorner
        val scaled = onStage()
        val windows = scaled.getSystemService(WindowManager::class.java)
        val card = TvPopupCard(scaled).build(notice)
        val window = FrameLayout(scaled).apply {
            clipToPadding = false
            val room = scaled.dp(SHADOW_ROOM)
            setPadding(room, room, room, room)
            addView(card, scaled.dp(CARD_W), FrameLayout.LayoutParams.WRAP_CONTENT)
        }
        val added = runLogged("show notification popup") { windows.addView(window, place(scaled, corner)) }
        if (added.isFailure) return waiting.clear()
        val current = Shown(notice.key, window, windows)
        shown = current
        card.alpha = 0f
        card.translationX = scaled.dp(SLIDE) * if (corner.right) 1f else -1f
        card.animate().alpha(1f).translationX(0f).setDuration(ENTER_MS).setInterpolator(EASE)
        main.postDelayed({ leave(current) }, STAY_MS)
    }

    private fun leave(current: Shown) {
        if (shown !== current) return
        val card = current.window.getChildAt(0)
        card.animate().alpha(0f).setDuration(LEAVE_MS).withEndAction {
            if (shown !== current) return@withEndAction
            shown = null
            runLogged("remove notification popup") { current.windows.removeView(current.window) }
            next()
        }
    }

    @SuppressLint("RtlHardcoded") // A side of the screen, whatever the language.
    private fun place(scaled: Context, corner: TvStore.Corner) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        // Not FLAG_NOT_TOUCHABLE: from Android 12 it makes the window see-through.
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT
    ).apply {
        val side = if (corner.right) Gravity.RIGHT else Gravity.LEFT
        gravity = side or if (corner.top) Gravity.TOP else Gravity.BOTTOM
        x = scaled.dp(EDGE - SHADOW_ROOM)
        y = scaled.dp(EDGE - SHADOW_ROOM)
        title = "TvNoticePopup"
    }

    // The home's 960 x 540 dp stage, whatever density the TV reports.
    private fun onStage(): Context {
        val metrics = context.resources.displayMetrics
        val density = minOf(
            metrics.widthPixels.toFloat() / TvLayout.STAGE_W, metrics.heightPixels.toFloat() / TvLayout.STAGE_H
        )
        val config = Configuration().apply { densityDpi = (density * DisplayMetrics.DENSITY_DEFAULT).toInt() }
        return context.createConfigurationContext(config)
    }

    private companion object {
        const val MOST_WAITING = 3
        const val CARD_W = 340
        const val EDGE = 32
        // Around the card, for its shadow and its slide.
        const val SHADOW_ROOM = EDGE
        const val SLIDE = 20
        const val ENTER_MS = 260L
        const val LEAVE_MS = 200L
        const val STAY_MS = 6000L
        val EASE = PathInterpolator(0.2f, 0.8f, 0.2f, 1f)
        val TvStore.Corner.right get() = this == TvStore.Corner.TOP_RIGHT || this == TvStore.Corner.BOTTOM_RIGHT
        val TvStore.Corner.top get() = this == TvStore.Corner.TOP_RIGHT || this == TvStore.Corner.TOP_LEFT
    }
}

private fun Context.dp(value: Int) = Math.round(value * resources.displayMetrics.density)

// The popup's card, in views: a service has no Compose window of its own.
private class TvPopupCard(private val context: Context) {

    fun build(notice: TvNotice): View = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            setColor(TvTheme.surface.toArgb())
            cornerRadius = context.dp(CORNER).toFloat()
            setStroke(context.dp(1), Color.White.copy(alpha = STROKE_ALPHA).toArgb())
        }
        // The background's own outline casts no shadow, for its thin border.
        outlineProvider = rounded(CORNER)
        elevation = context.dp(ELEVATION).toFloat()
        setPadding(context.dp(PAD), context.dp(PAD), context.dp(PAD), context.dp(PAD))
        val iconCorner = if (notice.app.adaptiveIcon) ICON / 2 else 0
        addView(image(notice.app.icon, iconCorner), context.dp(ICON), context.dp(ICON))
        addView(texts(notice), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = context.dp(PAD)
        })
        notice.picture?.let {
            addView(image(it, PICTURE_CORNER), LinearLayout.LayoutParams(context.dp(ICON), context.dp(ICON)).apply {
                marginStart = context.dp(PAD)
            })
        }
    }

    private fun texts(notice: TvNotice) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(line(notice.app.label, TvTheme.noticeApp, 1))
        addView(line(notice.title, TvTheme.noticeTitle, 1))
        if (notice.text.isNotEmpty()) addView(line(notice.text, TvTheme.noticeText, TEXT_LINES))
        for (i in 1 until childCount) getChildAt(i).setPadding(0, context.dp(LINE_GAP), 0, 0)
    }

    private fun line(words: String, style: TextStyle, lines: Int) = TextView(context).apply {
        text = words
        maxLines = lines
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        textSize = style.fontSize.value
        setTextColor(style.color.toArgb())
        typeface = ResourcesCompat.getFont(context, R.font.inter)
        fontVariationSettings = "'wght' ${style.fontWeight?.weight}"
        setLineSpacing(context.dp(LINE_EXTRA).toFloat(), 1f)
    }

    private fun image(bitmap: ImageBitmap, corner: Int) = ImageView(context).apply {
        setImageBitmap(bitmap.asAndroidBitmap())
        scaleType = ImageView.ScaleType.CENTER_CROP
        if (corner > 0) {
            clipToOutline = true
            outlineProvider = rounded(corner)
        }
    }

    private fun rounded(corner: Int) = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) =
            outline.setRoundRect(0, 0, view.width, view.height, context.dp(corner).toFloat())
    }

    private companion object {
        const val CORNER = 16
        const val STROKE_ALPHA = 0.1f
        const val ELEVATION = 8
        const val PAD = 14
        const val ICON = 44
        const val PICTURE_CORNER = 8
        const val TEXT_LINES = 2
        const val LINE_EXTRA = 3
        const val LINE_GAP = 2
    }
}
