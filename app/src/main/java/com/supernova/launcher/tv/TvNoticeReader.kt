package com.supernova.launcher.tv

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap

// Reads one notification into what the home shows of it, with its app's name
// and icon.
internal class TvNoticeReader(private val context: Context) {

    private val apps = ConcurrentHashMap<String, TvNoticeApp>()
    private val pictureSize = (PICTURE_DP * context.resources.displayMetrics.density).toInt()
    private val actionSize = (PILL_ICON * context.resources.displayMetrics.density).toInt()

    fun read(sbn: StatusBarNotification): TvNotice? {
        val app = appOf(sbn.packageName) ?: return null
        val notification = sbn.notification
        val extras = notification.extras
        val title = extras.title()
        val text = extras.text()
        return TvNotice(
            key = sbn.key,
            groupKey = sbn.groupKey.orEmpty(),
            app = app,
            title = title.ifEmpty { text },
            text = if (title.isEmpty()) "" else text,
            body = extras.body().ifEmpty { if (title.isEmpty()) "" else text },
            time = sbn.postTime,
            lasting = !sbn.isClearable,
            picture = notification.getLargeIcon()?.let { icon ->
                runCatching { icon.loadDrawable(context) }.getOrNull()?.let(::picture)
            },
            progress = extras.progress(),
            open = notification.contentIntent,
            autoCancel = notification.has(Notification.FLAG_AUTO_CANCEL),
            actions = actions(sbn)
        )
    }

    // An answer to type has no place here: only the plain buttons.
    private fun actions(sbn: StatusBarNotification): List<TvNoticeAction> {
        val notification = sbn.notification
        // An icon known by its number alone is one of its app's.
        val owner = if (notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
            runCatching { context.createPackageContext(sbn.packageName, 0) }.getOrNull()
        } else {
            null
        }
        return notification.actions.orEmpty()
            .filter { it.actionIntent != null && !it.title.isNullOrBlank() && it.remoteInputs.isNullOrEmpty() }
            .map { action ->
                val icon = owner?.let { runCatching { action.getIcon()?.loadDrawable(it) }.getOrNull() }
                TvNoticeAction(
                    action.title.toString().trim(), action.actionIntent,
                    icon?.let { TvApps.render(it, actionSize, actionSize).asImageBitmap() }
                )
            }
    }

    // At its own proportions, its short side as large as the square it fills.
    private fun picture(drawable: Drawable): ImageBitmap {
        val width = drawable.intrinsicWidth.coerceAtLeast(1)
        val height = drawable.intrinsicHeight.coerceAtLeast(1)
        val scale = pictureSize.toFloat() / minOf(width, height)
        val most = pictureSize * PICTURE_STRETCH
        return TvApps.render(
            drawable, (width * scale).toInt().coerceAtMost(most), (height * scale).toInt().coerceAtMost(most)
        ).asImageBitmap()
    }

    // Null once uninstalled.
    fun appOf(packageName: String): TvNoticeApp? = apps[packageName] ?: try {
        val pm = context.packageManager
        val info = pm.getApplicationInfo(packageName, 0)
        val icon = info.loadIcon(pm)
        TvNoticeApp(
            packageName, info.loadLabel(pm).toString().trim(),
            TvApps.square(icon, pictureSize).asImageBitmap(), icon is AdaptiveIconDrawable
        ).also { apps[packageName] = it }
    } catch (ignored: PackageManager.NameNotFoundException) {
        null
    }

    private companion object {
        const val PICTURE_DP = 48
        // A banner longer than this is squeezed rather than kept whole in memory.
        const val PICTURE_STRETCH = 4
    }
}

internal fun Notification.has(flag: Int) = flags and flag != 0

internal val Notification.isRecommendation get() = category == Notification.CATEGORY_RECOMMENDATION

private fun Bundle.line(key: String) = getCharSequence(key)?.toString()?.trim().orEmpty()

private fun Bundle.title() = line(Notification.EXTRA_TITLE)

private fun Bundle.text() = line(Notification.EXTRA_TEXT).ifEmpty { line(Notification.EXTRA_SUB_TEXT) }

// The long text, or the lines of an inbox.
private fun Bundle.body() = line(Notification.EXTRA_BIG_TEXT).ifEmpty {
    getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty().joinToString("\n") { it.toString().trim() }
}

private fun Bundle.progress(): Float? {
    val max = getInt(Notification.EXTRA_PROGRESS_MAX)
    if (max <= 0 || getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) return null
    return (getInt(Notification.EXTRA_PROGRESS).toFloat() / max).coerceIn(0f, 1f)
}

internal fun words(title: String, text: String) = "$title\n$text".trim()

internal fun Bundle.words() = words(title(), text())
