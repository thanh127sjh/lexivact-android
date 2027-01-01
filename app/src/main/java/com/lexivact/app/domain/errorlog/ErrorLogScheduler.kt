package com.lexivact.app.domain.errorlog

data class ErrorLogState(
    val questionId: String,
    val trapTag: String,
    val stage: Int = 0,
    val nextReviewEpochDay: Long,
    val resolved: Boolean = false
)

/**
 * Pure Kotlin 1–3–7 day spaced re-drill scheduler for the Error Notebook.
 *
 * A new mistake starts at stage 0 (due in 1 day). Three consecutive correct reviews
 * advance through stage 1 (due in 3 days), stage 2 (due in 7 days), and stage 3 (resolved).
 * Any incorrect review resets back to stage 0 (due in 1 day).
 */
object ErrorLogScheduler {

    private const val STAGE_0_DELAY_DAYS = 1L
    private const val STAGE_1_DELAY_DAYS = 3L
    private const val STAGE_2_DELAY_DAYS = 7L
    private const val RESOLVED_STAGE = 3

    fun recordMistake(
        questionId: String,
        trapTag: String,
        todayEpochDay: Long
    ): ErrorLogState = ErrorLogState(
        questionId = questionId,
        trapTag = trapTag,
        stage = 0,
        nextReviewEpochDay = todayEpochDay + STAGE_0_DELAY_DAYS,
        resolved = false
    )

    fun recordReviewResult(
        current: ErrorLogState,
        isCorrect: Boolean,
        todayEpochDay: Long
    ): ErrorLogState {
        if (!isCorrect) {
            return current.copy(
                stage = 0,
                nextReviewEpochDay = todayEpochDay + STAGE_0_DELAY_DAYS,
                resolved = false
            )
        }

        return when {
            current.stage <= 0 -> current.copy(
                stage = 1,
                nextReviewEpochDay = todayEpochDay + STAGE_1_DELAY_DAYS,
                resolved = false
            )
            current.stage == 1 -> current.copy(
                stage = 2,
                nextReviewEpochDay = todayEpochDay + STAGE_2_DELAY_DAYS,
                resolved = false
            )
            else -> current.copy(
                stage = RESOLVED_STAGE,
                nextReviewEpochDay = todayEpochDay,
                resolved = true
            )
        }
    }
}
