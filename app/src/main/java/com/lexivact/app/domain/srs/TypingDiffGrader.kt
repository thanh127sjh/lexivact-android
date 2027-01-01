package com.lexivact.app.domain.srs

import java.text.Normalizer
import java.util.Locale
import kotlin.math.max

enum class DiffOp {
    MATCH,
    SUBSTITUTE,
    INSERT,
    DELETE
}

data class CharDiffToken(
    val char: Char,
    val op: DiffOp,
    val expectedChar: Char? = null
)

data class TypingGradeResult(
    val isExactMatch: Boolean,
    val editDistance: Int,
    val accuracy: Float,
    val tokens: List<CharDiffToken>,
    val suggestedGrade: SrsGrade
)

/**
 * Normalizes typed English responses, computes Levenshtein character-level diff alignment,
 * suggests SM-2+ grades, and generates a 3-step progressive hint ladder.
 */
object TypingDiffGrader {

    private val WHITESPACE_RUN = Regex("\\s+")
    private val ZERO_WIDTH_CHARS = setOf('\u200B', '\u200C', '\u200D', '\uFEFF')

    fun normalize(input: String): String {
        val nfc = Normalizer.normalize(input, Normalizer.Form.NFC)
        val mapped = buildString(nfc.length) {
            for (ch in nfc) {
                if (ch in ZERO_WIDTH_CHARS) continue
                when (ch) {
                    '\u2018', '\u2019', '\u201A', '\u201B', '\u2032', '\u02BC', '`' -> append('\'')
                    '\u201C', '\u201D', '\u201E', '\u201F' -> append('"')
                    '\u2013', '\u2014', '\u2212', '\u2011' -> append('-')
                    '\u00A0' -> append(' ')
                    else -> append(ch)
                }
            }
        }
        return mapped
            .trim()
            .replace(WHITESPACE_RUN, " ")
            .lowercase(Locale.ROOT)
    }

    fun grade(
        userInput: String,
        expected: String,
        hintLevelUsed: Int,
        priorWrongAttempts: Int
    ): TypingGradeResult {
        val normActual = normalize(userInput)
        val normExpected = normalize(expected)

        val (editDistance, tokens) = alignLevenshtein(normActual, normExpected)
        val isExactMatch = editDistance == 0 && normActual == normExpected
        val maxLen = max(normActual.length, normExpected.length)
        val accuracy = if (maxLen == 0) {
            1.0f
        } else {
            (1.0f - editDistance.toFloat() / maxLen.toFloat()).coerceIn(0.0f, 1.0f)
        }

        val suggestedGrade = suggestGrade(
            isExactMatch = isExactMatch,
            editDistance = editDistance,
            accuracy = accuracy,
            hintLevelUsed = hintLevelUsed,
            priorWrongAttempts = priorWrongAttempts
        )

        return TypingGradeResult(
            isExactMatch = isExactMatch,
            editDistance = editDistance,
            accuracy = accuracy,
            tokens = tokens,
            suggestedGrade = suggestedGrade
        )
    }

    fun hintMask(expected: String, level: Int, ipa: String): String {
        val trimmed = expected.trim()
        if (trimmed.isEmpty()) return ""
        if (level >= 3) return trimmed

        val words = trimmed.split(WHITESPACE_RUN)
        val maskedWords = words.joinToString("   ") { word -> maskWord(word, level) }

        return if (level == 2 && ipa.isNotBlank()) {
            "$ipa • $maskedWords"
        } else {
            maskedWords
        }
    }

    private fun maskWord(word: String, level: Int): String {
        if (word.isEmpty()) return ""
        return when {
            level <= 0 -> word.map { ch ->
                if (ch.isLetterOrDigit()) "_" else ch.toString()
            }.joinToString(" ")

            level == 1 -> {
                if (word.length == 1) {
                    if (word[0].isLetterOrDigit()) "_" else word
                } else if (word.length == 2) {
                    "${word[0]} ${if (word[1].isLetterOrDigit()) "_" else word[1]}"
                } else {
                    word.mapIndexed { index, ch ->
                        if (index == 0 || index == word.lastIndex || !ch.isLetterOrDigit()) {
                            ch.toString()
                        } else {
                            "_"
                        }
                    }.joinToString(" ")
                }
            }

            else -> {
                word.mapIndexed { index, ch ->
                    if (index % 2 == 0 || index == word.lastIndex || !ch.isLetterOrDigit()) {
                        ch.toString()
                    } else {
                        "_"
                    }
                }.joinToString(" ")
            }
        }
    }

    private fun alignLevenshtein(actual: String, expected: String): Pair<Int, List<CharDiffToken>> {
        val m = actual.length
        val n = expected.length
        val dp = Array(m + 1) { IntArray(n + 1) }

        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j

        for (i in 1..m) {
            for (j in 1..n) {
                val subCost = if (actual[i - 1] == expected[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j - 1] + subCost,
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1
                )
            }
        }

        val tokens = ArrayList<CharDiffToken>(max(m, n))
        var i = m
        var j = n
        while (i > 0 || j > 0) {
            if (i > 0 && j > 0) {
                val isMatch = actual[i - 1] == expected[j - 1]
                val subCost = if (isMatch) 0 else 1
                if (dp[i][j] == dp[i - 1][j - 1] + subCost) {
                    if (isMatch) {
                        tokens.add(CharDiffToken(char = actual[i - 1], op = DiffOp.MATCH))
                    } else {
                        tokens.add(
                            CharDiffToken(
                                char = actual[i - 1],
                                op = DiffOp.SUBSTITUTE,
                                expectedChar = expected[j - 1]
                            )
                        )
                    }
                    i--
                    j--
                    continue
                }
            }
            if (i > 0 && dp[i][j] == dp[i - 1][j] + 1) {
                tokens.add(CharDiffToken(char = actual[i - 1], op = DiffOp.INSERT))
                i--
            } else {
                tokens.add(
                    CharDiffToken(
                        char = expected[j - 1],
                        op = DiffOp.DELETE,
                        expectedChar = expected[j - 1]
                    )
                )
                j--
            }
        }

        tokens.reverse()
        return dp[m][n] to tokens
    }

    private fun suggestGrade(
        isExactMatch: Boolean,
        editDistance: Int,
        accuracy: Float,
        hintLevelUsed: Int,
        priorWrongAttempts: Int
    ): SrsGrade {
        if (hintLevelUsed >= 3 || priorWrongAttempts >= 3) {
            return SrsGrade.AGAIN
        }
        if (isExactMatch) {
            return if (hintLevelUsed == 0 && priorWrongAttempts == 0) {
                SrsGrade.GOOD
            } else {
                SrsGrade.HARD
            }
        }
        return if (editDistance <= 2 && accuracy >= 0.6f) {
            SrsGrade.HARD
        } else {
            SrsGrade.AGAIN
        }
    }
}
