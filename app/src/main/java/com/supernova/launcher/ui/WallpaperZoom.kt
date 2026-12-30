package com.supernova.launcher.ui

import android.animation.ObjectAnimator
import android.animation.TypeEvaluator
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.os.Build
import android.os.IBinder
import java.lang.reflect.Method

// The wallpaper zoom-out behind an opening drawer. setWallpaperZoomOut
// (IBinder, float) exists since Android 11 but is not in the SDK, so it is
// looked up once, reflectively; newer releases hide it from apps, which are
// let through to that one call. Where even that fails there is no zoom to
// offer: null, and settings leaves the toggle out instead of showing one that
// does nothing.
object WallpaperZoom {

    private const val NAME = "setWallpaperZoomOut"
    private const val SIGNATURE = "Landroid/app/WallpaperManager;->$NAME(Landroid/os/IBinder;F)V"

    val method: Method? by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@lazy null
        find() ?: runCatching { exempt() }.getOrNull()?.let { find() }
    }

    val supported: Boolean get() = method != null

    private fun find(): Method? = runCatching {
        WallpaperManager::class.java.getMethod(NAME, IBinder::class.java, Float::class.javaPrimitiveType)
    }.getOrNull()

    // The runtime keeps a list of hidden calls open to the process, with a
    // setter that apps can't look up; the animation framework, which looks
    // setters up by name, can. Nothing is animated.
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi", "Recycle")
    private fun exempt() {
        val runtime = Class.forName("dalvik.system.VMRuntime").getDeclaredMethod("getRuntime").invoke(null)
        val allowed = arrayOf(SIGNATURE)
        ObjectAnimator.ofObject(
            runtime, "hiddenApiExemptions", TypeEvaluator<Array<String>> { _, _, end -> end }, allowed, allowed
        ).setCurrentFraction(1f)
    }
}
