package com.lexivact.app.ui.mock

import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.MockExamEntity
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.domain.io.CsvImportResult
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.QuestionType
import com.lexivact.app.domain.model.VocabSeedDto
import com.lexivact.app.ui.library.MAX_IMPORT_FILE_BYTES
import com.lexivact.app.ui.library.buildAiPackPromptTemplate
import com.lexivact.app.ui.library.buildOpenSourceLibraries
import com.lexivact.app.ui.library.buildTopTrapTagsForDrill
import com.lexivact.app.ui.library.formatCsvPreviewSummary
import com.lexivact.app.ui.library.formatPackPreviewSummary
import com.lexivact.app.ui.library.formatReminderTime
import com.lexivact.app.ui.library.maskApiKey
import com.lexivact.app.ui.library.readBoundedUtf8
import com.lexivact.app.ui.library.readingFontSizeToScale
import com.lexivact.app.ui.library.resolveGlossaryAttribution
import com.lexivact.app.ui.library.sanitizeExportFileName
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.LocalDate

class MockAndLibraryHelpersTest {

    @Test
    fun formatCountdown_handlesZeroMinutesSecondsAndHours() {
        assertEquals("00:00", formatCountdown(-5))
        assertEquals("00:00", formatCountdown(0))
        assertEquals("00:59", formatCountdown(59))
        assertEquals("05:04", formatCountdown(304))
        assertEquals("35:00", formatCountdown(35 * 60))
        assertEquals("50:00", formatCountdown(50 * 60))
        assertEquals("1:02:03", formatCountdown(3723))
    }

    @Test
    fun mockStateSerializers_roundTripCleanly() {
        val answers = mapOf(0 to 2, 4 to 1, 14 to 3)
        assertEquals(answers, decodeMockIntMap(encodeMockIntMap(answers)))
        assertEquals(emptyMap<Int, Int>(), decodeMockIntMap(""))
        assertEquals(mapOf(2 to 1), decodeMockIntMap("bad,2:1,3:x,4:5:6"))

        val flags = setOf(1, 5, 12)
        assertEquals(flags, decodeMockIntSet(encodeMockIntSet(flags)))
        assertEquals(emptySet<Int>(), decodeMockIntSet(""))

        val ids = listOf("q_1", "q_reading_2", "q_ai_3")
        assertEquals(ids, decodeMockStringList(encodeMockStringList(ids)))
        assertEquals(emptyList<String>(), decodeMockStringList(""))
    }

    @Test
    fun buildMockResponses_marksUnansweredWrongAndClampsElapsed() {
        val questions = listOf(
            QuestionEntity(
                id = "q1",
                type = QuestionType.VACT_WORD_CHOICE.name,
                phase = ExamPhase.VACT.name,
                prompt = "Q1",
                optionsJson = "[\"a\",\"b\",\"c\",\"d\"]",
                correctIndex = 2,
                trapTag = "COLLOCATION"
            ),
            QuestionEntity(
                id = "q2",
                type = QuestionType.THPT_ORDERING.name,
                phase = ExamPhase.THPTQG.name,
                prompt = "Q2",
                optionsJson = "[\"a\",\"b\",\"c\",\"d\"]",
                correctIndex = 0,
                trapTag = "DISCOURSE_COHESION"
            )
        )

        val (responses, selectedMap) = buildMockResponses(
            questions = questions,
            answersByIndex = mapOf(0 to 2),
            elapsedByIndex = mapOf(0 to 18, 1 to -4)
        )

        assertEquals(2, responses.size)
        assertTrue(responses[0].isCorrect)
        assertEquals(18, responses[0].elapsedSeconds)
        assertEquals(QuestionType.VACT_WORD_CHOICE, responses[0].type)
        assertFalse(responses[1].isCorrect)
        assertEquals(0, responses[1].elapsedSeconds)
        assertEquals(QuestionType.THPT_ORDERING, responses[1].type)
        assertEquals(mapOf("q1" to 2, "q2" to -1), selectedMap)
    }

    @Test
    fun formatScaledScore_andSectionJsonParsers_workForVactAndThpt() {
        assertEquals("240/300", formatScaledScore(240.0, 300.0))
        assertEquals("245.5/300", formatScaledScore(245.5, 300.0))
        assertEquals("8.25/10", formatScaledScore(8.25, 10.0))
        assertEquals("9/10", formatScaledScore(9.0, 10.0))

        val secJson = PackValidator.json.encodeToString(
            mapOf(
                QuestionType.VACT_WORD_CHOICE.name to (4 to 5),
                "UNKNOWN_TYPE" to (1 to 1)
            )
        )
        assertEquals(mapOf(QuestionType.VACT_WORD_CHOICE to (4 to 5)), parseSectionAccuracyJson(secJson))
        assertEquals(emptyMap<QuestionType, Pair<Int, Int>>(), parseSectionAccuracyJson("{bad"))

        val avgJson = PackValidator.json.encodeToString(
            mapOf(QuestionType.THPT_READING.name to 52)
        )
        assertEquals(mapOf(QuestionType.THPT_READING to 52), parseAvgSecondsJson(avgJson))
    }

