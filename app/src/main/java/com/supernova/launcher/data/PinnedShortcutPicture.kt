package com.supernova.launcher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withScale
import kotlin.math.roundToInt

// An app shortcut's picture as a home icon holds it, measured beside the
// launcher this one copies: the art whole in a square, not cut to the icon's
// shape, and (withBadge) its app's icon as a badge past the square's lower
// right corner.
object PinnedShortcutPicture {

    private const val SIDE_PX = GalleryIconCodec.ICON_SIZE
    private const val ART_START = 0.078f
    private const val ART_SIZE = 0.867f
    private const val BADGE_CENTER = 0.8f
    private const val BADGE_SIZE = 0.4f

    // What a pinned shortcut stores: its picture, encoded; null for one with
    // no picture of its own, which shows its app's icon.
    fun encoded(context: Context, shortcut: ShortcutInfo): String? {
        val art = runCatching {
            context.getSystemService(LauncherApps::class.java)
                ?.getShortcutIconDrawable(shortcut, context.resources.displayMetrics.densityDpi)
        }.getOrNull() ?: return null
        val picture = createBitmap(SIDE_PX, SIDE_PX)
        draw(Canvas(picture), art, ART_START + ART_SIZE / 2, ART_SIZE)
        return GalleryIconCodec.encode(picture)
    }

    // The stored picture with the app's icon as its badge.
    fun withBadge(stored: Bitmap, appIcon: Drawable): Bitmap {
        val picture = stored.copy(Bitmap.Config.ARGB_8888, true)
        drawBadge(Canvas(picture), appIcon, picture.width)
        return picture
    }

    // The badge alone, over an icon `side` px across.
    fun drawBadge(canvas: Canvas, appIcon: Drawable, side: Int) {
        val scale = side / SIDE_PX.toFloat()
        canvas.withScale(scale, scale) { draw(this, appIcon, BADGE_CENTER, BADGE_SIZE) }
    }

    // The drawable, a copy of it where it can be: the bounds are set on
    // what is drawn, and an app's icon is shared.
    private fun draw(canvas: Canvas, source: Drawable, center: Float, size: Float) {
        val drawable = source.constantState?.newDrawable()?.mutate() ?: source
        val half = (SIDE_PX * size / 2).roundToInt()
        val middle = (SIDE_PX * center).roundToInt()
        drawable.setBounds(middle - half, middle - half, middle + half, middle + half)
        drawable.draw(canvas)
    }
}
