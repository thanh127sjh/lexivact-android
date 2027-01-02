package com.lexivact.app.domain.io

import com.lexivact.app.data.repository.UnresolvedErrorExportRow
import com.lexivact.app.data.repository.WeakVocabExportRow
import com.lexivact.app.domain.model.PackValidator
import java.util.Locale

data class PrintableStudyEntry(
    val heading: String,
    val badge: String,
    val bodyLines: List<String>
)

/**
 * Pure-JVM CSV & print-section formatter for targeted exam-prep study sheets:
 * leech vocabulary (lapses >= 2) and unresolved Error Notebook questions.
 */
object StudyExportFormatter {

    fun formatWeakVocabCsv(rows: List<WeakVocabExportRow>): String {
        val sb = StringBuilder()
        sb.appendLine("word,pos,ipa,meaningVi,cefrLevel,theme,lapses,intervalDays,clozeSentence,clozeAnswer,spellingTrapNote")
        for (row in rows) {
            val v = row.item
            val cols = listOf(
                v.word,
                v.pos,
                v.ipa,
                v.meaningVi,
                v.cefrLevel,
                v.theme,
                row.lapses.toString(),
                row.intervalDays.toString(),
                v.clozeSentence,
                v.clozeAnswer,
                v.spellingTrapNote
            )
            sb.appendLine(cols.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun formatUnresolvedErrorsCsv(rows: List<UnresolvedErrorExportRow>): String {
        val sb = StringBuilder()
        sb.appendLine("questionId,type,phase,trapTag,wrongCount,stage,prompt,correctOption,correctExplanation")
        val labels = listOf("A", "B", "C", "D")
        for (row in rows) {
            val q = row.question
            val options = decodeStringListSafe(q.optionsJson)
            val explanations = decodeStringListSafe(q.optionExplanationsJson)
            val correctLabel = labels.getOrElse(q.correctIndex) { "?" }
            val correctOpt = options.getOrNull(q.correctIndex).orEmpty()
            val correctExp = explanations.getOrNull(q.correctIndex).orEmpty()
            val cols = listOf(
                q.id,
                q.type,
                q.phase,
                row.error.trapTag,
                row.error.wrongCount.toString(),
                row.error.stage.toString(),
                q.prompt,
                "$correctLabel. $correctOpt".trim(),
                correctExp
            )
            sb.appendLine(cols.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun buildWeakVocabPrintEntries(rows: List<WeakVocabExportRow>): List<PrintableStudyEntry> {
        return rows.mapIndexed { idx, row ->
            val v = row.item
            val lines = buildList {
                add("Nghĩa: ${v.meaningVi}")
                if (v.clozeSentence.isNotBlank()) {
                    add("Ngữ cảnh: ${v.clozeSentence}  →  [${v.clozeAnswer}]")
                }
                if (v.exampleVi.isNotBlank()) {
                    add("Dịch: ${v.exampleVi}")
                }
                if (v.spellingTrapNote.isNotBlank()) {
                    add("Lưu ý chính tả: ${v.spellingTrapNote}")
                }
            }
            val ipaPart = if (v.ipa.isNotBlank()) " ${v.ipa}" else ""
            PrintableStudyEntry(
                heading = "${idx + 1}. ${v.word} (${v.pos})$ipaPart",
                badge = "Quên ${row.lapses} lần • ${v.cefrLevel} • ${v.theme}",
                bodyLines = lines
            )
        }
    }

    fun buildUnresolvedErrorsPrintEntries(rows: List<UnresolvedErrorExportRow>): List<PrintableStudyEntry> {
        val labels = listOf("A", "B", "C", "D")
        return rows.mapIndexed { idx, row ->
            val q = row.question
            val options = decodeStringListSafe(q.optionsJson)
            val explanations = decodeStringListSafe(q.optionExplanationsJson)
            val segments = decodeStringListSafe(q.segmentsJson)
            val correctLabel = labels.getOrElse(q.correctIndex) { "?" }
            val correctOpt = options.getOrNull(q.correctIndex).orEmpty()
            val correctExp = explanations.getOrNull(q.correctIndex).orEmpty()
            val chosenIdx = row.error.selectedOptionIndex
            val chosenSummary = if (chosenIdx in options.indices && chosenIdx != q.correctIndex) {
                "Từng chọn nhầm: ${labels[chosenIdx]}. ${options[chosenIdx]}"
            } else {
                null
            }

            val lines = buildList {
                add("Câu hỏi: ${q.prompt}")
                if (segments.isNotEmpty() && q.type == "THPT_ORDERING") {
                    segments.forEach { seg -> add("  $seg") }
                }
                if (options.isNotEmpty()) {
                    val optLine = options.mapIndexed { i, opt ->
                        "${labels.getOrElse(i) { "?" }}. $opt"
                    }.joinToString("   |   ")
                    add("Phương án: $optLine")
                }
                add("Đáp án đúng: $correctLabel. $correctOpt")
                if (chosenSummary != null) add(chosenSummary)
                if (correctExp.isNotBlank()) add("Giải thích: $correctExp")
            }
            PrintableStudyEntry(
                heading = "${idx + 1}. [${q.type}] ${row.error.trapTag}",
                badge = String.format(
                    Locale.ROOT,
                    "Sai %d lần • Mốc %d/3 • %s",
                    row.error.wrongCount,
                    row.error.stage,
                    q.phase
                ),
                bodyLines = lines
            )
        }
    }

    private fun decodeStringListSafe(rawJson: String): List<String> {
        if (rawJson.isBlank()) return emptyList()
        return try {
            PackValidator.json.decodeFromString<List<String>>(rawJson)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun escapeCsv(value: String): String {
        val cleaned = value.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        val needsQuotes = cleaned.contains(',') || cleaned.contains('"') || cleaned.contains('\n')
        return if (needsQuotes) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else {
            cleaned
        }
    }
}
