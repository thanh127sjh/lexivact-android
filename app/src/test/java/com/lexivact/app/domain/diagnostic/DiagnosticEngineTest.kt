package com.lexivact.app.domain.diagnostic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticEngineTest {

    @Test
    fun evaluate_classifiesGrammarIntoSolidRustyAndGap() {
        val modules = listOf("m1", "m2", "m3", "m4", "m5")
        val answers = listOf(
            DiagnosticAnswer("q1", "m1", DiagnosticSection.GRAMMAR, isCorrect = true, confidence = Confidence.SURE, elapsedSeconds = 25),
            DiagnosticAnswer("q2", "m2", DiagnosticSection.GRAMMAR, isCorrect = true, confidence = Confidence.UNSURE, elapsedSeconds = 20),
            DiagnosticAnswer("q3", "m3", DiagnosticSection.GRAMMAR, isCorrect = true, confidence = Confidence.SURE, elapsedSeconds = 45),
            DiagnosticAnswer("q4", "m4", DiagnosticSection.GRAMMAR, isCorrect = false, confidence = Confidence.SURE, elapsedSeconds = 15),
            DiagnosticAnswer("q5", "m5", DiagnosticSection.GRAMMAR, isCorrect = true, confidence = Confidence.SURE, elapsedSeconds = 40)
        )

        val report = DiagnosticEngine.evaluate(answers, modules)

        assertEquals(MasteryTier.SOLID, report.grammarTiers["m1"])
        assertEquals(MasteryTier.RUSTY, report.grammarTiers["m2"])
        assertEquals(MasteryTier.RUSTY, report.grammarTiers["m3"])
        assertEquals(MasteryTier.GAP, report.grammarTiers["m4"])
        assertEquals(MasteryTier.SOLID, report.grammarTiers["m5"])
    }

    @Test
    fun evaluate_ordersModulesGapFirstThenRustyThenSolid_preservingCurriculumOrder() {
        val modules = listOf("m01", "m02", "m03", "m04", "m05", "m06", "m07")
        val answers = listOf(
            DiagnosticAnswer("g1", "m01", DiagnosticSection.GRAMMAR, true, Confidence.SURE, 18),   // SOLID
            DiagnosticAnswer("g2", "m02", DiagnosticSection.GRAMMAR, true, Confidence.UNSURE, 22), // RUSTY
            DiagnosticAnswer("g3", "m03", DiagnosticSection.GRAMMAR, false, Confidence.SURE, 12),  // GAP
            DiagnosticAnswer("g4", "m04", DiagnosticSection.GRAMMAR, true, Confidence.SURE, 50),   // RUSTY
            DiagnosticAnswer("g5", "m05", DiagnosticSection.GRAMMAR, false, Confidence.UNSURE, 30),// GAP
            DiagnosticAnswer("g6", "m06", DiagnosticSection.GRAMMAR, true, Confidence.SURE, 30)    // SOLID
            // m07 omitted -> defaults to RUSTY after answered/all curriculum order check
        )

        val report = DiagnosticEngine.evaluate(answers, modules)

        assertEquals(
            listOf("m03", "m05", "m02", "m04", "m07", "m01", "m06"),
            report.orderedModuleIds
        )
    }

    @Test
    fun evaluate_assignsVocabBandsAndReadingTiersAcrossAllThresholds() {
        fun buildSectionAnswers(
            vocabCorrect: Int,
            readingCorrect: Int
        ): List<DiagnosticAnswer> {
            val vocab = (1..6).map { idx ->
                DiagnosticAnswer(
                    questionId = "v$idx",
                    moduleId = null,
                    section = DiagnosticSection.VOCAB,
                    isCorrect = idx <= vocabCorrect,
                    confidence = Confidence.SURE,
                    elapsedSeconds = 15
                )
            }
            val reading = (1..6).map { idx ->
                DiagnosticAnswer(
                    questionId = "r$idx",
                    moduleId = null,
                    section = DiagnosticSection.READING,
                    isCorrect = idx <= readingCorrect,
                    confidence = Confidence.SURE,
                    elapsedSeconds = 40
                )
            }
            return vocab + reading
        }

        val low = DiagnosticEngine.evaluate(buildSectionAnswers(vocabCorrect = 2, readingCorrect = 3), emptyList())
        assertEquals(CefrStartBand.B1_CORE, low.vocabStartBand)
        assertEquals(ReadingStartTier.WARMUP_B1, low.readingStartTier)

        val mid = DiagnosticEngine.evaluate(buildSectionAnswers(vocabCorrect = 3, readingCorrect = 4), emptyList())
        assertEquals(CefrStartBand.B1_PLUS_MIXED, mid.vocabStartBand)
        assertEquals(ReadingStartTier.STANDARD_VACT_B2, mid.readingStartTier)

        val midUpper = DiagnosticEngine.evaluate(buildSectionAnswers(vocabCorrect = 4, readingCorrect = 4), emptyList())
        assertEquals(CefrStartBand.B1_PLUS_MIXED, midUpper.vocabStartBand)

        val high = DiagnosticEngine.evaluate(buildSectionAnswers(vocabCorrect = 5, readingCorrect = 6), emptyList())
        assertEquals(CefrStartBand.B2_C1_FASTTRACK, high.vocabStartBand)
        assertEquals(ReadingStartTier.STANDARD_VACT_B2, high.readingStartTier)
    }

    @Test
    fun isModuleMastered_requiresAtLeast80PercentAccuracy() {
        assertTrue(DiagnosticEngine.isModuleMastered(drillCorrect = 10, drillTotal = 12))
        assertFalse(DiagnosticEngine.isModuleMastered(drillCorrect = 9, drillTotal = 12))
        assertTrue(DiagnosticEngine.isModuleMastered(drillCorrect = 16, drillTotal = 20))
        assertFalse(DiagnosticEngine.isModuleMastered(drillCorrect = 15, drillTotal = 20))
        assertFalse(DiagnosticEngine.isModuleMastered(drillCorrect = 0, drillTotal = 0))
    }

    @Test
    fun evaluate_estimatesBoundedBaselineAndBuilds12WeekRoadmap() {
        val modules = (1..16).map { "gm_${it.toString().padStart(2, '0')}" }
        val perfectAnswers = modules.mapIndexed { idx, modId ->
            DiagnosticAnswer("g_$idx", modId, DiagnosticSection.GRAMMAR, true, Confidence.SURE, 20)
        } + (1..6).map {
            DiagnosticAnswer("v_$it", null, DiagnosticSection.VOCAB, true, Confidence.SURE, 15)
        } + (1..6).map {
            DiagnosticAnswer("r_$it", null, DiagnosticSection.READING, true, Confidence.SURE, 35)
        }

        val perfectReport = DiagnosticEngine.evaluate(perfectAnswers, modules)
        assertEquals(30, perfectReport.estimatedBaselineOutOf30)

        val zeroAnswers = perfectAnswers.map { it.copy(isCorrect = false) }
        val zeroReport = DiagnosticEngine.evaluate(zeroAnswers, modules)
        assertEquals(0, zeroReport.estimatedBaselineOutOf30)

        val roadmap = DiagnosticEngine.buildTwelveWeekRoadmap(
            orderedModuleIds = perfectReport.orderedModuleIds,
            grammarTiers = perfectReport.grammarTiers
        )
        assertEquals(12, roadmap.size)
        assertEquals(1, roadmap.first().weekNumber)
        assertEquals(12, roadmap.last().weekNumber)
        assertEquals(modules, roadmap.take(4).flatMap { it.focusModuleIds })
        assertTrue(roadmap[3].hasFullMock)
        assertTrue(roadmap[5].hasFullMock)
        assertTrue(roadmap[7].hasFullMock)
        assertTrue((8..11).all { roadmap[it].hasFullMock })
    }
}
