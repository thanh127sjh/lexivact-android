package com.lexivact.app.domain.io

import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.VocabSeedDto

data class CsvImportResult(
    val items: List<VocabSeedDto>,
    val skippedRows: List<Pair<Int, String>>
)

object CsvVocabParser {
    private const val UTF8_BOM = "\uFEFF"
    private const val DEFAULT_POS = "n/v"
    private const val DEFAULT_THEME = "Custom"
    private const val HEADER_LINE = "word,pos,meaning,ipa,clozeSentence,collocation,theme"

    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
    private val UNDERSCORE_RUN_REGEX = Regex("_{2,}")
    private val COLLOCATION_SPLIT_REGEX = Regex("[;|]")

    private val TWO_COL_WORD_HEADERS = setOf("word", "term", "vocab", "english", "từ", "từ vựng")
    private val TWO_COL_MEANING_HEADERS = setOf("meaning", "meaningvi", "meaning_vi", "definition", "nghĩa", "vietnamese")
    private val SEVEN_COL_WORD_HEADERS = setOf("word", "term", "vocab")
    private val SEVEN_COL_POS_HEADERS = setOf("pos", "partofspeech", "part_of_speech", "type")
    private val SEVEN_COL_MEANING_HEADERS = setOf("meaning", "meaningvi", "meaning_vi", "definition")

    private data class ParsedRow(
        val startLine: Int,
        val fields: List<String>,
        val malformedReason: String? = null
    )

    fun parse(rawCsv: String): CsvImportResult {
        val cleaned = rawCsv.removePrefix(UTF8_BOM)
        if (cleaned.isEmpty()) {
            return CsvImportResult(items = emptyList(), skippedRows = emptyList())
        }

        val rows = readRecords(cleaned)
        val items = mutableListOf<VocabSeedDto>()
        val skippedRows = mutableListOf<Pair<Int, String>>()
        val usedIds = mutableSetOf<String>()

        var headerChecked = false
        var expectedColumnCount: Int? = null

        for (row in rows) {
            if (row.malformedReason != null) {
                skippedRows.add(row.startLine to row.malformedReason)
                continue
            }

            if (row.fields.all { it.isBlank() }) {
                skippedRows.add(row.startLine to "Dòng trống")
                continue
            }

            if (!headerChecked) {
                headerChecked = true
                if (isTwoColumnHeader(row.fields)) {
                    expectedColumnCount = 2
                    continue
                }
                if (isSevenColumnHeader(row.fields)) {
                    expectedColumnCount = 7
                    continue
                }
            }

            val colCount = row.fields.size
            if (expectedColumnCount != null && colCount != expectedColumnCount) {
                skippedRows.add(
                    row.startLine to "Số cột không khớp (cần $expectedColumnCount cột, gặp $colCount)"
                )
                continue
            }
            if (colCount != 2 && colCount != 7) {
                skippedRows.add(
                    row.startLine to "Số cột không hợp lệ ($colCount; chỉ hỗ trợ 2 hoặc 7 cột)"
                )
                continue
            }

            val dto = if (colCount == 2) {
                parseTwoColumnRow(row, usedIds, skippedRows)
            } else {
                parseSevenColumnRow(row, usedIds, skippedRows)
            }

            if (dto != null) {
                items.add(dto)
            }
        }

        return CsvImportResult(items = items, skippedRows = skippedRows)
    }

    fun export(items: List<VocabSeedDto>): String {
        if (items.isEmpty()) {
            return HEADER_LINE
        }
        val lines = ArrayList<String>(items.size + 1)
        lines.add(HEADER_LINE)
        for (item in items) {
            val fields = listOf(
                item.word,
                item.pos,
                item.meaningVi,
                item.ipa,
                item.clozeSentence,
                item.collocations.joinToString("; "),
                item.theme
            )
            lines.add(fields.joinToString(",") { escapeCsvField(it) })
        }
        return lines.joinToString("\n")
    }

    private fun parseTwoColumnRow(
        row: ParsedRow,
        usedIds: MutableSet<String>,
        skippedRows: MutableList<Pair<Int, String>>
    ): VocabSeedDto? {
        val word = row.fields[0].trim()
        val meaning = row.fields[1].trim()
        if (word.isEmpty() || meaning.isEmpty()) {
            skippedRows.add(row.startLine to "Thiếu từ vựng hoặc nghĩa tiếng Việt")
            return null
        }
        return VocabSeedDto(
            id = nextUniqueId(word, usedIds),
            word = word,
            pos = DEFAULT_POS,
            ipa = "",
            meaningVi = meaning,
            theme = DEFAULT_THEME,
            clozeSentence = defaultClozeSentence(meaning),
            clozeAnswer = word
        )
    }

    private fun parseSevenColumnRow(
        row: ParsedRow,
        usedIds: MutableSet<String>,
        skippedRows: MutableList<Pair<Int, String>>
    ): VocabSeedDto? {
        val word = row.fields[0].trim()
        val pos = row.fields[1].trim().ifEmpty { DEFAULT_POS }
        val meaning = row.fields[2].trim()
        val ipa = row.fields[3].trim()
        val rawCloze = row.fields[4].trim()
        val rawCollocations = row.fields[5].trim()
        val theme = row.fields[6].trim().ifEmpty { DEFAULT_THEME }

        if (word.isEmpty() || meaning.isEmpty()) {
            skippedRows.add(row.startLine to "Thiếu từ vựng hoặc nghĩa tiếng Việt")
            return null
        }

        val collocations = if (rawCollocations.isEmpty()) {
            emptyList()
        } else {
            rawCollocations
                .split(COLLOCATION_SPLIT_REGEX)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }

        return VocabSeedDto(
            id = nextUniqueId(word, usedIds),
            word = word,
            pos = pos,
            ipa = ipa,
            meaningVi = meaning,
            theme = theme,
            collocations = collocations,
            clozeSentence = normalizeClozeSentence(rawCloze, word, meaning),
            clozeAnswer = word
        )
    }

