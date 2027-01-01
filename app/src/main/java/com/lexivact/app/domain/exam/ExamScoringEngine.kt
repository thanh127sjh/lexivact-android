package com.lexivact.app.domain.exam

import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.QuestionType
import kotlin.math.roundToInt

data class MockQuestionResponse(
    val questionId: String,
    val type: QuestionType,
    val isCorrect: Boolean,
    val elapsedSeconds: Int
)

data class MockScoreReport(
    val phase: ExamPhase,
    val rawCorrect: Int,
    val totalQuestions: Int,
    val scaledScore: Double,
    val maxScaledScore: Double,
    val sectionAccuracy: Map<QuestionType, Pair<Int, Int>>,
    val avgSecondsByType: Map<QuestionType, Int>
)

/**
 * Pure Kotlin scoring and V-ACT score prediction engine.
 */
object ExamScoringEngine {

    private const val TARGET_PHASE1_VOCAB = 1500.0

    fun scoreMock(
        phase: ExamPhase,
        responses: List<MockQuestionResponse>
    ): MockScoreReport {
        val rawCorrect = responses.count { it.isCorrect }
        val totalQuestions = responses.size
        val maxScaledScore = if (phase == ExamPhase.THPTQG) 10.0 else 300.0

        val grouped = responses.groupBy { it.type }
        val sectionAccuracy = grouped.mapValues { (_, items) ->
            items.count { it.isCorrect } to items.size
        }
        val avgSecondsByType = grouped.mapValues { (_, items) ->
            items.map { it.elapsedSeconds.coerceAtLeast(0) }.average().roundToInt()
        }

        val scaledScore = if (responses.isEmpty()) {
            0.0
        } else if (phase == ExamPhase.THPTQG) {
            val rawOutOf10 = (rawCorrect.toDouble() / totalQuestions.toDouble()) * 10.0
            ((rawOutOf10 * 100.0).roundToInt() / 100.0).coerceIn(0.0, 10.0)
        } else {
            val totalWeight = responses.sumOf { questionWeight(it.type) }
            val earnedWeight = responses.filter { it.isCorrect }.sumOf { questionWeight(it.type) }
            if (totalWeight <= 0.0) {
                0.0
            } else {
                val rawOutOf300 = (earnedWeight / totalWeight) * 300.0
                ((rawOutOf300 * 10.0).roundToInt() / 10.0).coerceIn(0.0, 300.0)
            }
        }

        return MockScoreReport(
            phase = phase,
            rawCorrect = rawCorrect,
            totalQuestions = totalQuestions,
            scaledScore = scaledScore,
            maxScaledScore = maxScaledScore,
            sectionAccuracy = sectionAccuracy,
            avgSecondsByType = avgSecondsByType
        )
    }

    fun predictVactScore(
        diagnosticBaseline: Int?,
        recentMockRaws: List<Int>,
        recentDrillAccuracy: Float,
        masteredVocabCount: Int
    ): Int {
        val drillEstimate = recentDrillAccuracy.coerceIn(0f, 1f) * 30.0
        val vocabEstimate = (masteredVocabCount.coerceAtLeast(0) / TARGET_PHASE1_VOCAB)
            .coerceIn(0.0, 1.0) * 30.0

        val recentMocks = recentMockRaws.takeLast(5).map { it.coerceIn(0, 30).toDouble() }
        val prediction = when {
            recentMocks.isNotEmpty() -> {
                var weightedSum = 0.0
                var weightTotal = 0.0
                recentMocks.forEachIndexed { index, score ->
                    val weight = (index + 1).toDouble()
                    weightedSum += weight * score
                    weightTotal += weight
                }
                val mockAvg = weightedSum / weightTotal
                0.60 * mockAvg + 0.25 * drillEstimate + 0.15 * vocabEstimate
            }

            diagnosticBaseline != null -> {
                val baseline = diagnosticBaseline.coerceIn(0, 30).toDouble()
                if (recentDrillAccuracy <= 0f && masteredVocabCount <= 0) {
                    baseline
                } else {
                    0.60 * baseline + 0.25 * drillEstimate + 0.15 * vocabEstimate
                }
            }

            else -> {
                0.65 * drillEstimate + 0.35 * vocabEstimate
            }
        }

        return prediction.roundToInt().coerceIn(0, 30)
    }

    private fun questionWeight(type: QuestionType): Double = when (type) {
        QuestionType.VACT_WORD_CHOICE -> 0.90
        QuestionType.VACT_ERROR_ID -> 0.95
        QuestionType.VACT_CLOSEST_MEANING -> 1.05
        QuestionType.VACT_READING -> 1.05
        QuestionType.THPT_AD_CLOZE,
        QuestionType.THPT_LEAFLET_CLOZE,
        QuestionType.THPT_ORDERING,
        QuestionType.THPT_CLAUSE_INSERT,
        QuestionType.THPT_READING -> 1.00
    }
}
