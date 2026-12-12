package com.supernova.launcher.tv

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The programs' posters, read once each from the app that published them,
// a few at a time, as their cards come on screen.
internal class TvPosters(private val context: Context, private val scope: CoroutineScope) {

    private val images = mutableStateMapOf<Uri, ImageBitmap>()
    private val asked = HashSet<Uri>()
    private val reader = Dispatchers.IO.limitedParallelism(PARALLEL)

    operator fun get(uri: Uri?): ImageBitmap? = uri?.let(images::get)

    fun request(uri: Uri?) {
        if (uri == null || !asked.add(uri)) return
        val height = (POSTER_HEIGHT_DP * context.resources.displayMetrics.density).toInt()
        scope.launch {
            withContext(reader) { runCatching { read(context, uri, height) } }
                // One the app could not give (its server away) is asked again
                // next time its card comes on screen.
                .onSuccess { image -> if (image != null) images[uri] = image }
                .onFailure { asked.remove(uri) }
        }
    }

    // Posters no program uses any more are let go; the others stay.
    fun keep(uris: Set<Uri>) {
        images.keys.retainAll(uris)
        asked.retainAll(uris)
    }

    private companion object {
        const val PARALLEL = 3
        // The tallest card, a large tile's poster row, grown by the focus.
        const val POSTER_HEIGHT_DP = 190
        const val BLANK_SAMPLES = 16
        const val ALPHA_SHIFT = 24
        val LOCAL_SCHEMES = setOf(ContentResolver.SCHEME_CONTENT, ContentResolver.SCHEME_ANDROID_RESOURCE)

        // A poster, read from the app that published it and scaled to
        // [heightPx]; null when there is none to show (a web address, as
        // PulsarNova has no Internet access, or a blank picture). Throws when
        // the app could not give it, which may work later.
        fun read(context: Context, uri: Uri, heightPx: Int): ImageBitmap? {
            if (uri.scheme !in LOCAL_SCHEMES) return null
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IOException("No poster at $uri")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outHeight / (sample * 2) >= heightPx) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = bounds.outHeight.takeIf { it > 0 }
                ?.let { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }
            return bitmap?.takeUnless(::blank)?.asImageBitmap()
        }

        // Fully transparent, as some apps' stand-in for a missing picture.
        fun blank(bitmap: Bitmap): Boolean {
            val step = maxOf(1, minOf(bitmap.width, bitmap.height) / BLANK_SAMPLES)
            for (y in 0 until bitmap.height step step) for (x in 0 until bitmap.width step step) {
                if (bitmap.getPixel(x, y) ushr ALPHA_SHIFT != 0) return false
            }
            return true
        }
    }
}
