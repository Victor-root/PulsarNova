package com.supernova.launcher.tv

import android.content.Context
import android.view.KeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

// The key of the remote that opens the notifications over any app, and the
// panel that asks for it.
internal class TvNoticeKey(private val state: TvHomeState) {

    var refused by mutableStateOf(false)
        private set

    fun reset() {
        refused = false
    }

    // Taken as it is let go, so that no screen gets half of a press. False
    // leaves a key like the volume's to Android.
    fun pressed(keyCode: Int, down: Boolean): Boolean {
        val free = TvRemote.free(keyCode)
        if (!down) {
            if (free) {
                state.store.noticeKey = keyCode
                state.back()
            } else {
                refused = true
            }
        }
        return free || keyCode in TvRemote.ARROWS || keyCode in TvRemote.OK_KEYS
    }

    companion object {
        private val NAMES = mapOf(
            KeyEvent.KEYCODE_MENU to R.string.tv_key_name_menu,
            KeyEvent.KEYCODE_INFO to R.string.tv_key_name_info,
            KeyEvent.KEYCODE_GUIDE to R.string.tv_key_name_guide,
            KeyEvent.KEYCODE_PROG_RED to R.string.tv_key_name_red,
            KeyEvent.KEYCODE_PROG_GREEN to R.string.tv_key_name_green,
            KeyEvent.KEYCODE_PROG_YELLOW to R.string.tv_key_name_yellow,
            KeyEvent.KEYCODE_PROG_BLUE to R.string.tv_key_name_blue
        )

        fun name(context: Context, keyCode: Int): String =
            NAMES[keyCode]?.let(context::getString) ?: context.getString(R.string.tv_key_name_other, keyCode)
    }
}

private const val PAD = 14

@Composable
internal fun TvNoticeKeyPanel(state: TvHomeState) {
    val open = state.screen == TvScreen.KEY
    val head = @Composable {
        stringResource(R.string.tv_pref_anywhere_key) to stringResource(R.string.tv_key_press)
    }
    TvSidePanel(open, state.store.grain, head) {
        TvPanelList {
            Column(Modifier.padding(horizontal = TvLayout.PANEL_PAD.dp).padding(top = PAD.dp)) {
                TvText(stringResource(R.string.tv_key_press_note), style = TvTheme.step, maxLines = Int.MAX_VALUE)
                if (state.noticeKey.refused) {
                    TvText(
                        stringResource(R.string.tv_key_refused), Modifier.padding(top = PAD.dp),
                        style = TvTheme.step.copy(color = TvTheme.accent), maxLines = Int.MAX_VALUE
                    )
                }
            }
        }
    }
}