    @Test
    fun resolveEvidenceSentenceText_usesExplicitOrParagraphFallback() {
        val passageExplicit = ReadingPassageEntity(
            id = "p1",
            title = "Test",
            cefrLevel = "B2",
            sentencesJson = PackValidator.json.encodeToString(listOf("First sentence.", "Evidence sentence here."))
        )
        assertEquals("Evidence sentence here.", resolveEvidenceSentenceText(passageExplicit, 1))
        assertNull(resolveEvidenceSentenceText(passageExplicit, 5))
        assertNull(resolveEvidenceSentenceText(passageExplicit, null))

        val passageParagraphs = ReadingPassageEntity(
            id = "p2",
            title = "Fallback",
            cefrLevel = "B2",
            paragraphsJson = PackValidator.json.encodeToString(listOf("Alpha sentence. Beta sentence!"))
        )
        assertEquals("Beta sentence!", resolveEvidenceSentenceText(passageParagraphs, 1))
    }

    @Test
    fun isVactSelectableDuration_onlyTrueForVact() {
        val vact = MockExamEntity(
            id = "m1",
            title = "V-ACT 1",
            phase = ExamPhase.VACT.name,
            durationMinutes = 40
        )
        val thpt = MockExamEntity(
            id = "m2",
            title = "THPT 1",
            phase = ExamPhase.THPTQG.name,
            durationMinutes = 50
        )
        assertTrue(isVactSelectableDuration(vact))
        assertFalse(isVactSelectableDuration(thpt))
    }

    @Test
    fun libraryHelpers_formatMaskAttributionAndPromptTemplate() {
        assertEquals("07:05", formatReminderTime(7, 5))
        assertEquals("23:59", formatReminderTime(30, 99))
        assertEquals("", maskApiKey("   "))
        assertEquals("••••••", maskApiKey("123456"))
        assertEquals("AIza•••••xyz9", maskApiKey("AIzaSyDemoKeyxyz9"))

        assertEquals(1.0f, readingFontSizeToScale(16), 0.001f)
        assertEquals(14f / 16f, readingFontSizeToScale(10), 0.001f)
        assertEquals(22f / 16f, readingFontSizeToScale(30), 0.001f)

        val (fallbackLic, fallbackAttr) = resolveGlossaryAttribution("", "")
        assertTrue(fallbackLic.contains("CC-BY-SA"))
        assertTrue(fallbackAttr.contains("Wiktionary"))
        val (customLic, customAttr) = resolveGlossaryAttribution("CC-BY-SA 4.0", "Open Glossary")
        assertEquals("CC-BY-SA 4.0" to "Open Glossary", customLic to customAttr)

        assertTrue(buildOpenSourceLibraries().any { it.name.contains("OkHttp") })

        val samplePack = PackValidator.parseAndValidate(PackValidator.generateSamplePackJson()).getOrThrow()
        assertTrue(formatPackPreviewSummary(samplePack).contains("1 từ vựng"))
        assertTrue(formatPackPreviewSummary(samplePack).contains("3 câu hỏi"))

        val csvResult = CsvImportResult(
            items = listOf(
                VocabSeedDto(
                    id = "v1",
                    word = "adapt",
                    pos = "v",
                    meaningVi = "thích nghi",
                    clozeSentence = "Species must ____ to change.",
                    clozeAnswer = "adapt"
                )
            ),
            skippedRows = listOf(2 to "Thiếu nghĩa")
        )
        assertEquals("Hợp lệ: 1 từ • Bỏ qua: 1 dòng", formatCsvPreviewSummary(csvResult))
        assertEquals("lexivact_backup_2027-01-01.json", sanitizeExportFileName("LexiVACT Backup", "json", LocalDate.of(2027, 1, 1)))

        val prompt = buildAiPackPromptTemplate()
        assertTrue(prompt.contains("LexiVactPackV1"))
        assertTrue(prompt.contains("____"))
        assertTrue(prompt.contains("THPT_ORDERING"))
        assertTrue(prompt.contains("VACT_ERROR_ID"))
        assertTrue(prompt.contains("không tạo câu hỏi phát âm"))

        val errors = listOf(
            ErrorLogEntity("q1", trapTag = "LOGIC_FLIP", resolved = false, wrongCount = 4),
            ErrorLogEntity("q2", trapTag = "WORD_FORM", resolved = false, wrongCount = 2),
            ErrorLogEntity("q3", trapTag = "COLLOCATION", resolved = false, wrongCount = 1),
            ErrorLogEntity("q4", trapTag = "OLD_TAG", resolved = true, wrongCount = 10)
        )
        assertEquals(listOf("LOGIC_FLIP", "WORD_FORM", "COLLOCATION"), buildTopTrapTagsForDrill(errors))
    }

    @Test
    fun readBoundedUtf8_readsWithinLimitAndRejectsOversizedStream() {
        assertEquals(10 * 1024 * 1024, MAX_IMPORT_FILE_BYTES)
        val okBytes = "Xin chào LexiVACT!".toByteArray(Charsets.UTF_8)
        assertEquals("Xin chào LexiVACT!", readBoundedUtf8(ByteArrayInputStream(okBytes), maxBytes = 64))

        val exactBytes = ByteArray(32) { 'a'.code.toByte() }
        assertEquals(32, readBoundedUtf8(ByteArrayInputStream(exactBytes), maxBytes = 32).length)

        val oversized = ByteArray(33) { 'b'.code.toByte() }
        val thrown = runCatching { readBoundedUtf8(ByteArrayInputStream(oversized), maxBytes = 32) }.exceptionOrNull()
        assertTrue("Expected IllegalArgumentException for oversized file", thrown is IllegalArgumentException)
        assertTrue(thrown?.message.orEmpty().contains("10 MB"))
    }
}
