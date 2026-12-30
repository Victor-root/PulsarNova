package com.supernova.launcher.tv

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.content.pm.ApplicationInfo
import androidx.core.content.pm.PackageInfoCompat
import com.supernova.launcher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.InputStream
import kotlin.coroutines.resume

// The Shizuku way to become the TV's home: Shizuku runs, it lets us in, and
// runs the role command for us as the shell user (TvShellService).
internal object TvShizuku {

    private const val REQUEST = 7301
    private const val BIND_TIMEOUT_MS = 15_000L

    // Whether it runs, and has let us in already.
    fun running(): Boolean = Shizuku.pingBinder()
    fun allowed(): Boolean = running() && !Shizuku.isPreV11() &&
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED

    // Asks it to let us in, where it has not yet. Returns what stands in the
    // way, or null.
    suspend fun allow(context: Context, reached: (Int) -> Unit = {}): String? {
        if (!running()) return context.getString(R.string.tv_shizuku_not_running)
        reached(1)
        return when {
            Shizuku.isPreV11() -> context.getString(R.string.tv_shizuku_too_old)
            !allowed() && !askPermission() -> context.getString(R.string.tv_shizuku_refused)
            else -> null
        }
    }

    // What [command] prints, run at once by Shizuku's own process as the shell
    // user; null when Shizuku is not there for us.
    fun open(vararg command: String): InputStream? = runCatching {
        if (!allowed()) return null
        val service = IShizukuService.Stub.asInterface(Shizuku.getBinder())
        ParcelFileDescriptor.AutoCloseInputStream(service.newProcess(command, null, null).inputStream)
    }.getOrNull()

    // Runs [commands] one after the other; [reached] hears each step done
    // (1: Shizuku answers, 2: it lets us in, 3: the commands ran). Returns
    // what went wrong, or null.
    @Suppress("TooGenericExceptionCaught")
    suspend fun run(context: Context, commands: List<List<String>>, reached: (Int) -> Unit): String? {
        allow(context, reached)?.let { return it }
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
