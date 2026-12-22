package com.supernova.launcher.ui

import android.view.ViewGroup
import androidx.viewpager2.widget.ViewPager2

// Zoomed out, the home screen shows the pages on either side at the screen's
// edges.
internal fun ViewPager2.showNeighbours(shown: Boolean) {
    clipChildren = !shown
    (getChildAt(0) as? ViewGroup)?.clipChildren = !shown
}
