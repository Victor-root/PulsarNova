package com.supernova.launcher.tv

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

// One app as the TV home shows it. A TV app (LEANBACK_LAUNCHER) comes with
// its 16:9 banner; an app made for phones has none and is drawn as a square
// tile from its icon.
@Immutable
@Suppress("LongParameterList")
internal class TvApp(
    val packageName: String,
    val component: ComponentName,
    val leanback: Boolean,
    val label: String,
    val banner: ImageBitmap?,
    // Square, edge to edge for an adaptive icon (layers drawn past the mask);
    // a legacy icon as drawn by its app, transparent corners included.
    val icon: ImageBitmap,
    val adaptiveIcon: Boolean,
    val version: String?,
    val category: String?,
    val video: Boolean,
    val system: Boolean
) {
    val launchIntent: Intent
        get() = Intent(Intent.ACTION_MAIN)
            .addCategory(if (leanback) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER)
            .setComponent(component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
}

internal object TvApps {

    // Banners are drawn for the largest tile (208 dp wide) and icons for the
    // hero (76 dp), so focus scaling stays sharp.
    private const val BANNER_WIDTH_DP = 208
    private const val BANNER_HEIGHT_DP = 117
    private const val ICON_DP = 80
    // An adaptive icon's layers are 108 units for a 72-unit visible area.
    private const val ADAPTIVE_BLEED = 0.25f

    // The apps as last read, for the recent apps: read again for them, they
    // would come late.
    @Volatile
    private var last: List<TvApp> = emptyList()

    suspend fun known(context: Context): List<TvApp> =
        last.ifEmpty { withContext(Dispatchers.Default) { load(context) } }

    // Every launchable app in alphabetical order, one entry per package (its
    // TV activity when it has one), ours left out. Drawing their pictures is
    // most of the work, shared among the processor's cores.
    suspend fun load(context: Context): List<TvApp> = coroutineScope {
        val pm = context.packageManager
        val seen = HashSet<String>()
        val tv = query(pm, Intent.CATEGORY_LEANBACK_LAUNCHER)
        val phone = query(pm, Intent.CATEGORY_LAUNCHER)
        val collator = Collator.getInstance()
        (tv.map { it to true } + phone.map { it to false })
            .filter { (info, _) ->
                val pkg = info.activityInfo.packageName
                pkg != context.packageName && seen.add(pkg)
            }
            .map { (info, leanback) -> async { runCatching { build(context, pm, info, leanback) }.getOrNull() } }
            .awaitAll().filterNotNull()
            .sortedWith(compareBy(collator) { it.label }).also { last = it }
    }

    private fun query(pm: PackageManager, category: String): List<ResolveInfo> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)

    private fun build(context: Context, pm: PackageManager, info: ResolveInfo, leanback: Boolean): TvApp {
        val activity = info.activityInfo
        val app = activity.applicationInfo
        val density = context.resources.displayMetrics.density
        val banner = activity.loadBanner(pm)?.let {
            render(it, (BANNER_WIDTH_DP * density).toInt(), (BANNER_HEIGHT_DP * density).toInt())
        }
        val iconDrawable = activity.loadIcon(pm)
        val iconPx = (ICON_DP * density).toInt()
        val adaptive = iconDrawable is AdaptiveIconDrawable
        val icon = square(iconDrawable, iconPx)
        val packageInfo = runCatching { pm.getPackageInfo(activity.packageName, 0) }.getOrNull()
        return TvApp(
            packageName = activity.packageName,
            component = ComponentName(activity.packageName, activity.name),
            leanback = leanback,
            label = info.loadLabel(pm).toString().trim(),
            banner = banner?.asImageBitmap(),
            icon = icon.asImageBitmap(),
            adaptiveIcon = adaptive,
            version = packageInfo?.versionName,
            category = categoryOf(context, app),
            video = app.category == ApplicationInfo.CATEGORY_VIDEO,
            system = app.flags and ApplicationInfo.FLAG_SYSTEM != 0
        )
    }

    private fun categoryOf(context: Context, app: ApplicationInfo): String? =
        if (app.category == ApplicationInfo.CATEGORY_UNDEFINED) null
        else ApplicationInfo.getCategoryTitle(context, app.category)?.toString()

    // An app's icon as TvApp and the notifications hold it.
    fun square(icon: Drawable, size: Int): Bitmap =
        if (icon is AdaptiveIconDrawable) fullBleed(icon, size) else render(icon, size, size)

    fun render(drawable: Drawable, width: Int, height: Int): Bitmap {
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        return bitmap
    }

    // The background and foreground layers, as large as the square, without
    // the system's mask: the TV home rounds them itself.
    private fun fullBleed(icon: AdaptiveIconDrawable, size: Int): Bitmap {
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val bleed = (size * ADAPTIVE_BLEED).toInt()
        listOfNotNull(icon.background, icon.foreground).forEach {
            it.setBounds(-bleed, -bleed, size + bleed, size + bleed)
            it.draw(canvas)
        }
        return bitmap
    }
}
