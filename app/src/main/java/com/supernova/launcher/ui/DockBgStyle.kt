package com.supernova.launcher.ui

import com.supernova.launcher.data.SettingEnumSerializer

@kotlinx.serialization.Serializable(with = DockBgStyle.Names::class)
// Whether the dock has a background; its corners are dockBgCorners.
enum class DockBgStyle {
    NONE,
    ON;

    // Its name in the store and in a backup, read back leniently.
    // Pill, Rounded and Square were told apart by the corner radius the
    // dock then had, now a setting of its own.
    object Names : SettingEnumSerializer<DockBgStyle>(
        "DockBgStyle", entries, NONE,
        aliases = mapOf("PILL" to ON, "ROUNDED" to ON, "SQUARE" to ON)
    )

    companion object {
        fun fromName(name: String): DockBgStyle = Names.parse(name)
    }
}
