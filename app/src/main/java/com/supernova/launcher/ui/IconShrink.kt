package com.supernova.launcher.ui

import android.graphics.RectF
import android.view.View
import com.supernova.launcher.data.AppCatalog
import com.supernova.launcher.data.IconShape
import com.supernova.launcher.data.LauncherPrefs
import kotlin.math.roundToInt

// How far an icon is drawn inside its box, by its shape (CellGeometry).
internal object IconShrink {

    // The shrink, by the shape it was worked out for.
    private var shrink: Pair<String, Float>? = null
    private var roundShrink: Float? = null

    // The icon drawn inside its box: inset by the shrink.
    fun insetIcon(icon: View, prefs: LauncherPrefs, catalog: AppCatalog) {
        val side = icon.layoutParams?.width?.takeIf { it > 0 } ?: return
        val inset = (side * (1f - of(prefs, catalog)) / 2f).roundToInt()
        if (icon.paddingLeft != inset || icon.paddingTop != inset) icon.setPadding(inset, inset, inset, inset)
    }

    // The icon drawn in a box, on screen.
    fun drawnIn(box: RectF, prefs: LauncherPrefs, catalog: AppCatalog): RectF {
        val inset = box.width() * (1f - of(prefs, catalog)) / 2f
        return RectF(box).apply { inset(inset, inset) }
    }

    // An app's size in a folder's preview, against the round one its places
    // are measured with: shapes are shrunk there too.
    fun inPreview(prefs: LauncherPrefs, catalog: AppCatalog): Float {
        val round = roundShrink ?: catalog.adaptiveShrink(IconShape.CIRCLE).also { roundShrink = it }
        return of(prefs, catalog) / round
    }

    private fun of(prefs: LauncherPrefs, catalog: AppCatalog): Float {
        val key = "${prefs.iconShape}|${prefs.iconShapeCustom}"
        shrink?.let { (shape, value) -> if (shape == key) return value }
        return catalog.adaptiveShrink().also { shrink = key to it }
    }
}
