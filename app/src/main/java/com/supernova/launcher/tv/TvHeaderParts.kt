package com.supernova.launcher.tv

import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import kotlinx.coroutines.delay

internal const val MINUTE_MS = 60_000L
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

// The top of a screen: the logo, its title, what [buttons] it has, the clock.
@Composable
internal fun TvTopBar(store: TvStore, title: String, now: Long, buttons: @Composable () -> Unit = {}) {
    Row(
        Modifier.at(TvLayout.RAIL_TEXT_X, TvLayout.TOP)
            .width((TvLayout.STAGE_W - TvLayout.RAIL_TEXT_X - TvLayout.RAIL_RIGHT).dp).height(40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(store.logo.drawable), null, Modifier.size(34.dp))
        Spacer(Modifier.width(12.dp))
        TvText(title, style = TvTheme.brand)
        Spacer(Modifier.weight(1f))
        buttons()
        if (store.clock) {
            Spacer(Modifier.width(12.dp))
            Clock(now, store.dateFull)
        }
    }
}

// What shows under an app's name, unless the user turned the details off.
@Composable
internal fun appMeta(state: TvHomeState, app: TvApp, now: Long): String =
    if (state.store.appDetails) details(state, app, now) else ""

// "5 min ago", "yesterday", to go inside a sentence.
@Composable
internal fun ago(time: Long, now: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return DateUtils.getRelativeTimeSpanString(
        time, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE
    ).toString().replaceFirstChar { it.lowercase(locale) }
}

// "Video · v0.20.1 · opened yesterday": what Android says about the app, and
// when it was last opened from this home.
@Composable
internal fun details(state: TvHomeState, app: TvApp, now: Long): String {
    val opened = state.store.opened[app.packageName]
    val last = when {
        opened == null -> stringResource(R.string.tv_never_opened)
        now - opened < MINUTE_MS -> stringResource(R.string.tv_opened_now)
        else -> stringResource(R.string.tv_opened, ago(opened, now))
    }
    return listOfNotNull(app.category, app.version?.let { stringResource(R.string.tv_version, it) }, last)
        .joinToString(" · ")
}

