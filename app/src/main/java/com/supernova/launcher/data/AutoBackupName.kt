package com.supernova.launcher.data

import java.io.File

// An automatic backup's file name: when it was taken, then what tells two of
// the same moment apart.
object AutoBackupName {
    private val PATTERN = Regex("layout-(\\d+)(?:-[0-9a-f-]+)?\\.json")

    fun matches(file: File): Boolean = PATTERN.matches(file.name)

    fun time(file: File): Long? = PATTERN.matchEntire(file.name)?.groupValues?.get(1)?.toLongOrNull()
}
