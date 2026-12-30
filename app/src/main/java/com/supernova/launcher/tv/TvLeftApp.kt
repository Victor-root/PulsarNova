package com.supernova.launcher.tv

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

// The app on screen as Home was pressed: which it is, and its picture, taken
// before anything of ours covers it.
internal class TvLeftApp(context: Context) {

    @Volatile
    private var coveredAt = Long.MAX_VALUE

    val used: Deferred<List<TvRecents.Used>> = work.async { TvRecents.used(context) }

    // Null without Shizuku, or taken too late.
    val shot: Deferred<Bitmap?> = work.async { TvShots.take()?.takeIf { it.at < coveredAt }?.image }

    init {
        work.launch {
            val image = shot.await()
            val app = used.await().firstOrNull()
            if (image != null && app != null) TvShots.save(context, app.packageName, image)
        }
    }

    // The app is no longer alone on screen.
    fun cover() {
        if (coveredAt == Long.MAX_VALUE) coveredAt = SystemClock.uptimeMillis()
    }

    private companion object {
        // Not the home's: the picture is worth keeping whatever becomes of it.
        val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
