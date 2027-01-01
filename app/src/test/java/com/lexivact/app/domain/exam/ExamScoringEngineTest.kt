package com.lexivact.app.domain.exam

import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamScoringEngineTest {

    private fun buildVact30Responses(
        wordChoiceCorrect: Int = 5,
        errorIdCorrect: Int = 5,
        closestMeaningCorrect: Int = 5,
        readingCorrect: Int = 15
    ): List<MockQuestionResponse> {
        val list = mutableListOf<MockQuestionResponse>()
        repeat(5) { idx ->
            list += MockQuestionResponse("wc_$idx", QuestionType.VACT_WORD_CHOICE, idx < wordChoiceCorrect, 30)
        }
        repeat(5) { idx ->
            list += MockQuestionResponse("ei_$idx", QuestionType.VACT_ERROR_ID, idx < errorIdCorrect, 40)
        }
        repeat(5) { idx ->
            list += MockQuestionResponse("cm_$idx", QuestionType.VACT_CLOSEST_MEANING, idx < closestMeaningCorrect, 50)
        }
        repeat(15) { idx ->
            list += MockQuestionResponse("rd_$idx", QuestionType.VACT_READING, idx < readingCorrect, 90)
        }
        return list
    }

    @Test
    fun scoreMock_vact30_computesRawWeightedScoreSectionAccuracyAndAvgSeconds() {
        val perfect = ExamScoringEngine.scoreMock(
            phase = ExamPhase.VACT,
            responses = buildVact30Responses()
        )
        assertEquals(ExamPhase.VACT, perfect.phase)
        assertEquals(30, perfect.rawCorrect)
        assertEquals(30, perfect.totalQuestions)
        assertEquals(300.0, perfect.scaledScore, 0.01)
        assertEquals(300.0, perfect.maxScaledScore, 0.01)
        assertEquals(5 to 5, perfect.sectionAccuracy[QuestionType.VACT_WORD_CHOICE])
        assertEquals(15 to 15, perfect.sectionAccuracy[QuestionType.VACT_READING])
        assertEquals(30, perfect.avgSecondsByType[QuestionType.VACT_WORD_CHOICE])
        assertEquals(90, perfect.avgSecondsByType[QuestionType.VACT_READING])

        val zero = ExamScoringEngine.scoreMock(
            phase = ExamPhase.VACT,
            responses = buildVact30Responses(0, 0, 0, 0)
        )
        assertEquals(0, zero.rawCorrect)
        assertEquals(0.0, zero.scaledScore, 0.01)

        // Equal raw correct (5/30): reading/closest-meaning yields higher /300 estimate than simple word-choice
        val onlyWordChoice = ExamScoringEngine.scoreMock(
            phase = ExamPhase.VACT,
            responses = buildVact30Responses(wordChoiceCorrect = 5, errorIdCorrect = 0, closestMeaningCorrect = 0, readingCorrect = 0)
        )
        val onlyReading = ExamScoringEngine.scoreMock(
            phase = ExamPhase.VACT,
            responses = buildVact30Responses(wordChoiceCorrect = 0, errorIdCorrect = 0, closestMeaningCorrect = 0, readingCorrect = 5)
        )
        val onlyClosest = ExamScoringEngine.scoreMock(
            phase = ExamPhase.VACT,
            responses = buildVact30Responses(wordChoiceCorrect = 0, errorIdCorrect = 0, closestMeaningCorrect = 5, readingCorrect = 0)
        )
        assertEquals(5, onlyWordChoice.rawCorrect)
        assertEquals(5, onlyReading.rawCorrect)
        assertTrue(onlyReading.scaledScore > onlyWordChoice.scaledScore)
        assertTrue(onlyClosest.scaledScore > onlyWordChoice.scaledScore)
        assertTrue(onlyReading.scaledScore in 0.0..300.0)
    }

    @Test
    fun scoreMock_thptqg40_computesQuarterPointPerQuestionOutOf10() {
        val responses = mutableListOf<MockQuestionResponse>()
        // 6 ad + 6 leaflet + 5 ordering + 5 clause insert + 18 reading = 40 questions; 35 correct -> 8.75/10
        repeat(6) { idx -> responses += MockQuestionResponse("ad_$idx", QuestionType.THPT_AD_CLOZE, true, 40) }
        repeat(6) { idx -> responses += MockQuestionResponse("lf_$idx", QuestionType.THPT_LEAFLET_CLOZE, true, 45) }
        repeat(5) { idx -> responses += MockQuestionResponse("or_$idx", QuestionType.THPT_ORDERING, idx < 4, 60) }
        repeat(5) { idx -> responses += MockQuestionResponse("ci_$idx", QuestionType.THPT_CLAUSE_INSERT, idx < 4, 70) }
        repeat(18) { idx -> responses += MockQuestionResponse("tr_$idx", QuestionType.THPT_READING, idx < 15, 85) }

        val report = ExamScoringEngine.scoreMock(ExamPhase.THPTQG, responses)

        assertEquals(ExamPhase.THPTQG, report.phase)
        assertEquals(35, report.rawCorrect)
        assertEquals(40, report.totalQuestions)
        assertEquals(8.75, report.scaledScore, 0.001)
        assertEquals(10.0, report.maxScaledScore, 0.001)
        assertEquals(6 to 6, report.sectionAccuracy[QuestionType.THPT_AD_CLOZE])
        assertEquals(4 to 5, report.sectionAccuracy[QuestionType.THPT_ORDERING])
        assertEquals(15 to 18, report.sectionAccuracy[QuestionType.THPT_READING])
        assertEquals(60, report.avgSecondsByType[QuestionType.THPT_ORDERING])
    }

    @Test
    fun scoreMock_emptyResponses_returnsZeroSafely() {
        val vactEmpty = ExamScoringEngine.scoreMock(ExamPhase.VACT, emptyList())
        assertEquals(0, vactEmpty.rawCorrect)
        assertEquals(0, vactEmpty.totalQuestions)
        assertEquals(0.0, vactEmpty.scaledScore, 0.001)
        assertEquals(300.0, vactEmpty.maxScaledScore, 0.001)

        val thptEmpty = ExamScoringEngine.scoreMock(ExamPhase.THPTQG, emptyList())
        assertEquals(0.0, thptEmpty.scaledScore, 0.001)
        assertEquals(10.0, thptEmpty.maxScaledScore, 0.001)
    }

    @Test
    fun predictVactScore_isBoundedAndReflectsMockHistoryDrillsAndVocabMastery() {
        val initialOnly = ExamScoringEngine.predictVactScore(
            diagnosticBaseline = 17,
            recentMockRaws = emptyList(),
            recentDrillAccuracy = 0f,
            masteredVocabCount = 0
        )
        assertEquals(17, initialOnly)

        val improving = ExamScoringEngine.predictVactScore(
            diagnosticBaseline = 15,
            recentMockRaws = listOf(18, 22, 25),
            recentDrillAccuracy = 0.85f,
            masteredVocabCount = 1200
        )
        assertTrue("Expected predicted score in 22..27, got $improving", improving in 22..27)

        val weakerVocab = ExamScoringEngine.predictVactScore(
            diagnosticBaseline = 15,
            recentMockRaws = listOf(18, 22, 25),
            recentDrillAccuracy = 0.85f,
            masteredVocabCount = 150
        )
        assertTrue("More mastered vocab should predict >= score", improving > weakerVocab)

        val upperClamped = ExamScoringEngine.predictVactScore(
            diagnosticBaseline = 35,
            recentMockRaws = listOf(35, 34),
            recentDrillAccuracy = 1.5f,
            masteredVocabCount = 5000
        )
        assertEquals(30, upperClamped)

        val lowerClamped = ExamScoringEngine.predictVactScore(
            diagnosticBaseline = -5,
            recentMockRaws = listOf(-2),
            recentDrillAccuracy = -0.2f,
            masteredVocabCount = -10
        )
        assertEquals(0, lowerClamped)
    }

    @Test
    fun predictVactScore_missingDrillHistoryOrEarlyLowVocab_doesNotDragDownScore() {
        val afterDiagnosticLowVocab = ExamScoringEngine.predictVactScore(
            diagnosticBaseline = 20,
            recentMockRaws = emptyList(),
            recentDrillAccuracy = 0f,
            masteredVocabCount = 10
        )
        assertTrue(
            "Early low vocab & no drills should not drag down baseline 20, got $afterDiagnosticLowVocab",
            afterDiagnosticLowVocab >= 20
        )

        val afterMockNoDrills = ExamScoringEngine.predictVactScore(
            diagnosticBaseline = null,
            recentMockRaws = listOf(22),
            recentDrillAccuracy = 0f,
            masteredVocabCount = 0
        )
        assertEquals(22, afterMockNoDrills)

        val at0 = ExamScoringEngine.predictVactScore(20, emptyList(), 0f, 0)
        val at750 = ExamScoringEngine.predictVactScore(20, emptyList(), 0f, 750)
        val at1500 = ExamScoringEngine.predictVactScore(20, emptyList(), 0f, 1500)
        assertTrue("Expected monotonic non-decreasing vocab lift: $at0 <= $at750 <= $at1500", at0 <= at750 && at750 <= at1500)
        assertTrue("All predicted scores must remain in 0..30", at0 in 0..30 && at750 in 0..30 && at1500 in 0..30)
    }
}
