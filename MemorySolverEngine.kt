package com.memorypuzzle.autosolver.solver

import android.graphics.Bitmap
import com.memorypuzzle.autosolver.model.CardSlot
import com.memorypuzzle.autosolver.model.GridConfig
import com.memorypuzzle.autosolver.model.LogCategory
import com.memorypuzzle.autosolver.model.MemorizedCard
import com.memorypuzzle.autosolver.model.SolverSnapshot
import com.memorypuzzle.autosolver.util.LogBus
import com.memorypuzzle.autosolver.vision.CardGridDetector
import com.memorypuzzle.autosolver.vision.ImageHasher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Core puzzle-solving automation loop.
 * Decoupled from Android UI so it can be driven by MainActivity or OverlayControlService.
 */
class MemorySolverEngine(
    private val captureFrame: suspend () -> Bitmap?,
    private val performTap: suspend (x: Float, y: Float) -> Boolean,
    private val isStillRunning: () -> Boolean
) {

    suspend fun solve(config: GridConfig) {
        val memory = LinkedHashMap<Int, MemorizedCard>()
        val matchedSlots = HashSet<Int>()
        var pairsCompleted = 0
        var tapsExecuted = 0

        fun publish(status: String, running: Boolean = true) {
            LogBus.updateSnapshot(
                SolverSnapshot(
                    isRunning = running,
                    pairsCompleted = pairsCompleted,
                    totalPairs = config.totalPairs,
                    memorizedCount = memory.size,
                    tapsExecuted = tapsExecuted,
                    statusText = status
                )
            )
        }

        try {
            publish("Capturing baseline frame")
            val baselineFrame = captureFrame()
                ?: error("Screen capture returned null frame. Ensure MediaProjection is granted.")

            val slots: List<CardSlot> = CardGridDetector.detectSlots(baselineFrame, config)
            baselineFrame.recycle()

            LogBus.emit(LogCategory.VISION, "Detected ${slots.size} card slots (${config.cols}x${config.rows}).")

            while (isStillRunning() && pairsCompleted < config.totalPairs) {
                // 1) Check memory map for any known unmatched pair first
                val knownPair = findKnownPair(memory, matchedSlots)
                if (knownPair != null) {
                    val (first, second) = knownPair
                    publish("Clearing memorized pair #${first.slotIndex + 1} + #${second.slotIndex + 1}")
                    LogBus.emit(
                        LogCategory.MATCH,
                        "Memorized pair found: slot #${first.slotIndex + 1} ↔ #${second.slotIndex + 1}."
                    )

                    val slotA = slots[first.slotIndex]
                    val slotB = slots[second.slotIndex]

                    if (!performTap(slotA.centerX, slotA.centerY)) break
                    tapsExecuted++
                    delay(config.tapDelayMs)

                    if (!performTap(slotB.centerX, slotB.centerY)) break
                    tapsExecuted++
                    delay(config.flipWaitMs)

                    first.matched = true
                    second.matched = true
                    matchedSlots.add(first.slotIndex)
                    matchedSlots.add(second.slotIndex)
                    pairsCompleted++
                    publish("Pair matched (${pairsCompleted}/${config.totalPairs})")
                    delay(config.tapDelayMs)
                    continue
                }

                // 2) Probe the next unrevealed, unmemorized slot
                val unknownSlots = slots.filter { !matchedSlots.contains(it.index) && !memory.containsKey(it.index) }
                if (unknownSlots.isEmpty()) {
                    LogBus.emit(LogCategory.SYSTEM, "No unknown slots remaining; clearing unmatched cache to rescan.")
                    memory.entries.removeAll { !matchedSlots.contains(it.key) }
                    delay(config.mismatchWaitMs)
                    continue
                }

                val slotA = unknownSlots.first()
                publish("Probing slot #${slotA.index + 1}")
                if (!performTap(slotA.centerX, slotA.centerY)) break
                tapsExecuted++
                LogBus.emit(LogCategory.TAP, "Tapped slot #${slotA.index + 1} (${slotA.centerX.toInt()}, ${slotA.centerY.toInt()}).")
                delay(config.flipWaitMs)

                val frameA = captureFrame() ?: break
                val fpA = ImageHasher.extractFingerprint(frameA, slotA.bounds)
                frameA.recycle()
                memory[slotA.index] = MemorizedCard(slotA.index, fpA)
                LogBus.emit(LogCategory.MEMORY, "Memorized slot #${slotA.index + 1} dHash=${fpA.dHashHex()}.")

                // 3) Check if newly revealed card already matches a memorized slot
                val matchWithExisting = memory.values.firstOrNull { candidate ->
                    candidate.slotIndex != slotA.index &&
                        !matchedSlots.contains(candidate.slotIndex) &&
                        ImageHasher.compare(candidate.fingerprint, fpA).isMatch
                }

                val slotB: CardSlot = if (matchWithExisting != null) {
                    val sim = ImageHasher.compare(matchWithExisting.fingerprint, fpA)
                    LogBus.emit(
                        LogCategory.VISION,
                        "Instant match slot #${slotA.index + 1} ↔ #${matchWithExisting.slotIndex + 1} (${(sim.combined * 100).toInt()}%)."
                    )
                    slots[matchWithExisting.slotIndex]
                } else {
                    val nextUnknown = slots.firstOrNull {
                        it.index != slotA.index &&
                            !matchedSlots.contains(it.index) &&
                            !memory.containsKey(it.index)
                    } ?: slots.firstOrNull { it.index != slotA.index && !matchedSlots.contains(it.index) }
                        ?: break
                    nextUnknown
                }

                delay(config.tapDelayMs)
                if (!performTap(slotB.centerX, slotB.centerY)) break
                tapsExecuted++
                LogBus.emit(LogCategory.TAP, "Tapped slot #${slotB.index + 1} (${slotB.centerX.toInt()}, ${slotB.centerY.toInt()}).")
                delay(config.flipWaitMs)

                val frameB = captureFrame() ?: break
                val fpB = ImageHasher.extractFingerprint(frameB, slotB.bounds)
                frameB.recycle()
                memory[slotB.index] = MemorizedCard(slotB.index, fpB)

                val simResult = ImageHasher.compare(fpA, fpB)
                if (simResult.isMatch) {
                    memory[slotA.index]?.matched = true
                    memory[slotB.index]?.matched = true
                    matchedSlots.add(slotA.index)
                    matchedSlots.add(slotB.index)
                    pairsCompleted++
                    LogBus.emit(
                        LogCategory.MATCH,
                        "Pair #${pairsCompleted} cleared: slot #${slotA.index + 1} + #${slotB.index + 1} (dHashΔ=${simResult.dHashDistance})."
                    )
                    publish("Pair matched (${pairsCompleted}/${config.totalPairs})")
                    delay(config.tapDelayMs)
                } else {
                    LogBus.emit(
                        LogCategory.MEMORY,
                        "Mismatch #${slotA.index + 1} vs #${slotB.index + 1} (score=${(simResult.combined * 100).toInt()}%); both cached."
                    )
                    publish("Waiting for cards to flip back")
                    delay(config.mismatchWaitMs)
                }
            }

            if (pairsCompleted >= config.totalPairs) {
                LogBus.emit(LogCategory.MATCH, "Puzzle solved! ${pairsCompleted}/${config.totalPairs} pairs in ${tapsExecuted} taps.")
                publish("Solved", running = false)
            } else {
                LogBus.emit(LogCategory.SYSTEM, "Solver stopped at ${pairsCompleted}/${config.totalPairs} pairs.")
                publish("Stopped", running = false)
            }
        } catch (_: CancellationException) {
            LogBus.emit(LogCategory.SYSTEM, "Automation cancelled by user.")
            publish("Stopped", running = false)
        } catch (ex: Exception) {
            LogBus.emit(LogCategory.SYSTEM, "Error: ${ex.message ?: "Unknown failure"}")
            publish("Error", running = false)
        }
    }

    private fun findKnownPair(
        memory: Map<Int, MemorizedCard>,
        matchedSlots: Set<Int>
    ): Pair<MemorizedCard, MemorizedCard>? {
        val candidates = memory.values.filter { !matchedSlots.contains(it.slotIndex) && !it.matched }
        for (i in candidates.indices) {
            for (j in i + 1 until candidates.size) {
                if (ImageHasher.compare(candidates[i].fingerprint, candidates[j].fingerprint).isMatch) {
                    return candidates[i] to candidates[j]
                }
            }
        }
        return null
    }
}
