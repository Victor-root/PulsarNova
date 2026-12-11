package com.supernova.launcher.ui

// An app's shortcut opened from a menu, counted beside the apps' own launches
// (the same usage store, under keys of their own) for the drawer's row of the
// shortcuts used most.
data class ShortcutRef(val packageName: String, val shortcutId: String, val userSerial: Long)

object ShortcutUsage {
    private const val PREFIX = "shortcut/"

    fun key(shortcut: ShortcutRef): String =
        "$PREFIX${shortcut.userSerial}/${shortcut.packageName}/${shortcut.shortcutId}"

    private fun parse(key: String): ShortcutRef? {
        val parts = key.removePrefix(PREFIX).split('/', limit = PARTS)
        val serial = parts[0].toLongOrNull()
        return if (serial != null && parts.size == PARTS) ShortcutRef(parts[1], parts[2], serial) else null
    }

    // The most opened first; of those opened as often, the most recent.
    fun mostUsed(counts: Map<String, Int>, recent: List<String>): List<ShortcutRef> {
        val rank = recent.withIndex().associate { (index, key) -> key to index }
        return counts.keys.filter { it.startsWith(PREFIX) }
            .sortedWith(compareByDescending<String> { counts.getValue(it) }.thenBy { rank[it] ?: Int.MAX_VALUE })
            .mapNotNull(::parse)
    }

    private const val PARTS = 3
}
