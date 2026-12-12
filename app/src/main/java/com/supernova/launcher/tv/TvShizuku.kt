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
    private val method = TvSetup.Method.SHIZUKU

    @Suppress("TooGenericExceptionCaught", "ReturnCount")
    suspend fun run(context: Context, setup: TvSetup) {
        if (!Shizuku.pingBinder()) {
            setup.fail(method, context.getString(R.string.tv_shizuku_not_running))
            return
        }
        setup.reached(method, 1)
        if (Shizuku.isPreV11()) {
            setup.fail(method, context.getString(R.string.tv_shizuku_too_old))
            return
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED && !askPermission()) {
            setup.fail(method, context.getString(R.string.tv_shizuku_refused))
            return
        }
        setup.reached(method, 2)
        try {
            val result = withShell(context) { it.run(TvSetup.shellCommand(context.packageName).toTypedArray()) }
            if (result.substringBefore('\n').trim() != "0") {
                setup.fail(method, context.getString(R.string.tv_setup_failed, result.substringAfter('\n').trim()))
            } else {
                setup.reached(method, method.steps.size)
            }
        } catch (e: Exception) {
            setup.fail(method, context.getString(R.string.tv_setup_failed, e.message ?: e.javaClass.simpleName))
        }
    }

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

    private suspend fun <T> withShell(context: Context, block: (ITvShell) -> T): T {
        val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, TvShellService::class.java.name))
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
            .version(PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0)).toInt())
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
