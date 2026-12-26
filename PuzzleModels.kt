package com.memorypuzzle.autosolver.model

import android.graphics.Rect

data class GridConfig(
    val cols: Int = 4,
    val rows: Int = 4,
    val topRatio: Float = 0.18f,
    val bottomRatio: Float = 0.86f,
    val horizontalMarginRatio: Float = 0.05f,
    val gapPx: Int = 18,
    val tapDelayMs: Long = 450L,
    val flipWaitMs: Long = 380L,
    val mismatchWaitMs: Long = 700L
) {
    val totalSlots: Int get() = cols * rows
    val totalPairs: Int get() = totalSlots / 2
}

data class CardSlot(
    val index: Int,
    val row: Int,
    val col: Int,
    val bounds: Rect
) {
    val centerX: Float get() = bounds.exactCenterX()
    val centerY: Float get() = bounds.exactCenterY()
}

data class CardFingerprint(
    val dHash: Long,
    val aHash: Long,
    val meanR: Float,
    val meanG: Float,
    val meanB: Float,
    val lumaStdDev: Float
) {
    fun dHashHex(): String = java.lang.Long.toUnsignedString(dHash, 16)
        .padStart(16, '0')
        .uppercase()
}

data class SimilarityScore(
    val dHashDistance: Int,
    val aHashDistance: Int,
    val colorDistance: Float,
    val combined: Float,
    val isMatch: Boolean
)

data class MemorizedCard(
    val slotIndex: Int,
    val fingerprint: CardFingerprint,
    var matched: Boolean = false
)

enum class LogCategory {
    SYSTEM, VISION, MEMORY, TAP, MATCH
}

data class LogEntry(
    val timestamp: String,
    val category: LogCategory,
    val message: String
)

data class SolverSnapshot(
    val isRunning: Boolean = false,
    val pairsCompleted: Int = 0,
    val totalPairs: Int = 8,
    val memorizedCount: Int = 0,
    val tapsExecuted: Int = 0,
    val statusText: String = "Idle"
) {
    val progressPercent: Int
        get() = if (totalPairs <= 0) 0 else ((pairsCompleted * 100f) / totalPairs).toInt().coerceIn(0, 100)
}
