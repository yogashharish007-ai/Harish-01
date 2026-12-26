package com.memorypuzzle.autosolver.vision

import android.graphics.Bitmap
import android.graphics.Rect
import com.memorypuzzle.autosolver.model.CardSlot
import com.memorypuzzle.autosolver.model.GridConfig

/**
 * Offline card grid detector operating solely on captured screen Bitmaps.
 * Computes exact bounding rectangles and center tap coordinates for uniform
 * card layouts inside the configured board viewport ratios.
 */
object CardGridDetector {

    fun detectSlots(frame: Bitmap, config: GridConfig): List<CardSlot> {
        val frameW = frame.width
        val frameH = frame.height

        val boardLeft = (frameW * config.horizontalMarginRatio).toInt()
        val boardRight = (frameW * (1f - config.horizontalMarginRatio)).toInt()
        val boardTop = (frameH * config.topRatio).toInt()
        val boardBottom = (frameH * config.bottomRatio).toInt()

        val usableW = (boardRight - boardLeft) - config.gapPx * (config.cols - 1)
        val usableH = (boardBottom - boardTop) - config.gapPx * (config.rows - 1)

        val cellW = (usableW / config.cols).coerceAtLeast(24)
        val cellH = (usableH / config.rows).coerceAtLeast(24)

        val totalW = cellW * config.cols + config.gapPx * (config.cols - 1)
        val totalH = cellH * config.rows + config.gapPx * (config.rows - 1)

        val startX = boardLeft + ((boardRight - boardLeft) - totalW) / 2
        val startY = boardTop + ((boardBottom - boardTop) - totalH) / 2

        val slots = ArrayList<CardSlot>(config.totalSlots)
        var idx = 0
        for (row in 0 until config.rows) {
            for (col in 0 until config.cols) {
                val left = startX + col * (cellW + config.gapPx)
                val top = startY + row * (cellH + config.gapPx)
                val bounds = Rect(
                    left.coerceIn(0, frameW - 1),
                    top.coerceIn(0, frameH - 1),
                    (left + cellW).coerceIn(1, frameW),
                    (top + cellH).coerceIn(1, frameH)
                )
                slots.add(CardSlot(index = idx++, row = row, col = col, bounds = bounds))
            }
        }
        return slots
    }
}
