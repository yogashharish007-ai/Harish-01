package com.memorypuzzle.autosolver.vision

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.memorypuzzle.autosolver.model.CardFingerprint
import com.memorypuzzle.autosolver.model.SimilarityScore
import kotlin.math.sqrt

/**
 * Pure Kotlin offline computer vision feature extractor.
 * Requires zero ML cloud APIs, zero network access, and zero native OpenCV bloat.
 */
object ImageHasher {

    private const val MARGIN_RATIO = 0.14f

    fun extractFingerprint(frame: Bitmap, bounds: Rect): CardFingerprint {
        val marginX = (bounds.width() * MARGIN_RATIO).toInt()
        val marginY = (bounds.height() * MARGIN_RATIO).toInt()

        val cropLeft = (bounds.left + marginX).coerceIn(0, frame.width - 2)
        val cropTop = (bounds.top + marginY).coerceIn(0, frame.height - 2)
        val cropWidth = (bounds.width() - marginX * 2).coerceIn(8, frame.width - cropLeft)
        val cropHeight = (bounds.height() - marginY * 2).coerceIn(8, frame.height - cropTop)

        val roi = Bitmap.createBitmap(frame, cropLeft, cropTop, cropWidth, cropHeight)

        // 1) 9x8 downscale for 64-bit difference hash (dHash)
        val scaled9x8 = Bitmap.createScaledBitmap(roi, 9, 8, true)
        var dHash = 0L
        var bitIndex = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val leftLuma = luma(scaled9x8.getPixel(x, y))
                val rightLuma = luma(scaled9x8.getPixel(x + 1, y))
                if (leftLuma >= rightLuma) {
                    dHash = dHash or (1L shl bitIndex)
                }
                bitIndex++
            }
        }

        // 2) 8x8 downscale for 64-bit average hash (aHash), RGB means & std dev
        val scaled8x8 = Bitmap.createScaledBitmap(roi, 8, 8, true)
        val lumas = FloatArray(64)
        var sumR = 0f
        var sumG = 0f
        var sumB = 0f
        var sumL = 0f
        var i = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val px = scaled8x8.getPixel(x, y)
                val r = Color.red(px) / 255f
                val g = Color.green(px) / 255f
                val b = Color.blue(px) / 255f
                val l = 0.299f * r + 0.587f * g + 0.114f * b
                lumas[i++] = l
                sumR += r
                sumG += g
                sumB += b
                sumL += l
            }
        }

        val meanL = sumL / 64f
        var aHash = 0L
        var varianceSum = 0f
        for (idx in 0 until 64) {
            if (lumas[idx] >= meanL) {
                aHash = aHash or (1L shl idx)
            }
            val diff = lumas[idx] - meanL
            varianceSum += diff * diff
        }

        if (scaled9x8 !== roi) scaled9x8.recycle()
        if (scaled8x8 !== roi) scaled8x8.recycle()
        if (roi !== frame) roi.recycle()

        return CardFingerprint(
            dHash = dHash,
            aHash = aHash,
            meanR = sumR / 64f,
            meanG = sumG / 64f,
            meanB = sumB / 64f,
            lumaStdDev = sqrt(varianceSum / 64f)
        )
    }

    fun compare(a: CardFingerprint, b: CardFingerprint): SimilarityScore {
        val dDist = java.lang.Long.bitCount(a.dHash xor b.dHash)
        val aDist = java.lang.Long.bitCount(a.aHash xor b.aHash)

        val dr = a.meanR - b.meanR
        val dg = a.meanG - b.meanG
        val db = a.meanB - b.meanB
        val colorDist = sqrt(dr * dr + dg * dg + db * db) / sqrt(3f)

        val dScore = 1f - (dDist / 64f)
        val aScore = 1f - (aDist / 64f)
        val cScore = 1f - (colorDist * 2.2f).coerceIn(0f, 1f)
        val combined = (dScore * 0.45f + aScore * 0.35f + cScore * 0.20f).coerceIn(0f, 1f)

        val isMatch = dDist <= 8 && aDist <= 8 && colorDist <= 0.08f && combined >= 0.88f
        return SimilarityScore(
            dHashDistance = dDist,
            aHashDistance = aDist,
            colorDistance = colorDist,
            combined = combined,
            isMatch = isMatch
        )
    }

    private fun luma(pixel: Int): Float {
        return 0.299f * Color.red(pixel) + 0.587f * Color.green(pixel) + 0.114f * Color.blue(pixel)
    }
}
