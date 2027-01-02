package com.lexivact.app.ui.reading

import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.domain.diagnostic.ReadingStartTier
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.ui.errorlog.ErrorNotebookTab
import com.lexivact.app.ui.errorlog.computeTopTrapTags
import com.lexivact.app.ui.errorlog.describeDueStatus
import com.lexivact.app.ui.errorlog.describeErrorStage
import com.lexivact.app.ui.errorlog.filterErrorItems
import com.lexivact.app.ui.errorlog.formatReviewOutcomeMessage
import com.lexivact.app.ui.errorlog.resolveEffectiveTrapFilter
import com.lexivact.app.ui.home.pickNextReadingPassage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingStudioHelpersTest {

    @Test
    fun tokenizeSentenceForTap_splitsWordsPunctuationAndApostrophes() {
        val sentence = "Children's health improves, mitigating\u2019s risk — don't ignore it."
        val tokens = tokenizeSentenceForTap(sentence)
        val clickableWords = tokens.filter { it.isWord }.map { it.text }

        assertEquals(
            listOf("Children's", "health", "improves", "mitigating\u2019s", "risk", "don't", "ignore", "it"),
            clickableWords
        )
        assertEquals(sentence, tokens.joinToString("") { it.text })
    }

    @Test
    fun buildReadingParagraphBlocks_mapsEvidenceSentencesAcrossParagraphs() {
        val paragraphs = listOf(
            "Cities are expanding shaded corridors. These routes mitigate summer heat.",
            "Planners pair rain gardens with permeable stone. Flash floods decline sharply."
        )
        val blocks = buildReadingParagraphBlocks(paragraphs, explicitSentences = emptyList())

        assertEquals(2, blocks.size)
        assertEquals(listOf(0, 1), blocks[0].sentences.map { it.globalIndex })
        assertEquals(listOf(2, 3), blocks[1].sentences.map { it.globalIndex })
        assertEquals(0, findParagraphIndexForEvidence(blocks, 1))
        assertEquals(1, findParagraphIndexForEvidence(blocks, 3))
        assertNull(findParagraphIndexForEvidence(blocks, 4))
        assertNull(findParagraphIndexForEvidence(blocks, -1))
        assertNull(findParagraphIndexForEvidence(blocks, null))
    }

    @Test
    fun buildReadingParagraphBlocks_handlesExplicitSentencesWithExtraWhitespace() {
        val paragraphs = listOf(
            "First sentence here.   Second   sentence here.",
            "Third sentence wraps up."
        )
        val explicit = listOf(
            "First sentence here.",
            "Second sentence here.",
            "Third sentence wraps up."
        )
        val blocks = buildReadingParagraphBlocks(paragraphs, explicit)

        assertEquals(1, findParagraphIndexForEvidence(blocks, 2))
        assertEquals(0, findParagraphIndexForEvidence(blocks, 1))
        val secondSpan = blocks[0].sentences[1]
        assertEquals("Second   sentence here.", paragraphs[0].substring(secondSpan.charRangeInParagraph))
    }

    @Test
    fun detectAbsoluteWordTraps_flagsNotTrueExceptItemsWithAbsoluteWords() {
        val alert = detectAbsoluteWordTraps(
            prompt = "Which of the following is NOT true according to the passage?",
            options = listOf(
                "Some cities plant trees.",
                "Planners always remove pavements.",
                "Only coastal towns face heat waves.",
                "Rain gardens absorb runoff."
            )
        )
        assertNotNull(alert)
        assertTrue("NOT" in alert!!.triggerKeywords)
        assertEquals(listOf("always", "only"), alert.absoluteWords)
    }

    @Test
    fun detectAbsoluteWordTraps_ignoresBoilerplateAndNonVerificationPrompts() {
        val boilerplateOnly = detectAbsoluteWordTraps(
            prompt = "All of the following are mentioned EXCEPT:",
            options = listOf("solar roofs", "shaded walkways", "rain gardens", "permeable tiles")
        )
        assertNull(boilerplateOnly)

        val vocabItem = detectAbsoluteWordTraps(
            prompt = "The word 'notable' in paragraph 1 is closest in meaning to:",
            options = listOf("only", "never", "significant", "minor")
        )
        assertNull(vocabItem)
    }

    @Test
    fun fontScalingHelpers_clampWithinRange() {
        assertEquals(14, clampReadingFontSizeSp(10))
        assertEquals(22, clampReadingFontSizeSp(28))
        assertEquals(16, fontSizeSpFromScale(1.0f))
        assertEquals(22, fontSizeSpFromScale(2.0f))
        assertEquals(14, fontSizeSpFromScale(0.5f))
    }

    @Test
    fun encodeDecodeHelpers_roundTripCleanly() {
        val map = mapOf(0 to 2, 3 to 1, 5 to 0)
        assertEquals(map, decodeIntMap(encodeIntMap(map)))
        assertEquals(emptyMap<Int, Int>(), decodeIntMap(""))

        val set = setOf("q_1", "q_2", "q_reading_3")
        assertEquals(set, decodeStringSet(encodeStringSet(set)))
        assertEquals(emptySet<String>(), decodeStringSet(""))
    }

    @Test
    fun errorNotebookHelpers_rankTopTrapsFilterAndDescribeStages() {
        val errors = listOf(
            ErrorLogEntity("q1", trapTag = "VOCAB_IN_CONTEXT", stage = 0, nextReviewEpochDay = 10, resolved = false, wrongCount = 3),
            ErrorLogEntity("q2", trapTag = "LOGIC_FLIP", stage = 1, nextReviewEpochDay = 9, resolved = false, wrongCount = 5),
            ErrorLogEntity("q3", trapTag = "WORD_FORM", stage = 2, nextReviewEpochDay = 12, resolved = false, wrongCount = 2),
            ErrorLogEntity("q4", trapTag = "VOCAB_IN_CONTEXT", stage = 0, nextReviewEpochDay = 10, resolved = false, wrongCount = 1),
            ErrorLogEntity("q5", trapTag = "COLLOCATION", stage = 3, nextReviewEpochDay = 8, resolved = true, wrongCount = 9)
        )

        // LOGIC_FLIP=5, VOCAB_IN_CONTEXT=4, WORD_FORM=2; COLLOCATION excluded (resolved)
        assertEquals(listOf("LOGIC_FLIP", "VOCAB_IN_CONTEXT", "WORD_FORM"), computeTopTrapTags(errors, limit = 3))

        val dueIds = filterErrorItems(errors, ErrorNotebookTab.DUE, selectedTrapTag = null, todayEpochDay = 10).map { it.questionId }
        assertEquals(listOf("q2", "q1", "q4"), dueIds)

        val dueVocabIds = filterErrorItems(errors, ErrorNotebookTab.DUE, selectedTrapTag = "VOCAB_IN_CONTEXT", todayEpochDay = 10).map { it.questionId }
        assertEquals(listOf("q1", "q4"), dueVocabIds)

        val resolvedIds = filterErrorItems(errors, ErrorNotebookTab.RESOLVED, selectedTrapTag = null, todayEpochDay = 10).map { it.questionId }
        assertEquals(listOf("q5"), resolvedIds)

        assertEquals("0/3 • Hẹn +1 ngày", describeErrorStage(0, false))
        assertEquals("1/3 • Hẹn +3 ngày", describeErrorStage(1, false))
        assertEquals("2/3 • Hẹn +7 ngày", describeErrorStage(2, false))
        assertEquals("3/3 • Đã khắc phục", describeErrorStage(3, true))

        assertEquals("Quá hạn 1 ngày", describeDueStatus(errors[1], todayEpochDay = 10))
        assertEquals("Đến hạn hôm nay", describeDueStatus(errors[0], todayEpochDay = 10))
        assertEquals("Còn 2 ngày", describeDueStatus(errors[2], todayEpochDay = 10))
        assertEquals("Đã khắc phục", describeDueStatus(errors[4], todayEpochDay = 10))

        // Effective trap filter clears on RESOLVED tab and when tag leaves active set
        val activeTags = setOf("LOGIC_FLIP", "VOCAB_IN_CONTEXT", "WORD_FORM")
        assertEquals("VOCAB_IN_CONTEXT", resolveEffectiveTrapFilter(ErrorNotebookTab.DUE, "VOCAB_IN_CONTEXT", activeTags))
        assertNull(resolveEffectiveTrapFilter(ErrorNotebookTab.RESOLVED, "VOCAB_IN_CONTEXT", activeTags))
        assertNull(resolveEffectiveTrapFilter(ErrorNotebookTab.ACTIVE, "COLLOCATION", activeTags))
        assertNull(resolveEffectiveTrapFilter(ErrorNotebookTab.ACTIVE, "", activeTags))

        // Outcome message avoids duplicate stage prefix
        assertEquals("Lên mức 1/3 • Hẹn +3 ngày", formatReviewOutcomeMessage(stage = 1, resolved = false, isCorrect = true))
        assertEquals("Lên mức 2/3 • Hẹn +7 ngày", formatReviewOutcomeMessage(stage = 2, resolved = false, isCorrect = true))
        assertEquals("Đã khắc phục hoàn toàn (3/3)! Câu hỏi sẽ rời khỏi hàng đợi đến hạn.", formatReviewOutcomeMessage(stage = 3, resolved = true, isCorrect = true))
        assertEquals("Quay về mức 0/3 • Hẹn ôn lại sau 1 ngày.", formatReviewOutcomeMessage(stage = 0, resolved = false, isCorrect = false))
    }

    @Test
    fun pickNextReadingPassage_honorsPhaseAndReadingStartTier() {
        val passages = listOf(
            ReadingPassageEntity(id = "v_b1", title = "A Warmup B1", phase = ExamPhase.VACT.name, cefrLevel = "B1"),
            ReadingPassageEntity(id = "v_b1p", title = "B Warmup B1+", phase = ExamPhase.VACT.name, cefrLevel = "B1+"),
            ReadingPassageEntity(id = "v_b2", title = "C Standard B2", phase = ExamPhase.VACT.name, cefrLevel = "B2"),
            ReadingPassageEntity(id = "v_b2p", title = "D Upper B2+", phase = ExamPhase.VACT.name, cefrLevel = "B2+"),
            ReadingPassageEntity(id = "v_c1", title = "E Academic C1", phase = ExamPhase.VACT.name, cefrLevel = "C1"),
            ReadingPassageEntity(id = "thpt_drill_read_01", title = "THPT Passage", phase = ExamPhase.THPTQG.name, cefrLevel = "B2")
        )

        // STANDARD_VACT_B2 prioritizes B2 -> B2+ -> C1 before B1 / B1+
        assertEquals(
            "v_b2",
            pickNextReadingPassage(passages, ExamPhase.VACT, ReadingStartTier.STANDARD_VACT_B2.name)?.id
        )
        val afterB2 = passages.map { if (it.id == "v_b2") it.copy(completed = true) else it }
        assertEquals(
            "v_b2p",
            pickNextReadingPassage(afterB2, ExamPhase.VACT, ReadingStartTier.STANDARD_VACT_B2.name)?.id
        )

        // WARMUP_B1 prioritizes B1 -> B1+ before B2 / B2+ / C1
        assertEquals(
            "v_b1",
            pickNextReadingPassage(passages, ExamPhase.VACT, ReadingStartTier.WARMUP_B1.name)?.id
        )
        val afterB1 = passages.map { if (it.id == "v_b1") it.copy(completed = true) else it }
        assertEquals(
            "v_b1p",
            pickNextReadingPassage(afterB1, ExamPhase.VACT, ReadingStartTier.WARMUP_B1.name)?.id
        )

        // Active THPTQG phase selects thpt_drill_read_01 and returns null once all THPTQG passages are done
        assertEquals(
            "thpt_drill_read_01",
            pickNextReadingPassage(passages, ExamPhase.THPTQG, ReadingStartTier.WARMUP_B1.name)?.id
        )
        val afterThptDone = passages.map { if (it.id == "thpt_drill_read_01") it.copy(completed = true) else it }
        assertNull(pickNextReadingPassage(afterThptDone, ExamPhase.THPTQG, ReadingStartTier.STANDARD_VACT_B2.name))
    }

    @Test
    fun readingTimerHelpers_classifyNormalWarningOverrunAndFormatLabel() {
        assertEquals(ReadingTimerAlertLevel.NORMAL, computeReadingTimerAlert(elapsedSeconds = 120, targetMinutes = 8))
        assertEquals(ReadingTimerAlertLevel.WARNING, computeReadingTimerAlert(elapsedSeconds = 360, targetMinutes = 8))
        assertEquals(ReadingTimerAlertLevel.WARNING, computeReadingTimerAlert(elapsedSeconds = 480, targetMinutes = 8))
        assertEquals(ReadingTimerAlertLevel.OVERRUN, computeReadingTimerAlert(elapsedSeconds = 481, targetMinutes = 8))

        assertEquals("05:30 / 8p", formatReadingTimerLabel(elapsedSeconds = 330, targetMinutes = 8))
        assertEquals("09:15 (+01:15)", formatReadingTimerLabel(elapsedSeconds = 555, targetMinutes = 8))
    }
}
