package com.supernova.launcher.tv

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.content.pm.ApplicationInfo
import androidx.core.content.pm.PackageInfoCompat
import com.supernova.launcher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

// The Shizuku way to become the TV's home: Shizuku runs, it lets us in, and
// runs the role command for us as the shell user (TvShellService).
internal object TvShizuku {

    private const val REQUEST = 7301
    private const val BIND_TIMEOUT_MS = 15_000L
    // Runs [commands] one after the other; [reached] hears each step done
    // (1: Shizuku answers, 2: it lets us in, 3: the commands ran). Returns
    // what went wrong, or null.
    @Suppress("TooGenericExceptionCaught", "ReturnCount")
    suspend fun run(context: Context, commands: List<List<String>>, reached: (Int) -> Unit): String? {
        if (!Shizuku.pingBinder()) return context.getString(R.string.tv_shizuku_not_running)
        reached(1)
        if (Shizuku.isPreV11()) return context.getString(R.string.tv_shizuku_too_old)
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED && !askPermission()) {
            return context.getString(R.string.tv_shizuku_refused)
        }
        reached(2)
        return try {
            val failure = withShell(context) { shell ->
                commands.firstNotNullOfOrNull { command ->
                    val result = shell.run(command.toTypedArray())
                    result.substringAfter('\n').trim().takeIf { result.substringBefore('\n').trim() != "0" }
                }
            }
            if (failure == null) {
                reached(STEPS)
                null
            } else {
                context.getString(R.string.tv_setup_failed, failure)
            }
        } catch (e: Exception) {
            context.getString(R.string.tv_setup_failed, e.message ?: e.javaClass.simpleName)
        }
    }

    private const val STEPS = 3

    private suspend fun askPermission(): Boolean = suspendCancellableCoroutine { continuation ->
        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode != REQUEST) return
                Shizuku.removeRequestPermissionResultListener(this)
                continuation.resume(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        continuation.invokeOnCancellation { Shizuku.removeRequestPermissionResultListener(listener) }
        Shizuku.requestPermission(REQUEST)
    }

    // A new version of the app gets a new shell process from Shizuku.
    private fun versionCode(context: Context): Int =
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0)).toInt()

    private suspend fun <T> withShell(context: Context, block: (ITvShell) -> T): T {
        val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, TvShellService::class.java.name))
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
            .version(versionCode(context))
        var connection: ServiceConnection? = null
        try {
            val shell = withTimeout(BIND_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val bound = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                            if (continuation.isActive) continuation.resume(ITvShell.Stub.asInterface(binder))
                        }
                        override fun onServiceDisconnected(name: ComponentName?) = Unit
                    }
                    connection = bound
                    Shizuku.bindUserService(args, bound)
                }
            }
            return withContext(Dispatchers.IO) { block(shell) }
        } finally {
            connection?.let { Shizuku.unbindUserService(args, it, true) }
        }
    }
}
