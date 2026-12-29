package com.supernova.launcher.tv

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Bundle
import android.os.Process
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.supernova.launcher.data.PictureFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// A shortcut an app offers to one of its screens.
@Immutable
internal class TvShortcut(val info: ShortcutInfo) {
    val label: String = (info.shortLabel ?: info.longLabel)?.toString().orEmpty().trim()
}

// Its picture. One that does not fill its frame (a glyph) needs a plate.
@Immutable
internal class TvShortcutIcon(val image: ImageBitmap, val fills: Boolean)

// The shortcuts of every app, listed ahead so that a menu opens whole. Android
// gives them to the default home app only.
internal class TvShortcuts(
    context: Context,
    private val scope: CoroutineScope,
    private val onListed: (Map<String, List<TvShortcut>>) -> Unit
) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private var listing: Job? = null

    fun load() {
        listing?.cancel()
        listing = scope.launch { onListed(withContext(Dispatchers.Default) { list() }) }
    }

    private fun list(): Map<String, List<TvShortcut>> = runCatching {
        if (!launcherApps.hasShortcutHostPermission()) return@runCatching null
        val query = LauncherApps.ShortcutQuery().setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
        )
        launcherApps.getShortcuts(query, Process.myUserHandle())
    }.getOrNull().orEmpty()
        .filter { it.isEnabled }
        .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
        .map(::TvShortcut).filter { it.label.isNotEmpty() }
        .groupBy { it.info.`package` }
        .mapValues { (_, shortcuts) -> shortcuts.take(MAX) }

    // False when its app has withdrawn it, or its screen can't open.
    fun start(shortcut: TvShortcut, from: Rect?, options: Bundle?): Boolean = try {
        launcherApps.startShortcut(shortcut.info, from, options)
        true
    } catch (ignored: ActivityNotFoundException) {
        false
    } catch (ignored: IllegalStateException) {
        false
    } catch (ignored: SecurityException) {
        false
    }

    companion object {
        // As many as Android advises an app to offer.
        private const val MAX = 4

        suspend fun icon(context: Context, shortcut: TvShortcut, sizePx: Int): TvShortcutIcon? =
            withContext(Dispatchers.Default) {
                runCatching {
                    context.getSystemService(LauncherApps::class.java)
                        .getShortcutIconDrawable(shortcut.info, context.resources.displayMetrics.densityDpi)
                }.getOrNull()?.let {
                    val picture = TvApps.square(it, sizePx)
                    TvShortcutIcon(picture.asImageBitmap(), it is AdaptiveIconDrawable || solid(picture))
                }
            }

        private fun solid(picture: Bitmap): Boolean {
            val side = picture.width
            val pixels = IntArray(side * side)
            picture.getPixels(pixels, 0, side, 0, 0, side, side)
            return PictureFrame.solid(pixels, side)
        }
    }
}
