package com.supernova.launcher.tv

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R
import com.supernova.launcher.notification.SupernovaNotificationListener
import kotlinx.coroutines.delay

// A special access the notifications or the recent apps need. Android gives it from a page of
// its settings; a TV without that page takes a shell command instead, run
// through Shizuku or root, or typed on a computer.
internal enum class TvAccess(
    @param:StringRes val title: Int,
    @param:StringRes val sub: Int = R.string.tv_access_sub
) {

    NOTICES(R.string.tv_notices_access) {
        override fun page(context: Context) = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

        override fun commands(context: Context): List<List<String>> {
            val listener = ComponentName(context, SupernovaNotificationListener::class.java)
            return listOf(listOf("cmd", "notification", "allow_listener", listener.flattenToString()))
        }

        override fun given(context: Context) = SupernovaNotificationListener.isEnabled(context)
    },
    OVERLAY(R.string.tv_access_overlay) {
        override fun page(context: Context) =
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null))

        override fun commands(context: Context) =
            listOf(listOf("appops", "set", context.packageName, "SYSTEM_ALERT_WINDOW", "allow"))

        override fun given(context: Context) = Settings.canDrawOverlays(context)
    },
    USAGE(R.string.tv_access_usage) {
        override fun page(context: Context) = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

        override fun commands(context: Context) =
            listOf(listOf("appops", "set", context.packageName, "GET_USAGE_STATS", "allow"))

        // Asked for by the recent apps alone, from Android 11 on.
        override fun given(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            context.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            ) == AppOpsManager.MODE_ALLOWED
    },
    // Some TVs have it in their settings, but no way straight to it.
    HOME_KEY(R.string.tv_access_home_key, R.string.tv_access_home_key_sub) {
        override fun page(context: Context) = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

        override fun commands(context: Context) = TvHomeService.turnOn(context)

        override fun given(context: Context) = TvHomeService.isEnabled(context)
    };

    abstract fun page(context: Context): Intent
    abstract fun commands(context: Context): List<List<String>>
    abstract fun given(context: Context): Boolean
}

// The access asked for by hand: which one, what went wrong getting it, and
// the screen it was asked from.
internal class TvAccessHelp(private val state: TvHomeState) {

    var access by mutableStateOf(TvAccess.NOTICES)
        private set
    var error by mutableStateOf("")
        private set
    var from by mutableStateOf(TvScreen.HOME)
        private set
    // The focus: on copying the command, or on trying again.
    var onCopy by mutableStateOf(false)
        private set

    fun show(access: TvAccess, error: String) {
        if (state.screen != TvScreen.ACCESS) from = state.screen
        this.access = access
        this.error = error
        onCopy = false
        state.open(TvScreen.ACCESS)
    }

    fun move(dy: Int) {
        if (dy != 0) onCopy = dy > 0
    }

    fun activate() = if (onCopy) state.host.copyCommand(access) else state.host.ask(listOf(access))

    // Waits for a command typed on a computer, which can come at any time.
    suspend fun watch(context: Context) {
        while (state.screen == TvScreen.ACCESS) {
            state.center.refresh(context)
            state.recents.refresh(context)
            if (access.given(context)) state.back()
            delay(POLL_MS)
        }
    }
}

private const val POLL_MS = 1500L
private const val PAD = 14

// What is left when neither the settings nor a shell gave the access: try
// again, or the command for a computer, to copy or type. It closes by itself once given.
@Composable
internal fun TvAccessPanel(state: TvHomeState) {
    val help = state.accessHelp
    val access = help.access
    val head = @Composable { stringResource(access.title) to stringResource(access.sub) }
    TvSidePanel(state.screen == TvScreen.ACCESS, state.store.grain, head) {
        TvPanelList {
            Column(Modifier.padding(horizontal = (TvLayout.PANEL_PAD - PAD).dp).padding(top = PAD.dp)) {
                EntryRow(retryEntry, focused = !help.onCopy)
                TvText(
                    help.error, Modifier.padding(start = PAD.dp, end = PAD.dp, top = 8.dp),
                    style = TvTheme.step.copy(color = TvTheme.accent), maxLines = Int.MAX_VALUE
                )
                TvText(
                    stringResource(R.string.tv_access_computer),
                    Modifier.padding(start = PAD.dp, end = PAD.dp, top = 22.dp, bottom = 10.dp),
                    style = TvTheme.screenSub, maxLines = Int.MAX_VALUE
                )
                CommandBox(
                    access.commands(LocalContext.current),
                    Modifier.padding(start = PAD.dp, end = PAD.dp, bottom = PAD.dp)
                )
                EntryRow(copyEntry, focused = help.onCopy)
            }
        }
    }
}

private val retryEntry = TvCustomEntry(
    TvLabel.Res(R.string.tv_access_retry), TvLabel.Res(R.string.tv_access_retry_note), null, null
) {}
private val copyEntry = TvCustomEntry(
    TvLabel.Res(R.string.tv_access_copy), TvLabel.Res(R.string.tv_access_copy_note), null, null
) {}
