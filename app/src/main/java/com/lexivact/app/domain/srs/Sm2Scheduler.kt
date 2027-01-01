package com.lexivact.app.domain.srs

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class SrsGrade {
    AGAIN,
    HARD,
    GOOD,
    EASY
}

data class SrsCardState(
    val vocabId: String,
    val easeFactor: Double = 2.5,
    val intervalDays: Int = 0,
    val repetitions: Int = 0,
    val lapses: Int = 0,
    val dueEpochDay: Long = 0L
)

data class DailyVocabPlan(
    val reviewCards: List<SrsCardState>,
    val newVocabIds: List<String>,
    val deferredOverdueCount: Int,
    val totalDueCount: Int = reviewCards.size + deferredOverdueCount,
    val effectiveNewCap: Int = newVocabIds.size
) {
    val totalSessionCount: Int
        get() = reviewCards.size + newVocabIds.size
}

/**
 * Pure Kotlin SM-2+ spaced repetition scheduler with anti-burnout daily backlog smoothing.
 */
object Sm2Scheduler {

    private const val MIN_EASE_FACTOR = 1.3
    private const val BACKLOG_THROTTLE_THRESHOLD = 80
    private const val SEVERE_BACKLOG_NEW_CAP = 5

    fun nextState(current: SrsCardState, grade: SrsGrade, todayEpochDay: Long): SrsCardState {
        val baseEase = current.easeFactor.coerceAtLeast(MIN_EASE_FACTOR)

        return when (grade) {
            SrsGrade.AGAIN -> {
                val nextEase = (baseEase - 0.2).coerceAtLeast(MIN_EASE_FACTOR)
                current.copy(
                    easeFactor = nextEase,
                    intervalDays = 1,
                    repetitions = 0,
                    lapses = current.lapses + 1,
                    dueEpochDay = todayEpochDay + 1L
                )
            }

            SrsGrade.HARD -> {
                val nextEase = (baseEase - 0.15).coerceAtLeast(MIN_EASE_FACTOR)
                val nextInterval = if (current.repetitions == 0) {
                    1
                } else {
                    max(current.intervalDays + 1, (current.intervalDays * 1.2).roundToInt())
                }
                current.copy(
                    easeFactor = nextEase,
                    intervalDays = nextInterval,
                    repetitions = current.repetitions + 1,
                    dueEpochDay = todayEpochDay + nextInterval.toLong()
                )
            }

            SrsGrade.GOOD -> {
                val nextInterval = when (current.repetitions) {
                    0 -> 1
                    1 -> 6
                    else -> max(
                        current.intervalDays + 1,
                        (current.intervalDays.coerceAtLeast(1) * baseEase).roundToInt()
                    )
                }
                current.copy(
                    easeFactor = baseEase,
                    intervalDays = nextInterval,
                    repetitions = current.repetitions + 1,
                    dueEpochDay = todayEpochDay + nextInterval.toLong()
                )
            }

            SrsGrade.EASY -> {
                val nextEase = (baseEase + 0.15).coerceAtLeast(MIN_EASE_FACTOR)
                val nextInterval = when (current.repetitions) {
                    0 -> 4
                    1 -> 8
                    else -> max(
                        current.intervalDays + 2,
                        (current.intervalDays.coerceAtLeast(1) * nextEase * 1.3).roundToInt()
                    )
                }
                current.copy(
                    easeFactor = nextEase,
                    intervalDays = nextInterval,
                    repetitions = current.repetitions + 1,
                    dueEpochDay = todayEpochDay + nextInterval.toLong()
                )
            }
        }
    }

    fun buildDailyQueue(
        dueCards: List<SrsCardState>,
        newVocabIds: List<String>,
        todayEpochDay: Long,
        newCap: Int = 17,
        reviewCap: Int = 40
    ): DailyVocabPlan {
        val safeNewCap = newCap.coerceAtLeast(0)
        val safeReviewCap = reviewCap.coerceAtLeast(0)

        val eligibleDue = dueCards
            .filter { it.dueEpochDay <= todayEpochDay }
            .sortedWith(
                compareBy<SrsCardState> { it.dueEpochDay }
                    .thenByDescending { it.lapses }
                    .thenBy { it.easeFactor }
                    .thenBy { it.vocabId }
            )

        val scheduledReviews = eligibleDue.take(safeReviewCap)
        val deferredOverdueCount = (eligibleDue.size - scheduledReviews.size).coerceAtLeast(0)
        val effectiveNewCap = computeThrottledNewCap(
            dueCount = eligibleDue.size,
            safeNewCap = safeNewCap,
            safeReviewCap = safeReviewCap
        )

        val existingVocabIds = dueCards.mapTo(HashSet()) { it.vocabId }
        val scheduledNewIds = newVocabIds
            .asSequence()
            .filter { it !in existingVocabIds }
            .distinct()
            .take(effectiveNewCap)
            .toList()

        return DailyVocabPlan(
            reviewCards = scheduledReviews,
            newVocabIds = scheduledNewIds,
            deferredOverdueCount = deferredOverdueCount,
            totalDueCount = eligibleDue.size,
            effectiveNewCap = effectiveNewCap
        )
    }

    private fun computeThrottledNewCap(
        dueCount: Int,
        safeNewCap: Int,
        safeReviewCap: Int
    ): Int {
        if (safeNewCap == 0) return 0
        if (dueCount <= safeReviewCap) return safeNewCap

        val heavyFloor = min(safeNewCap, SEVERE_BACKLOG_NEW_CAP)
        if (dueCount > BACKLOG_THROTTLE_THRESHOLD) return heavyFloor

        val throttleSpan = (BACKLOG_THROTTLE_THRESHOLD - safeReviewCap).coerceAtLeast(1)
        val progress = (dueCount - safeReviewCap).toDouble() / throttleSpan.toDouble()
        val interpolated = safeNewCap - ((safeNewCap - heavyFloor) * progress).roundToInt()
        return interpolated.coerceIn(heavyFloor, safeNewCap)
    }
}
