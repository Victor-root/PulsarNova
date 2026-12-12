package com.supernova.launcher.tv

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import kotlinx.coroutines.delay

private const val MINUTE_MS = 60_000L
// "Sat 12 Dec", in the order and words of the language shown.
private const val DATE_SHORT = "EEEdMMM"
private const val DATE_FULL = "EEEEdMMMM"

// The time, moving on at each new minute: the clock and "opened 5 min ago".
@Composable
internal fun rememberNow() = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(MINUTE_MS - value % MINUTE_MS)
    }
}

@Composable
internal fun Clock(now: Long, full: Boolean) {
    val context = LocalContext.current
    Column(horizontalAlignment = Alignment.End) {
        TvText(AppFormat.time(context, now), style = TvTheme.clock)
        TvText(
            AppFormat.date(context, now, if (full) DATE_FULL else DATE_SHORT),
            style = TvTheme.date.copy(textAlign = TextAlign.End), maxLines = 1
        )
    }
}


// What shows under an app's name, unless the user turned the details off.
@Composable
internal fun appMeta(state: TvHomeState, app: TvApp, now: Long): String =
    if (state.store.appDetails) details(state, app, now) else ""

// "Video · v0.20.1 · opened yesterday": what Android says about the app, and
// when it was last opened from this home.
@Composable
internal fun details(state: TvHomeState, app: TvApp, now: Long): String {
    val opened = state.store.opened[app.packageName]
    val last = when {
        opened == null -> stringResource(R.string.tv_never_opened)
        now - opened < MINUTE_MS -> stringResource(R.string.tv_opened_now)
        else -> stringResource(
            R.string.tv_opened,
            DateUtils.getRelativeTimeSpanString(
                opened, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE
            ).toString().replaceFirstChar { it.lowercase(LocalConfiguration.current.locales[0]) }
        )
    }
    return listOfNotNull(app.category, app.version?.let { stringResource(R.string.tv_version, it) }, last)
        .joinToString(" · ")
}

