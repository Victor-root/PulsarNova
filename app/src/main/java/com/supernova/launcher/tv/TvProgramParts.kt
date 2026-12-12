package com.supernova.launcher.tv

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R

private const val PROGRESS_H = 4
private const val PROGRESS_INSET = 8
private const val TRACK_ALPHA = 0.25f
private const val SHADE_TOP = 0.45f
private const val SHADE_ALPHA = 0.75f
private const val TITLE_LINES = 3
private const val TITLE_LINE = 17
private const val BADGE = 24
private const val BADGE_MARGIN = 8
// The badge and its margin above, the title's own margin below.
private const val BADGE_AND_MARGINS = BADGE + BADGE_MARGIN + 12
private const val MINUTES_IN_HOUR = 60
private const val MS_IN_MINUTE = 60_000L

// A program's card: its poster, or its title on the dark face when the app
// gave no picture this home can read; the part already watched along the
// bottom.
@Composable
internal fun TvProgramCard(
    program: TvProgram,
    owner: TvApp?,
    posters: TvPosters,
    width: Int,
    height: Int,
    focused: Boolean,
    glow: Color,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(program.poster, posters.web) { posters.request(program.poster) }
    val poster = posters[program.poster]
    TvCardFrame(width, height, focused, glow, modifier) {
        if (poster != null) {
            Image(poster, program.title, Modifier.fillMaxSize().background(blankFace), contentScale = ContentScale.Crop)
        } else {
            BlankProgram(program, owner, height)
        }
        program.progress?.let { Progress(it) }
    }
}

@Composable
private fun BlankProgram(program: TvProgram, owner: TvApp?, height: Int) {
    // As many lines of the title as fit under the app's badge.
    val lines = ((height - BADGE_AND_MARGINS) / TITLE_LINE).coerceIn(1, TITLE_LINES)
    Box(Modifier.fillMaxSize().background(blankFace)) {
        owner?.let { AppBadge(it, BADGE, Modifier.align(Alignment.TopStart).padding(BADGE_MARGIN.dp)) }
        TvText(
            program.title,
            Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 12.dp),
            style = TvTheme.cardName.copy(shadow = textShadow),
            maxLines = lines, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Progress(done: Float) {
    // A shade under the bar keeps it readable on a light poster.
    Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp).background(
            Brush.verticalGradient(SHADE_TOP to Color.Transparent, 1f to Color.Black.copy(alpha = SHADE_ALPHA))
        )
    )
    Box(
        Modifier.align(Alignment.BottomCenter).padding(horizontal = PROGRESS_INSET.dp, vertical = PROGRESS_INSET.dp)
            .fillMaxWidth().height(PROGRESS_H.dp)
            .background(Color.White.copy(alpha = TRACK_ALPHA), RoundedCornerShape(2.dp))
    ) {
        Box(
            Modifier.fillMaxWidth(done).height(PROGRESS_H.dp)
                .background(TvTheme.accent, RoundedCornerShape(2.dp))
        )
    }
}

// The details under a program's name: "S1 E4 · The pilot · 25 min left ·
// Jellyfin".
@Composable
internal fun programDetails(program: TvProgram, owner: TvApp?, ownerFirst: Boolean = false): String {
    val locale = LocalConfiguration.current.locales[0]
    val code = when {
        program.season != null && program.number != null ->
            stringResource(R.string.tv_program_episode, program.season, program.number)
        program.number != null -> stringResource(R.string.tv_program_episode_only, program.number)
        else -> null
    }
    val time = when {
        program.progress != null -> stringResource(
            R.string.tv_program_left, duration(program.durationMs - program.positionMs, locale)
        )
        program.durationMs > 0 -> duration(program.durationMs, locale)
        else -> null
    }
    val details = listOfNotNull(code, program.episode, time)
    return (if (ownerFirst) listOfNotNull(owner?.label) + details else details + listOfNotNull(owner?.label))
        .joinToString(" · ")
}

// "1 h 25 min", "40 min", in the language shown.
private fun duration(ms: Long, locale: java.util.Locale): String {
    val minutes = (ms / MS_IN_MINUTE).coerceAtLeast(1)
    val hours = minutes / MINUTES_IN_HOUR
    val format = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT)
    val rest = Measure(minutes % MINUTES_IN_HOUR, MeasureUnit.MINUTE)
    return if (hours > 0) {
        format.formatMeasures(Measure(hours, MeasureUnit.HOUR), rest)
    } else {
        format.formatMeasures(rest)
    }
}

// A program row's title: the row's name, and the app that publishes it.
@Composable
internal fun ProgramRowTitle(row: TvRow, modifier: Modifier) {
    val channel = row.channel
    val owner = row.owner
    if (channel == null || owner == null) {
        TvText(stringResource(row.section?.title ?: R.string.tv_row_continue), modifier, style = TvTheme.rowTitle)
        return
    }
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        AppBadge(owner, 20, Modifier.padding(end = 9.dp))
        TvText(channel.name, style = TvTheme.rowTitle)
        TvText("  ·  " + owner.label, style = TvTheme.rowTitle.copy(color = TvTheme.muted))
    }
}

// What the hero shows for a program: its name, its details, then the start
// of its description.
@Composable
internal fun ProgramHero(program: TvProgram, owner: TvApp?, modifier: Modifier) {
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = Alignment.Top) {
        owner?.let { AppBadge(it, 76, Modifier.padding(end = 18.dp)) }
        Column {
            TvText(
                program.title, style = TvTheme.heroName, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 2.dp).heroLive()
            )
            TvText(programDetails(program, owner), style = TvTheme.heroMeta, maxLines = 1)
            program.description?.let {
                TvText(
                    it, Modifier.padding(top = 8.dp), style = TvTheme.heroDescription,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
