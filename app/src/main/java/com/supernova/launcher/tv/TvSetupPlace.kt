package com.supernova.launcher.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// The focus on the screen that makes this the home: on one of the ways, or,
// once done, on the way on.
internal class TvSetupPlace(private val setup: TvSetup) {

    var index by mutableIntStateOf(0)
        private set
    // Opened by the welcome, whose last step it is: the home comes next.
    var welcoming by mutableStateOf(false)
    var onContinue by mutableStateOf(false)
        private set

    val done get() = welcoming && setup.held
    val method get() = setup.methods[index.coerceIn(0, setup.methods.lastIndex)]

    fun reset() {
        index = setup.methods.indexOf(setup.used).coerceAtLeast(0)
        welcoming = false
        onContinue = false
    }

    // The way on takes the focus as soon as it shows.
    fun arrive() {
        onContinue = done
    }

    // The way on is on the right, under the steps.
    fun move(dx: Int, dy: Int) {
        when {
            onContinue -> if (dx < 0 || dy < 0) onContinue = false
            dy != 0 -> index = (index + dy).coerceIn(0, setup.methods.lastIndex)
            dx > 0 -> arrive()
        }
    }
}
