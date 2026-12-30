package com.supernova.launcher.tv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import androidx.annotation.WorkerThread
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer

// The pictures of the apps in the recent apps: what was on screen as each was
// left. Android TV keeps none, so the home takes them itself, through Shizuku.
// They stay in the app's private cache, one per app.
internal object TvShots {

    // [at], on the clock of the uptime: when the screen was read.
    class Shot(val image: Bitmap, val at: Long)

    private const val DIR = "recents"
    private const val QUALITY = 85
    // Sharp on the largest card, 736 pixels at 1080p, and good enough for the
    // whole screen it grows to for an instant.
    private const val WIDTH = 960
    private const val STRIP = 60
    // Android's number for the pixel format read here.
    private const val RGBA = 1
    private const val BYTES = 4
    private const val SAMPLES = 24
    private const val DARK = 12

    // The screen as it is; null without Shizuku, or when an app keeps its
    // screen to itself (it comes out black).
    @WorkerThread
    fun take(): Shot? = runCatching { TvShizuku.open("screencap")?.use(::read) }.getOrNull()

    // screencap writes the width, the height, the pixel format and the colour
    // space, then the pixels.
    private fun read(stream: InputStream): Shot? {
        val data = DataInputStream(stream.buffered())
        val width = Integer.reverseBytes(data.readInt())
        val height = Integer.reverseBytes(data.readInt())
        val format = Integer.reverseBytes(data.readInt())
        data.readInt()
        val at = SystemClock.uptimeMillis()
        return if (format == RGBA) shrunk(data, width, height)?.let { Shot(it, at) } else null
    }

    // Read and scaled a strip at a time: whole, a 4K screen takes 33 MB.
    private fun shrunk(data: DataInputStream, width: Int, height: Int): Bitmap? {
        val step = maxOf(1, width / WIDTH)
        val strip = createBitmap(width, step * STRIP).apply { setHasAlpha(false) }
        val pixels = ByteArray(strip.width * strip.height * BYTES)
        val image = createBitmap(width / step, height / step)
        val canvas = Canvas(image)
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        for (y in 0 until height step strip.height) {
            val rows = minOf(strip.height, height - y)
            data.readFully(pixels, 0, width * rows * BYTES)
            strip.copyPixelsFromBuffer(ByteBuffer.wrap(pixels))
            val to = Rect(0, y / step, image.width, (y + rows) / step)
            canvas.drawBitmap(strip, Rect(0, 0, width, rows), to, smooth)
        }
        return image.takeUnless(::dark)
    }

    private fun dark(image: Bitmap): Boolean {
        val dx = maxOf(1, image.width / SAMPLES)
        val dy = maxOf(1, image.height / SAMPLES)
        for (y in dy / 2 until image.height step dy) for (x in dx / 2 until image.width step dx) {
            val color = image[x, y]
            val light = maxOf(
                android.graphics.Color.red(color), android.graphics.Color.green(color),
                android.graphics.Color.blue(color)
            )
            if (light > DARK) return false
        }
        return true
    }

    private fun dir(context: Context) = File(context.cacheDir, DIR)

    private fun file(context: Context, packageName: String) = File(dir(context), "$packageName.jpg")

    @WorkerThread
    fun save(context: Context, packageName: String, image: Bitmap) {
        dir(context).mkdirs()
        file(context, packageName).outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
    }

    @WorkerThread
    fun load(context: Context, packageName: String): Bitmap? =
        BitmapFactory.decodeFile(file(context, packageName).path)

    fun forget(context: Context, packageName: String) {
        file(context, packageName).delete()
    }

    // Only the pictures of [packages] stay.
    @WorkerThread
    fun keep(context: Context, packages: Set<String>) {
        dir(context).listFiles()?.filter { it.nameWithoutExtension !in packages }?.forEach(File::delete)
    }
}
