package com.supernova.launcher.tv

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import kotlin.math.ceil
import kotlin.math.roundToInt

// The blurred shape of a card, white, at a quarter of its size: a blur this
// wide has no finer detail. [margin] is how far it spreads past the card.
internal class TvHalo private constructor(val image: ImageBitmap, val margin: Int) {

    companion object {
        private const val SHRINK = 4
        // Past twice its radius, a blur has nothing left to show.
        private const val SPREAD = 2
        private const val KEPT = 8
        private val kept = LruCache<Triple<Int, Int, Int>, TvHalo>(KEPT)

        fun of(size: Size, corner: Float, blur: Float): TvHalo {
            val key = Triple(size.width.roundToInt(), size.height.roundToInt(), blur.roundToInt())
            return kept[key] ?: make(key.first, key.second, corner, blur).also { kept.put(key, it) }
        }

        private fun make(width: Int, height: Int, corner: Float, blur: Float): TvHalo {
            val margin = ceil(blur * SPREAD / SHRINK).toInt() * SHRINK
            val image = createBitmap(small(width + 2 * margin), small(height + 2 * margin))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
            }
            val edge = margin.toFloat()
            Canvas(image).apply {
                scale(image.width / (width + 2 * edge), image.height / (height + 2 * edge))
                drawRoundRect(RectF(edge, edge, edge + width, edge + height), corner, corner, paint)
            }
            return TvHalo(image.asImageBitmap(), margin)
        }

        private fun small(px: Int) = (px + SHRINK - 1) / SHRINK
    }
}
