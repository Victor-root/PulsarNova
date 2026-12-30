package com.supernova.launcher.tv

import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.ui.graphics.asImageBitmap
import com.supernova.launcher.R

// Made-up rows of films for the welcome's preview: on a fresh install no app
// has published any yet, and they are what tells the styles apart.
@Suppress("MagicNumber")
internal object TvSamples {

    // What was started, and how much of it was seen.
    private val started = listOf(
        R.drawable.tv_sample_wide_1 to 0.7f, R.drawable.tv_sample_wide_2 to 0.35f,
        R.drawable.tv_sample_wide_3 to 0.5f, R.drawable.tv_sample_wide_4 to 0.15f
    )
    private val films = listOf(
        R.drawable.tv_sample_tall_1, R.drawable.tv_sample_tall_2, R.drawable.tv_sample_tall_3,
        R.drawable.tv_sample_tall_4, R.drawable.tv_sample_tall_5, R.drawable.tv_sample_tall_6
    )
    private const val WIDE = 16f / 9f
    private const val TALL = 2f / 3f
    private const val LENGTH_MS = 6_000_000L
    private const val ICON_PX = 160

    fun rows(context: Context): List<TvRow> {
        val app = app(context)
        val programs = films.map { program(context, it, TALL) }
        val name = context.getString(R.string.tv_sample_films)
        val channel = TvChannel(app.packageName, app.packageName, name, true, null, programs)
        return listOf(
            TvRow(
                TvStore.Section.RESUME.name, TvStore.Section.RESUME,
                programs = started.map { (picture, seen) -> program(context, picture, WIDE, seen) }
            ),
            TvRow(channel.key, null, programs = programs, channel = channel, owner = app)
        )
    }

    private fun program(context: Context, @DrawableRes picture: Int, ratio: Float, seen: Float = 0f): TvProgram {
        val name = context.resources.getResourceEntryName(picture)
        return TvProgram(
            key = name, packageName = context.packageName, title = "", episode = null, season = null, number = null,
            description = null,
            poster = Uri.Builder().scheme(ContentResolver.SCHEME_ANDROID_RESOURCE).authority(context.packageName)
                .appendPath(picture.toString()).build(),
            ratio = ratio, intentUri = null, durationMs = LENGTH_MS, positionMs = (LENGTH_MS * seen).toLong(),
            resuming = seen > 0
        )
    }

    // The app they would come from: its icon stands in the rail.
    private fun app(context: Context): TvApp {
        val icon = checkNotNull(AppCompatResources.getDrawable(context, R.drawable.tv_sample_films))
        return TvApp(
            packageName = context.packageName, component = ComponentName(context, TvSamples::class.java),
            leanback = true, label = context.getString(R.string.tv_sample_app), banner = null,
            icon = TvApps.render(icon, ICON_PX, ICON_PX).asImageBitmap(), adaptiveIcon = true,
            version = null, category = null, video = true, system = false
        )
    }
}
