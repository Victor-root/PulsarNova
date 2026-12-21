package com.supernova.launcher.tv

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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
    NOTICES(R.drawable.ic_tv_bell, R.string.tv_notices_title, R.string.tv_notices_title, R.string.tv_notices_note),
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
            Box {
                TvRoundButton(button.icon, focused == button, stringResource(button.label))
                if (button == TvTopButton.NOTICES) CountBadge(state.center.count)
            }
        }
    }
}

// How many notifications wait, on the bell's corner.
@Composable
private fun BoxScope.CountBadge(count: Int) {
    if (count == 0) return
    Box(
        Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp)
            .height(18.dp).widthIn(min = 18.dp).background(TvTheme.logoStart, RoundedCornerShape(9.dp))
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        TvText(if (count > MOST_COUNTED) "$MOST_COUNTED+" else count.toString(), style = TvTheme.badge)
    }
}

private const val MOST_COUNTED = 9

// The system's assistant, whichever one the device has.
internal fun assistIntent() = Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

internal fun Context.hasAssistant() = assistIntent().resolveActivity(packageManager) != null
