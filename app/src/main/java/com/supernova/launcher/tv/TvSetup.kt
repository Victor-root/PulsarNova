package com.supernova.launcher.tv

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supernova.launcher.HomeRole
import com.supernova.launcher.R

// Becoming the TV's home. Android TV has no screen to pick another home, and
// a home the system ships with a higher priority (the TV's own launcher)
// keeps the Home key even when the role is given away: it has to be paused
// too. Both take shell commands, run through one of these ways.
internal class TvSetup(private val context: Context, private val store: TvStore) {

    enum class Method(
        @param:StringRes val title: Int,
        @param:StringRes val note: Int,
        val steps: List<Int>
    ) {
        // The window Android shows by itself on the TVs that have one (a
        // home picker as on a phone): nothing else is needed there.
        SYSTEM(
            R.string.tv_method_system, R.string.tv_method_system_note,
            listOf(R.string.tv_step_system)
        ),
        SHIZUKU(
            R.string.tv_method_shizuku, R.string.tv_method_shizuku_note,
            listOf(R.string.tv_step_shizuku_start, R.string.tv_step_shizuku_allow, R.string.tv_step_role)
        ),
        ROOT(
            R.string.tv_method_root, R.string.tv_method_root_note,
            listOf(R.string.tv_step_root_allow, R.string.tv_step_role)
        ),
        COMPUTER(
            R.string.tv_method_computer, R.string.tv_method_computer_note,
            listOf(R.string.tv_step_debugging, R.string.tv_step_connect_computer, R.string.tv_step_command)
        )
    }

    // A home app the system ships, by package and name.
    @Immutable
    data class Home(val packageName: String, val label: String)

    var held by mutableStateOf(false)
        private set
    // The way that made this the home. Null when it is not, or when that was
    // before a note was kept of it.
    val used: Method? get() = if (held) Method.entries.find { it.name == store.homeMethod } else null
    // The one last tried here, until it fails.
    var tried: Method? = null
    // The ways this TV offers: the system's own window only where it has one.
    val methods: List<Method> = Method.entries.filter { it != Method.SYSTEM || systemAsk() != null }
    // The system homes that would keep the Home key from us, and the ones
    // already paused for us.
    var overriding by mutableStateOf(emptyList<Home>())
        private set
    var paused by mutableStateOf(emptyList<Home>())
        private set
    var busy by mutableStateOf(false)
        private set
    private var progress by mutableStateOf(emptyMap<Method, Int>())
    var error by mutableStateOf<String?>(null)
        private set
    var errorMethod by mutableStateOf<Method?>(null)
        private set

    init {
        refresh()
    }

    // [shown]: the way whose steps are on screen, if any.
    fun refresh(shown: Method? = null) {
        held = HomeRole.defaultHomePackage(context) == context.packageName
        val noted = noted(held, store.homeMethod, tried ?: shown.takeIf { it == Method.COMPUTER }, methods)
        if (noted != store.homeMethod) store.homeMethod = noted
        val pm = context.packageManager
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        overriding = pm.queryIntentActivities(home, 0)
            .filter { it.priority > 0 && it.activityInfo.packageName != context.packageName }
            .map { Home(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.packageName }
        paused = pm.queryIntentActivities(home, PackageManager.MATCH_DISABLED_COMPONENTS)
            .filter {
                val pkg = it.activityInfo.packageName
                pkg != context.packageName && runCatching {
                    pm.getApplicationEnabledSetting(pkg) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
                }.getOrDefault(false)
            }
            .map { Home(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.packageName }
    }

    // The system's request to become the home, null on a TV with no screen
    // for it.
    fun systemAsk(): Intent? =
        HomeRole.requestIntent(context)?.takeIf { it.resolveActivity(context.packageManager) != null }

    fun stepsDone(method: Method): Int = if (method == used) method.steps.size else progress[method] ?: 0

    // Android's window was closed, whatever was chosen there.
    fun asked() {
        refresh()
        tried = null
    }

    fun reached(method: Method, steps: Int) {
        progress = progress + (method to steps)
    }

    fun fail(method: Method, message: String) {
        error = message
        errorMethod = method
        tried = null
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

    // The role, then a pause for each system home in the way.
    fun takeOver(): List<List<String>> =
        listOf(listOf("cmd", "role", "add-role-holder", "android.app.role.HOME", context.packageName)) +
            overriding.map { listOf("pm", "disable-user", "--user", "0", it.packageName) }

    fun giveBack(): List<List<String>> = paused.map { listOf("pm", "enable", it.packageName) }

    companion object {
        private const val NOT_HOME = ""

        // What to note of how this became the home, given the [note] so far.
        // Made so from outside, it was with Android's window where the TV has
        // one, and from a computer elsewhere.
        fun noted(held: Boolean, note: String?, tried: Method?, methods: List<Method>): String? = when {
            !held -> NOT_HOME
            note != NOT_HOME -> note
            else -> (tried ?: if (Method.SYSTEM in methods) Method.SYSTEM else Method.COMPUTER).name
        }
    }
}
