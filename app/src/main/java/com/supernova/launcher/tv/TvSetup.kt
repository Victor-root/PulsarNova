package com.supernova.launcher.tv

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supernova.launcher.HomeRole
import com.supernova.launcher.R

// Becoming the TV's home. Android TV has no screen to pick another home, so
// the role is given by a shell command, run through one of these ways.
internal class TvSetup(private val context: Context) {

    enum class Method(
        @param:StringRes val title: Int,
        @param:StringRes val note: Int,
        val steps: List<Int>,
        val recommended: Boolean = false
    ) {
        SHIZUKU(
            R.string.tv_method_shizuku, R.string.tv_method_shizuku_note,
            listOf(R.string.tv_step_shizuku_start, R.string.tv_step_shizuku_allow, R.string.tv_step_role)
        ),
        COMPUTER(
            R.string.tv_method_computer, R.string.tv_method_computer_note,
            listOf(R.string.tv_step_debugging, R.string.tv_step_connect_computer, R.string.tv_step_command)
        )
    }

    var held by mutableStateOf(HomeRole.isHeld(context))
        private set
    var busy by mutableStateOf(false)
        private set
    private var progress by mutableStateOf(emptyMap<Method, Int>())
    var error by mutableStateOf<String?>(null)
        private set
    var errorMethod by mutableStateOf<Method?>(null)
        private set

    fun refresh() {
        held = HomeRole.isHeld(context)
    }

    // Every step is done once the role is ours, whichever way gave it.
    fun stepsDone(method: Method): Int = if (held) method.steps.size else progress[method] ?: 0

    fun reached(method: Method, steps: Int) {
        progress = progress + (method to steps)
    }

    fun fail(method: Method, message: String) {
        error = message
        errorMethod = method
    }

    fun begin(): Boolean {
        if (busy) return false
        busy = true
        error = null
        errorMethod = null
        return true
    }

    fun end() {
        busy = false
        refresh()
    }

    companion object {
        fun command(pkg: String) = "adb shell cmd role add-role-holder android.app.role.HOME $pkg"
        fun shellCommand(pkg: String) = listOf("cmd", "role", "add-role-holder", "android.app.role.HOME", pkg)
    }
}