    private fun readRecords(input: String): List<ParsedRow> {
        val records = mutableListOf<ParsedRow>()
        val len = input.length
        var i = 0
        var line = 1

        while (i < len) {
            val recordStartLine = line
            val fields = mutableListOf<String>()
            val field = StringBuilder()
            var inQuotes = false
            var justClosedQuote = false
            var atFieldStart = true
            var rowError: String? = null

            while (i < len) {
                val c = input[i]
                if (inQuotes) {
                    when (c) {
                        '"' -> {
                            if (i + 1 < len && input[i + 1] == '"') {
                                field.append('"')
                                i += 2
                            } else {
                                inQuotes = false
                                justClosedQuote = true
                                i++
                            }
                        }
                        '\r' -> {
                            field.append('\n')
                            line++
                            i += if (i + 1 < len && input[i + 1] == '\n') 2 else 1
                        }
                        '\n' -> {
                            field.append('\n')
                            line++
                            i++
                        }
                        else -> {
                            field.append(c)
                            i++
                        }
                    }
                } else {
                    when {
                        atFieldStart && c == '"' -> {
                            inQuotes = true
                            atFieldStart = false
                            i++
                        }
                        c == '"' -> {
                            if (rowError == null) {
                                rowError = "Dấu ngoặc kép không hợp lệ"
                            }
                            justClosedQuote = false
                            atFieldStart = false
                            field.append(c)
                            i++
                        }
                        c == ',' -> {
                            fields.add(field.toString())
                            field.setLength(0)
                            atFieldStart = true
                            justClosedQuote = false
                            i++
                        }
                        c == '\r' || c == '\n' -> {
                            line++
                            i += if (c == '\r' && i + 1 < len && input[i + 1] == '\n') 2 else 1
                            break
                        }
                        else -> {
                            if (justClosedQuote && c != ' ' && c != '\t' && rowError == null) {
                                rowError = "Ký tự thừa sau dấu ngoặc kép đóng"
                            }
                            atFieldStart = false
                            field.append(c)
                            i++
                        }
                    }
                }
            }

            if (inQuotes && rowError == null) {
                rowError = "Dấu ngoặc kép chưa đóng"
            }
            fields.add(field.toString())
            records.add(ParsedRow(recordStartLine, fields, rowError))
        }

        return records
    }

    private fun isTwoColumnHeader(fields: List<String>): Boolean {
        if (fields.size != 2) return false
        val col0 = fields[0].trim().lowercase()
        val col1 = fields[1].trim().lowercase()
        return col0 in TWO_COL_WORD_HEADERS && col1 in TWO_COL_MEANING_HEADERS
    }

    private fun isSevenColumnHeader(fields: List<String>): Boolean {
        if (fields.size != 7) return false
        val col0 = fields[0].trim().lowercase()
        val col1 = fields[1].trim().lowercase()
        val col2 = fields[2].trim().lowercase()
        return col0 in SEVEN_COL_WORD_HEADERS &&
            col1 in SEVEN_COL_POS_HEADERS &&
            col2 in SEVEN_COL_MEANING_HEADERS
    }

    private fun defaultClozeSentence(meaning: String): String {
        return "Type the word for '$meaning': ${PackValidator.CLOZE_PLACEHOLDER}"
    }

    private fun normalizeClozeSentence(rawCloze: String, word: String, meaning: String): String {
        if (rawCloze.isEmpty()) {
            return defaultClozeSentence(meaning)
        }
        if (PackValidator.CLOZE_PLACEHOLDER in rawCloze) {
            return rawCloze
        }
        if (UNDERSCORE_RUN_REGEX.containsMatchIn(rawCloze)) {
            return UNDERSCORE_RUN_REGEX.replaceFirst(rawCloze, PackValidator.CLOZE_PLACEHOLDER)
        }
        val wordPattern = Regex("(?i)(?<![A-Za-z0-9])${Regex.escape(word)}(?![A-Za-z0-9])")
        if (wordPattern.containsMatchIn(rawCloze)) {
            return wordPattern.replaceFirst(rawCloze, PackValidator.CLOZE_PLACEHOLDER)
        }
        return "$rawCloze ${PackValidator.CLOZE_PLACEHOLDER}"
    }

    private fun nextUniqueId(word: String, usedIds: MutableSet<String>): String {
        val baseSlug = word.lowercase()
            .replace(NON_ALNUM_REGEX, "_")
            .trim('_')
            .ifEmpty { "entry" }
        val baseId = "custom_csv_$baseSlug"
        if (usedIds.add(baseId)) {
            return baseId
        }
        var suffix = 2
        while (!usedIds.add("${baseId}_$suffix")) {
            suffix++
        }
        return "${baseId}_$suffix"
    }

    private fun escapeCsvField(value: String): String {
        val needsQuoting = value.indexOfAny(charArrayOf(',', '"', '\n', '\r')) >= 0
        if (!needsQuoting) {
            return value
        }
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
