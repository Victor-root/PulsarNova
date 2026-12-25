package com.supernova.launcher.tv

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The programs' posters, read once each from the app that published them,
// a few at a time, as their cards come on screen.
internal class TvPosters(
    private val context: Context,
    private val scope: CoroutineScope,
    private val webImages: () -> Boolean
) {

    // Whether web addresses may be fetched; cards ask again when it changes.
    val web: Boolean get() = webImages()

    private val images = mutableStateMapOf<Uri, ImageBitmap>()
    private val asked = HashSet<Uri>()
    // How many cards show each poster, and the ones none shows any more, the
    // longest gone first.
    private val shown = HashMap<Uri, Int>()
    private val spare = LinkedHashSet<Uri>()
    private val reader = Dispatchers.IO.limitedParallelism(PARALLEL)
    private var retry: Job? = null
    private var retryMs = RETRY_FIRST_MS

    operator fun get(uri: Uri?): ImageBitmap? = uri?.let(images::get)

    fun show(uri: Uri?) {
        if (uri == null) return
        shown[uri] = (shown[uri] ?: 0) + 1
        spare -= uri
        request(uri)
    }

    // A few posters no card shows stay, for a way back; an old TV box has no
    // room for all of them.
    fun leave(uri: Uri?) {
        val cards = shown[uri ?: return] ?: 0
        if (cards > 1) {
            shown[uri] = cards - 1
        } else {
            shown -= uri
            spare += uri
            if (spare.size > SPARE) forget(spare.first())
        }
    }

    // While an app or a video has the screen, it needs the room more.
    fun trim() = spare.toList().forEach(::forget)

    private fun forget(uri: Uri) {
        spare -= uri
        asked -= uri
        images -= uri
    }

    private fun request(uri: Uri) {
        if (!allowed(uri) || !asked.add(uri)) return
        val height = (POSTER_HEIGHT_DP * context.resources.displayMetrics.density).toInt()
        scope.launch {
            withContext(reader) { runCatching { read(context, uri, height) } }
                .onSuccess { image ->
                    retryMs = RETRY_FIRST_MS
                    if (image != null && uri in asked) images[uri] = image
                }
                .onFailure {
                    asked.remove(uri)
                    askAgain()
                }
        }
    }

    // A poster can be out of reach for a while (the network not up yet as the
    // TV starts, the app's server away): those on screen are asked for again,
    // less and less often.
    private fun askAgain() {
        if (retry?.isActive == true) return
        retry = scope.launch {
            delay(retryMs)
            retryMs = minOf(retryMs * 2, RETRY_LAST_MS)
            shown.keys.toList().forEach(::request)
        }
    }

    // A web address waits until the user allows the Internet.
    private fun allowed(uri: Uri) = uri.scheme != WEB || web

    // Posters no program uses any more are let go; the others stay.
    fun keep(uris: Set<Uri>) {
        images.keys.retainAll(uris)
        asked.retainAll(uris)
        spare.retainAll(uris)
    }

    private companion object {
        const val PARALLEL = 3
        const val SPARE = 40
        // A program's card, grown by the focus.
        const val POSTER_HEIGHT_DP = 134
        const val WEB = "https"
        const val AGENT = "PulsarNova"
        const val TIMEOUT_MS = 8000
        val GONE = setOf(HttpURLConnection.HTTP_NOT_FOUND, HttpURLConnection.HTTP_GONE)
        const val RETRY_FIRST_MS = 2000L
        const val RETRY_LAST_MS = 30_000L
        const val MAX_BYTES = 3 * 1024 * 1024
        const val BUFFER = 16 * 1024
        const val BLANK_SAMPLES = 16
        const val ALPHA_SHIFT = 24
        val LOCAL_SCHEMES = setOf(ContentResolver.SCHEME_CONTENT, ContentResolver.SCHEME_ANDROID_RESOURCE)

        // A poster, from the app that published it or (https only, when the
        // user allows it) from the web, scaled to [heightPx]; null when there
        // is none to show. Throws when it could not be had, which may work
        // later.
        fun read(context: Context, uri: Uri, heightPx: Int): ImageBitmap? = when (uri.scheme) {
            WEB -> download(uri)
            in LOCAL_SCHEMES -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IOException("No poster at $uri")
            else -> null
        }?.let { decode(it, heightPx) }

        fun decode(bytes: ByteArray, heightPx: Int): ImageBitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outHeight / (sample * 2) >= heightPx) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                if (bounds.outHeight > heightPx) {
                    inDensity = bounds.outHeight
                    inTargetDensity = heightPx * sample
                }
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = bounds.outHeight.takeIf { it > 0 }
                ?.let { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }
            return bitmap?.takeUnless(::blank)?.asImageBitmap()
        }

        // The picture at a web address, with nothing sent but the request
        // itself: no cookies, no referrer. Null when it is gone for good.
        fun download(uri: Uri): ByteArray? {
            val connection = URL(uri.toString()).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("User-Agent", AGENT)
                val code = connection.responseCode
                if (code in GONE) return null
                if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
                return connection.inputStream.use(::readLimited)
            } finally {
                connection.disconnect()
            }
        }

        // The bytes of [input], as long as it is not larger than a poster can be.
        fun readLimited(input: InputStream): ByteArray {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            var read = input.read(buffer)
            while (read >= 0) {
                out.write(buffer, 0, read)
                if (out.size() > MAX_BYTES) throw IOException("Poster too large")
                read = input.read(buffer)
            }
            return out.toByteArray()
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
