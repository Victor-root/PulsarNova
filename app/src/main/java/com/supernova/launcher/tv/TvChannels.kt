package com.supernova.launcher.tv

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.tv.TvContract
import android.media.tv.TvContract.Channels
import android.media.tv.TvContract.PreviewPrograms
import android.media.tv.TvContract.WatchNextPrograms
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.core.net.toUri

// What a video app shows on the TV's home: a program of one of its rows (a
// film, an episode), or of the "continue watching" row.
@Immutable
@Suppress("LongParameterList")
internal class TvProgram(
    val key: String,
    val packageName: String,
    val title: String,
    val episode: String?,
    val season: String?,
    val number: String?,
    val description: String?,
    val poster: Uri?,
    // Width over height.
    val ratio: Float,
    private val intentUri: String?,
    val durationMs: Long,
    val positionMs: Long,
    // Started and left, as opposed to what an app suggests next.
    val resuming: Boolean = false
) {
    val progress: Float?
        get() = if (positionMs > 0 && durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else null

    val wide get() = ratio > 1f

    // The program's own intent, opened only in the app that published it
    // and without any grant of ours.
    fun intent(): Intent? = TvLinks.safe(intentUri, packageName)
}

// A row an app published, with its programs.
@Immutable
internal class TvChannel(
    val key: String,
    val packageName: String,
    val name: String,
    val browsable: Boolean,
    private val appLinkUri: String?,
    val programs: List<TvProgram>
) {
    fun appLink(): Intent? = TvLinks.safe(appLinkUri, packageName)
}

@Immutable
internal class TvListings(val channels: List<TvChannel>, val watchNext: List<TvProgram>) {
    companion object {
        val EMPTY = TvListings(emptyList(), emptyList())
    }
}

// The rows video apps publish for the TV's home (Android's TV provider, part
// of Android TV, not of Google's apps). Reading another app's rows takes
// READ_TV_LISTINGS, a permission the user grants like any other.
internal object TvChannels {

    const val PERMISSION = "android.permission.READ_TV_LISTINGS"
    val ROOT: Uri = ("content://" + TvContract.AUTHORITY).toUri()

    // Width over height for each of the provider's aspect ratios.
    @Suppress("MagicNumber")
    private val RATIOS = mapOf(
        PreviewPrograms.ASPECT_RATIO_16_9 to 16f / 9f,
        PreviewPrograms.ASPECT_RATIO_3_2 to 3f / 2f,
        PreviewPrograms.ASPECT_RATIO_4_3 to 4f / 3f,
        PreviewPrograms.ASPECT_RATIO_1_1 to 1f,
        PreviewPrograms.ASPECT_RATIO_2_3 to 2f / 3f,
        ASPECT_RATIO_MOVIE_POSTER to 1f / MOVIE_POSTER_HEIGHT
    )
    // The provider's movie poster shape, known to apps through androidx only.
    private const val ASPECT_RATIO_MOVIE_POSTER = 5
    private const val MOVIE_POSTER_HEIGHT = 1.441f
    private const val DEFAULT_RATIO = 16f / 9f

    // False on a TV without the provider, where no app can publish rows.
    fun available(context: Context): Boolean =
        context.packageManager.resolveContentProvider(TvContract.AUTHORITY, 0) != null

    fun allowed(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun load(context: Context): TvListings {
        if (!available(context) || !allowed(context)) return TvListings.EMPTY
        val resolver = context.contentResolver
        val own = context.packageName
        val programs = previewPrograms(resolver).filter { it.second.packageName != own }
            .groupBy({ it.first }, { it.second })
        val channels = query(resolver, Channels.CONTENT_URI, CHANNEL_COLUMNS) { c ->
            val pkg = c.string(Channels.COLUMN_PACKAGE_NAME)
            val id = c.long(Channels._ID)
            if (pkg == null || pkg == own || c.string(Channels.COLUMN_TYPE) != Channels.TYPE_PREVIEW) {
                null
            } else {
                TvChannel(
                    key = "$pkg/$id",
                    packageName = pkg,
                    name = c.text(Channels.COLUMN_DISPLAY_NAME).orEmpty(),
                    browsable = c.long(Channels.COLUMN_BROWSABLE) == 1L,
                    appLinkUri = c.string(Channels.COLUMN_APP_LINK_INTENT_URI),
                    programs = programs[id].orEmpty()
                )
            }
        }.filter { it.programs.isNotEmpty() && it.name.isNotEmpty() }
        return TvListings(channels, watchNext(resolver, own))
    }

    // Each program with its channel, as the app ordered them: by weight,
    // then as they were added. Programs the user removed stay out.
    private fun previewPrograms(resolver: ContentResolver): List<Pair<Long, TvProgram>> =
        query(resolver, PreviewPrograms.CONTENT_URI, PROGRAM_COLUMNS + PREVIEW_COLUMNS) { c ->
            program(c, "p")?.takeIf { c.long(PreviewPrograms.COLUMN_BROWSABLE) != 0L }?.let {
                Triple(c.long(PreviewPrograms.COLUMN_CHANNEL_ID), c.long(PreviewPrograms.COLUMN_WEIGHT), it)
            }
        }.sortedByDescending { it.second }.map { it.first to it.third }

    // What the user started or would watch next, latest first.
    private fun watchNext(resolver: ContentResolver, own: String): List<TvProgram> =
        query(resolver, WatchNextPrograms.CONTENT_URI, PROGRAM_COLUMNS + WATCH_NEXT_COLUMNS) { c ->
            program(c, "w")
                ?.takeIf { it.packageName != own && c.long(WatchNextPrograms.COLUMN_BROWSABLE) != 0L }
                ?.let { c.long(WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS) to it }
        }.sortedByDescending { it.first }.map { it.second }

    // The columns preview and "watch next" programs share.
    private fun program(c: Cursor, kind: String): TvProgram? {
        val pkg = c.string(PreviewPrograms.COLUMN_PACKAGE_NAME)
        val title = c.text(PreviewPrograms.COLUMN_TITLE)
        if (pkg == null || title == null) return null
        val posterArt = c.string(PreviewPrograms.COLUMN_POSTER_ART_URI)
        val positionMs = c.long(PreviewPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS)
        val ratioColumn = if (posterArt != null) {
            PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO
        } else {
            PreviewPrograms.COLUMN_THUMBNAIL_ASPECT_RATIO
        }
        return TvProgram(
            key = "$pkg/$kind/${c.long(PreviewPrograms._ID)}",
            packageName = pkg,
            title = title,
            episode = c.text(PreviewPrograms.COLUMN_EPISODE_TITLE),
            season = c.text(PreviewPrograms.COLUMN_SEASON_DISPLAY_NUMBER),
            number = c.text(PreviewPrograms.COLUMN_EPISODE_DISPLAY_NUMBER),
            description = c.text(PreviewPrograms.COLUMN_SHORT_DESCRIPTION),
            poster = (posterArt ?: c.string(PreviewPrograms.COLUMN_THUMBNAIL_URI))?.let(Uri::parse),
            ratio = c.intOrNull(ratioColumn)?.let(RATIOS::get) ?: DEFAULT_RATIO,
            intentUri = c.string(PreviewPrograms.COLUMN_INTENT_URI),
            durationMs = c.long(PreviewPrograms.COLUMN_DURATION_MILLIS),
            positionMs = positionMs,
            resuming = c.intOrNull(WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE)
                ?.let { it == WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE } ?: (positionMs > 0)
        )
    }

    private fun <T> query(resolver: ContentResolver, uri: Uri, columns: Array<String>, read: (Cursor) -> T?): List<T> =
        runCatching {
            resolver.query(uri, columns, null, null, null)?.use { c ->
                buildList { while (c.moveToNext()) read(c)?.let(::add) }
            }
        }.getOrNull().orEmpty()

    private val CHANNEL_COLUMNS = arrayOf(
        Channels._ID, Channels.COLUMN_PACKAGE_NAME, Channels.COLUMN_TYPE, Channels.COLUMN_DISPLAY_NAME,
        Channels.COLUMN_BROWSABLE, Channels.COLUMN_APP_LINK_INTENT_URI
    )
    private val PROGRAM_COLUMNS = arrayOf(
        PreviewPrograms._ID, PreviewPrograms.COLUMN_PACKAGE_NAME, PreviewPrograms.COLUMN_TITLE,
        PreviewPrograms.COLUMN_EPISODE_TITLE, PreviewPrograms.COLUMN_SEASON_DISPLAY_NUMBER,
        PreviewPrograms.COLUMN_EPISODE_DISPLAY_NUMBER, PreviewPrograms.COLUMN_SHORT_DESCRIPTION,
        PreviewPrograms.COLUMN_POSTER_ART_URI, PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO,
        PreviewPrograms.COLUMN_THUMBNAIL_URI, PreviewPrograms.COLUMN_THUMBNAIL_ASPECT_RATIO,
        PreviewPrograms.COLUMN_INTENT_URI, PreviewPrograms.COLUMN_DURATION_MILLIS,
        PreviewPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, PreviewPrograms.COLUMN_BROWSABLE
    )
    private val PREVIEW_COLUMNS = arrayOf(PreviewPrograms.COLUMN_CHANNEL_ID, PreviewPrograms.COLUMN_WEIGHT)
    private val WATCH_NEXT_COLUMNS = arrayOf(
        WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS, WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE
    )
}

// Reading the provider's columns.
private fun Cursor.string(column: String): String? =
    getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getString)

// Words to show: trimmed, null when there are none.
private fun Cursor.text(column: String): String? = string(column)?.trim()?.takeIf { it.isNotEmpty() }

private fun Cursor.long(column: String): Long =
    getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getLong) ?: 0L

private fun Cursor.intOrNull(column: String): Int? =
    getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getInt)

// Intents written by another app, made safe to start: one may only open the
// app that wrote it, and carries no URI grant of ours and no selector.
internal object TvLinks {

    private const val GRANTS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION

    fun safe(uri: String?, packageName: String): Intent? {
        val intent = uri?.takeIf { it.isNotBlank() }
            ?.let { runCatching { Intent.parseUri(it, Intent.URI_INTENT_SCHEME) }.getOrNull() }
        val targets = listOfNotNull(intent?.component?.packageName, intent?.`package`)
        if (intent == null || targets.any { it != packageName }) return null
        intent.selector = null
        intent.clipData = null
        intent.flags = intent.flags and GRANTS.inv()
        return intent.setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
