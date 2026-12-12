package com.supernova.launcher.tv

import android.content.Context
import com.supernova.launcher.R
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The root way to become the TV's home: on a rooted TV, `su` runs the role
// and pause commands, once the root manager lets PulsarNova in.
internal object TvRoot {

    private const val ALLOW_WAIT_S = 60L
    private const val COMMAND_WAIT_S = 20L
    private const val STEPS = 2

    // Runs [commands] one after the other; [reached] hears each step done (1:
    // root lets us in, 2: the commands ran). Returns what went wrong, or null.
    suspend fun run(context: Context, commands: List<List<String>>, reached: (Int) -> Unit): String? =
        withContext(Dispatchers.IO) {
            val asked = exec("id -u", ALLOW_WAIT_S)
            when {
                asked == null -> context.getString(R.string.tv_root_unavailable)
                asked.exit != 0 -> context.getString(R.string.tv_root_refused)
                else -> {
                    reached(1)
                    val failure = commands.firstNotNullOfOrNull { command ->
                        val result = exec(command.joinToString(" ") { quote(it) }, COMMAND_WAIT_S)
                        if (result != null && result.exit == 0) null else result?.output.orEmpty()
                    }
                    if (failure == null) {
                        reached(STEPS)
                        null
                    } else {
                        context.getString(R.string.tv_setup_failed, failure.ifEmpty { "su" })
                    }
                }
            }
        }

    private class Result(val exit: Int, val output: String)

    // [command] run by `su`; null when there is no `su` to run.
    private fun exec(command: String, waitSeconds: Long): Result? = try {
        val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText().trim()
        if (process.waitFor(waitSeconds, TimeUnit.SECONDS)) {
            Result(process.exitValue(), output)
        } else {
            process.destroy()
            Result(-1, "")
        }
    } catch (ignored: IOException) {
        null
    }

    private fun quote(argument: String) = "'" + argument.replace("'", "'\\''") + "'"
}
