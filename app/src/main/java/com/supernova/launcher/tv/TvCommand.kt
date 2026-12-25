package com.supernova.launcher.tv

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Shell commands to run from a computer.
internal object TvCommand {

    // One line whatever their number: pasted at once, none can be left out.
    fun typed(commands: List<List<String>>): String {
        val line = commands.joinToString(" && ") { it.joinToString(" ") }
        return "adb shell " + if (commands.size > 1) "\"$line\"" else line
    }

    // A TV shown on a computer (scrcpy) shares its clipboard with it.
    fun copy(context: Context, commands: List<List<String>>) {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("adb", typed(commands)))
    }
}

@Composable
internal fun CommandBox(commands: List<List<String>>, modifier: Modifier) {
    TvText(
        TvCommand.typed(commands),
        modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        style = TvTheme.command, maxLines = Int.MAX_VALUE
    )
}
