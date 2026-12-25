package com.supernova.launcher.tv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.supernova.launcher.R
import kotlinx.coroutines.delay

private const val MENU_FADE_MS = 220
private const val MENU_SLIDE_MS = 260
private const val MENU_SLIDE = 24
private const val ITEM_MS = 180
private const val ITEM_GROW = 0.03f
private const val DISABLED = 0.4f

// The menu of one app or program, opened by holding OK: a panel on the
// right over the dimmed home.
@Composable
internal fun TvMenu(state: TvHomeState, posters: TvPosters) {
    val open = state.menuOpen
    // Keeps the panel's content while it fades out.
    val shown = remember { arrayOfNulls<Any>(1) }
    if (open) shown[0] = state.menuRail ?: state.menuProgram ?: state.menuApp
    AnimatedVisibility(
        open,
        enter = fadeIn(tween(MENU_FADE_MS)),
        exit = fadeOut(tween(MENU_FADE_MS))
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xAD050304))) {
            val item = shown[0] ?: return@Box
            Column(
                Modifier.align(Alignment.CenterEnd).padding(end = TvLayout.SIDE.dp).width(340.dp)
                    .animateEnterExit(
                        enter = slideInHorizontally(TvTheme.move(MENU_SLIDE_MS)) { (it * MENU_SLIDE / 340f).toInt() },
                        exit = slideOutHorizontally(TvTheme.move(MENU_SLIDE_MS)) { (it * MENU_SLIDE / 340f).toInt() }
                    )
                    .dropShadow(RoundedCornerShape(16.dp)) {
                        radius = 60.dp.toPx()
                        offset = Offset(0f, 24.dp.toPx())
                        color = Color.Black
                        alpha = 0.6f
                    }
                    .background(TvTheme.surface, RoundedCornerShape(16.dp))
                    .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 14.dp)
            ) {
                val owner = when (item) {
                    is TvProgram -> state.appOf(item.packageName)
                    is TvRow -> item.owner
                    else -> null
                }
                when (item) {
                    is TvApp -> MenuHead(item)
                    is TvProgram -> ProgramHead(item, owner, posters)
                    is TvRow -> RailHead(item, owner)
                }
                val items = if (open) state.menuItems() else emptyList()
                val favourite = item is TvApp && item.packageName in state.store.favourites
                items.forEachIndexed { i, entry ->
                    MenuRow(entry, favourite, owner?.label.orEmpty(), i == state.menuIndex)
                }
            }
        }
    }
}

@Composable
private fun MenuHead(app: TvApp) {
    Row(Modifier.padding(start = 6.dp, end = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(8.dp)
        Image(
            app.banner ?: app.icon, null,
            Modifier.size(if (app.banner != null) 92.dp else 52.dp, 52.dp).clip(shape),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.width(14.dp))
        Column {
            TvText(app.label, style = TvTheme.panelName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TvText(
                if (app.banner == null) stringResource(R.string.tv_menu_phone_app)
                else listOfNotNull(app.category, app.version?.let { stringResource(R.string.tv_version, it) })
                    .joinToString(" · "),
                style = TvTheme.panelSub, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// The head of a rail icon's menu: the app that publishes the row, or the
// row's own name.
@Composable
private fun RailHead(row: TvRow, owner: TvApp?) {
    Row(Modifier.padding(start = 6.dp, end = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        owner?.let {
            AppBadge(it, 44, Modifier.padding(end = 14.dp))
        }
        Column {
            TvText(
                owner?.label ?: stringResource(row.section?.title ?: R.string.tv_rail_apps), style = TvTheme.panelName,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            row.channel?.let {
                TvText(it.name, style = TvTheme.panelSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ProgramHead(program: TvProgram, owner: TvApp?, posters: TvPosters) {
    Row(Modifier.padding(start = 6.dp, end = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        val poster = posters[program.poster]
        val width = if (program.wide) 92 else 36
        if (poster != null) {
            Image(
                poster, null, Modifier.size(width.dp, 52.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.width(14.dp))
        }
        Column {
            TvText(program.title, style = TvTheme.panelName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TvText(
                programDetails(program, owner), style = TvTheme.panelSub, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MenuRow(item: TvMenuItem, favourite: Boolean, appName: String, focused: Boolean) {
    val lift by animateFloatAsState(if (focused) 1f else 0f, TvTheme.move(ITEM_MS), label = "item")
    val fill by animateColorAsState(if (focused) TvTheme.focusFill else Color.Transparent, label = "itemFill")
    val ink by animateColorAsState(if (focused) TvTheme.focusInk else TvTheme.text, label = "itemInk")
    val (icon, label) = when (item.action) {
        TvMenuAction.OPEN -> R.drawable.ic_tv_open to R.string.tv_menu_open
        TvMenuAction.FAVOURITE ->
            if (favourite) R.drawable.ic_tv_close to R.string.tv_menu_remove_favourite
            else R.drawable.ic_tv_star to R.string.tv_menu_add_favourite
        TvMenuAction.MOVE -> R.drawable.ic_tv_move to R.string.tv_menu_move
        TvMenuAction.HIDE -> R.drawable.ic_tv_hide to R.string.tv_menu_hide
        TvMenuAction.INFO -> R.drawable.ic_tv_info to R.string.tv_menu_info
        TvMenuAction.UNINSTALL -> R.drawable.ic_tv_uninstall to R.string.tv_menu_uninstall
        TvMenuAction.OPEN_APP -> R.drawable.ic_tv_apps to R.string.tv_menu_open_app
        TvMenuAction.HIDE_ROW -> R.drawable.ic_tv_hide to R.string.tv_menu_hide_row
    }
    Row(
        Modifier.padding(bottom = 2.dp).fillMaxWidth().height(52.dp)
            .graphicsLayer {
                val s = 1f + ITEM_GROW * lift
                scaleX = s
                scaleY = s
                alpha = if (item.enabled) 1f else DISABLED
            }
            .background(fill, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TvIcon(icon, 22.dp, ink)
        Spacer(Modifier.width(14.dp))
        TvText(stringResource(label, appName), style = TvTheme.menuItem.copy(color = ink))
    }
}

private const val TOAST_MS = 1800L
private const val TOAST_FADE_MS = 200
private const val TOAST_RISE = 12
private const val TOAST_BOTTOM = 48
private const val TOAST_LOW = 24

// The short line at the bottom of the screen.
@Composable
internal fun TvToastLine(state: TvHomeState) {
    val toast = state.toast
    val last = remember { arrayOfNulls<TvToast>(1) }
    if (toast != null) last[0] = toast
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(TOAST_MS)
            state.clearToast(toast)
        }
    }
    val rise = with(LocalDensity.current) { TOAST_RISE.dp.roundToPx() }
    // Lower under the ways to become the home, which reach further down.
    val bottom = if (state.screen == TvScreen.SETUP) TOAST_LOW else TOAST_BOTTOM
    Box(Modifier.fillMaxSize().padding(bottom = bottom.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            toast != null,
            enter = fadeIn(tween(TOAST_FADE_MS)) + slideInVertically(tween(TOAST_FADE_MS)) { rise },
            exit = fadeOut(tween(TOAST_FADE_MS)) + slideOutVertically(tween(TOAST_FADE_MS)) { rise }
        ) {
            TvText(
                last[0]?.text.orEmpty(),
                Modifier.background(TvTheme.focusFill, RoundedCornerShape(10.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                style = TvTheme.toast
            )
        }
    }
}
