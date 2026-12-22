package com.supernova.launcher.ui

import android.view.View
import android.view.animation.AccelerateInterpolator
import com.supernova.launcher.databinding.ViewEditModeBinding

// What edit mode shows in the widgets sheet's place on a locked layout: the
// padlock, which unlocks it when held.
class EditLockPanel(private val binding: ViewEditModeBinding, onUnlock: (EditLockPanel) -> Unit) {

    val view: View get() = binding.editLockPanel

    // The peek of the sheet it stands in for, which it is a little taller than.
    var sheetPeek = 0
        private set

    init {
        binding.editUnlock.setOnLongClickListener {
            onUnlock(this)
            true
        }
    }

    fun show(peek: Int) {
        sheetPeek = peek
        view.animate().cancel()
        view.translationY = 0f
        view.layoutParams = view.layoutParams.also { it.height = peek + view.context.dp(RISE_DP) }
        view.visibility = View.VISIBLE
    }

    fun hide() {
        view.animate().cancel()
        view.visibility = View.GONE
    }

    private companion object {
        const val RISE_DP = 24
    }
}

// A panel standing on the screen's bottom edge leaves through it.
fun View.slideOut(distance: Int, durationMs: Long, end: () -> Unit) {
    animate().translationY(distance.toFloat()).setDuration(durationMs)
        .setInterpolator(AccelerateInterpolator()).withEndAction(end).start()
}
