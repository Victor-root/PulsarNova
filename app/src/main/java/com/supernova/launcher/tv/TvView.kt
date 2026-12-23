package com.supernova.launcher.tv

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

// The home's view. Where memory is short it goes whole while an app has the
// screen, as Compose keeps the last pictures of a view it only empties, and
// is made again on the way back. The state, and so the focus, stays.
internal class TvView(
    private val activity: ComponentActivity,
    private val saveMemory: () -> Boolean,
    private val onLeft: () -> Unit,
    private val content: @Composable () -> Unit
) : DefaultLifecycleObserver {

    private var drawn = false

    override fun onStart(owner: LifecycleOwner) {
        if (drawn) return
        activity.setContentView(ComposeView(activity).apply { setContent(content) })
        drawn = true
    }

    override fun onStop(owner: LifecycleOwner) {
        if (!saveMemory()) return
        activity.setContentView(View(activity))
        drawn = false
        onLeft()
    }
}
