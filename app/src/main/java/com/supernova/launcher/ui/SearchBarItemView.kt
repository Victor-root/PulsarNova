package com.supernova.launcher.ui

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.SurfaceId

// The search bar on a page: the desktop bar at its own height, in the middle
// of the item's cells and short of their sides.
class SearchBarItemView(context: Context) : FrameLayout(context) {

    val bar = SearchBarView(context)

    init {
        val side = context.dp(SIDE_DP)
        val height = context.dp(BottomChrome.SEARCH_BAR_HEIGHT_DP)
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, height, Gravity.CENTER_VERTICAL).apply {
            setMargins(side, 0, side, 0)
        })
        clipChildren = false
    }

    fun style(prefs: LauncherPrefs) = bar.apply(
        SearchBarConfig.decode(prefs.searchBarConfig).desktop,
        Styles.resolve(context, prefs).of(SurfaceId.SEARCH_BAR)
    )

    private companion object {
        const val SIDE_DP = 14
    }
}
