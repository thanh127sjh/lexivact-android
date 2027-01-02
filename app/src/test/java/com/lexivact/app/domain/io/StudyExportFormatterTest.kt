package com.lexivact.app.domain.io

import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.VocabItemEntity
import com.lexivact.app.data.repository.UnresolvedErrorExportRow
import com.lexivact.app.data.repository.WeakVocabExportRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyExportFormatterTest {

    @Test
    fun formatWeakVocabCsv_escapesCommasAndQuotesAndOutputsExpectedColumns() {
        val row = WeakVocabExportRow(
            item = VocabItemEntity(
                id = "v1",
                word = "mitigate",
                pos = "v",
                ipa = "/ˈmɪt.ɪ.ɡeɪt/",
                meaningVi = "giảm nhẹ, xoa dịu",
                theme = "Environment",
                cefrLevel = "C1",
                clozeSentence = "Trees help ____ \"urban heat\" effects.",
                clozeAnswer = "mitigate",
                spellingTrapNote = "Hay nhầm thành midigate"
            ),
            lapses = 4,
            intervalDays = 1,
            easeFactor = 1.9
        )

        val csv = StudyExportFormatter.formatWeakVocabCsv(listOf(row))
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("word,pos,ipa,meaningVi"))
        assertTrue(lines[1].contains("\"giảm nhẹ, xoa dịu\""))
        assertTrue(lines[1].contains("\"Trees help ____ \"\"urban heat\"\" effects.\""))
        assertTrue(lines[1].contains(",4,1,"))

        val printEntries = StudyExportFormatter.buildWeakVocabPrintEntries(listOf(row))
        assertEquals(1, printEntries.size)
        assertTrue(printEntries.single().heading.contains("mitigate (v)"))
        assertTrue(printEntries.single().badge.contains("Quên 4 lần"))
    }

    @Test
    fun formatUnresolvedErrorsCsvAndPrintEntries_includesCorrectOptionAndWrongChoice() {
        val q = QuestionEntity(
            id = "q_err_1",
            type = "VACT_ERROR_ID",
            phase = "VACT",
            prompt = "The number of buses have doubled.",
            optionsJson = """["The number of","buses","have doubled","this year"]""",
            correctIndex = 2,
            optionExplanationsJson = """["ok","ok","Sai: phải là has doubled.","ok"]""",
            trapTag = "SUBJECT_VERB_AGREEMENT"
        )
        val err = ErrorLogEntity(
            questionId = "q_err_1",
            selectedOptionIndex = 0,
            trapTag = "SUBJECT_VERB_AGREEMENT",
            stage = 1,
            nextReviewEpochDay = 200L,
            resolved = false,
            wrongCount = 3,
            lastAttemptEpochDay = 199L
        )
        val rows = listOf(UnresolvedErrorExportRow(err, q))

        val csv = StudyExportFormatter.formatUnresolvedErrorsCsv(rows)
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[1].contains("SUBJECT_VERB_AGREEMENT"))
        assertTrue(lines[1].contains("C. have doubled"))
        assertTrue(lines[1].contains("Sai: phải là has doubled."))

        val printEntries = StudyExportFormatter.buildUnresolvedErrorsPrintEntries(rows)
        assertEquals(1, printEntries.size)
        assertTrue(printEntries.single().heading.contains("VACT_ERROR_ID"))
        assertTrue(printEntries.single().bodyLines.any { it.contains("Đáp án đúng: C. have doubled") })
        assertTrue(printEntries.single().bodyLines.any { it.contains("Từng chọn nhầm: A. The number of") })
    }
}
