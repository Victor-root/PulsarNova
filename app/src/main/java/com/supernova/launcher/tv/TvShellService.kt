package com.supernova.launcher.tv

import kotlin.system.exitProcess

// Shizuku's user service for the TV home: runs as the shell user, in a
// process of its own, the one command TvShizuku sends it.
class TvShellService : ITvShell.Stub() {

    override fun run(command: Array<String>): String {
        val process = ProcessBuilder(command.toList()).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        return "${process.waitFor()}\n$output"
    }

    override fun destroy() {
        exitProcess(0)
    }
}
