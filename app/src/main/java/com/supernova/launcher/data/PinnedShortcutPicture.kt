package com.supernova.launcher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import kotlin.math.roundToInt

// An app shortcut's picture as a home icon holds it, measured beside the
// launcher this one copies: the art whole in a square, not cut to the icon's
// shape, and its app's icon as a badge past the square's lower right corner.
object PinnedShortcutPicture {

    private const val SIDE_PX = GalleryIconCodec.ICON_SIZE
    private const val ART_START = 0.078f
    private const val ART_SIZE = 0.867f
    private const val BADGE_CENTER = 0.8f
    private const val BADGE_SIZE = 0.4f

    // What a pinned shortcut stores: its picture and its app's badge, encoded;
    // null for one with no picture of its own, which shows its app's icon.
    fun encoded(context: Context, catalog: AppCatalog, shortcut: ShortcutInfo, userSerial: Long): String? {
        val art = runCatching {
            context.getSystemService(LauncherApps::class.java)
                ?.getShortcutIconDrawable(shortcut, context.resources.displayMetrics.densityDpi)
        }.getOrNull() ?: return null
        val owner = catalog.mainActivityFor(shortcut.`package`, userSerial, shortcut.activity?.className)
        return GalleryIconCodec.encode(compose(art, owner?.let(catalog::iconFor)))
    }

    private fun compose(art: Drawable, appIcon: Drawable?): Bitmap {
        val picture = createBitmap(SIDE_PX, SIDE_PX)
        val canvas = Canvas(picture)
        draw(canvas, art, ART_START + ART_SIZE / 2, ART_SIZE)
        appIcon?.let { draw(canvas, it, BADGE_CENTER, BADGE_SIZE) }
        return picture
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
