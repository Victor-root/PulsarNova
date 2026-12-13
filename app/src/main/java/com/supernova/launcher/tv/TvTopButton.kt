package com.supernova.launcher.tv

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

// The round buttons at the right of the home's top bar, in the order the
// focus visits them. [label] is what a screen reader says.
internal enum class TvTopButton(val icon: Int, val label: Int, val title: Int, val note: Int) {
    ASSISTANT(
        R.drawable.ic_tv_mic, R.string.tv_assistant_title, R.string.tv_assistant_title, R.string.tv_assistant_note
    ),
    SEARCH(R.drawable.ic_tv_search, R.string.tv_search_hint, R.string.tv_search_title, R.string.tv_search_note),
    ANDROID(
        R.drawable.ic_tv_settings, R.string.tv_action_android_settings, R.string.tv_action_android_settings,
        R.string.tv_android_settings_note
    ),
    SETTINGS(R.drawable.ic_tv_tune, R.string.tv_settings_title, R.string.tv_settings_title, R.string.tv_settings_note)
}

@Composable
internal fun TvTopButtons(state: TvHomeState) {
    val focused = state.focusedTopButton
    Row {
        state.topButtons.forEachIndexed { i, button ->
            if (i > 0) Spacer(Modifier.width(10.dp))
            TvRoundButton(button.icon, focused == button, stringResource(button.label))
        }
    }
}

// The system's assistant, whichever one the device has.
internal fun assistIntent() = Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

internal fun Context.hasAssistant() = assistIntent().resolveActivity(packageManager) != null
