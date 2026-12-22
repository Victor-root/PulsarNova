package com.supernova.launcher.data.imports

import com.supernova.launcher.data.CornerCut
import com.supernova.launcher.data.CornerPath
import com.supernova.launcher.data.CustomShapeSpec
import com.supernova.launcher.data.IconShape
import com.supernova.launcher.data.LauncherPrefs

// The icon shape of a .novabackup: one of its named shapes, or the four
// corners a custom one is made of, "{SHAPE:{percent:style} x4:...}", percents
// of the whole side, top left, top right, bottom left, bottom right. Its
// default is round, whatever the phone's own shape is, and a backup that
// states none has it.
internal object NovaIconShape {

    fun applied(prefs: LauncherPrefs, nova: Map<String, String>): LauncherPrefs {
        val raw = nova["adaptive_icon_shape"] ?: DEFAULT
        if (raw.startsWith(CUSTOM_PREFIX)) {
            val found = NovaLook.CORNER.findAll(raw).map { it.groupValues }.toList()
            val corners = ORDER.mapNotNull(found::getOrNull)
            val spec = CustomShapeSpec(
                radii = corners.map { it[1].toInt() * SIDE_IN_HALVES },
                cuts = corners.map { (NovaLook.CORNER_CUTS[it[2]] ?: CornerCut.ROUND).name }
            )
            return prefs.copy(iconShape = IconShape.CUSTOM, iconShapeCustom = spec.encode())
        }
        return prefs.copy(iconShape = SHAPES[raw] ?: prefs.iconShape)
    }

    // A folder icon's own background shape, in folderIconShape's terms: its
    // default is round, whatever shape the icons have.
    fun folderPlate(raw: String): String? = when (raw) {
        DEFAULT, "CIRCLE" -> IconShape.CIRCLE.name
        "FOLDER_PLATFORM" -> IconShape.PLATFORM.name
        else -> SHAPES[raw]?.name
    }

    private const val DEFAULT = "DEFAULT"
    private val ORDER = listOf(CornerPath.TL, CornerPath.TR, CornerPath.BL, CornerPath.BR)
    private const val SIDE_IN_HALVES = 2
    private const val CUSTOM_PREFIX = "{SHAPE:"
    private val SHAPES = mapOf(
        DEFAULT to IconShape.CIRCLE,
        "SQUIRCLE" to IconShape.SQUIRCLE,
        "ROUNDED_SQUARE" to IconShape.ROUNDED_SQUARE,
        "FLOWER" to IconShape.FLOWER,
        "SQUARE" to IconShape.SQUARE,
        "TEARDROP" to IconShape.TEARDROP,
        "PEBBLE" to IconShape.PEBBLE,
        "VESSEL" to IconShape.VESSEL,
        "PENTAGON" to IconShape.PENTAGON,
        "HEXAGON" to IconShape.HEXAGON,
        "HEXAGON_90" to IconShape.HEXAGON_ROUNDED,
        "HEPTAGON" to IconShape.HEPTAGON,
        "OCTAGON" to IconShape.OCTAGON,
        "TAPERED" to IconShape.CROP
    )
}
