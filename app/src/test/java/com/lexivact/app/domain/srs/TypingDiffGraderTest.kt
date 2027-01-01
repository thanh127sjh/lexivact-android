package com.lexivact.app.domain.srs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypingDiffGraderTest {

    @Test
    fun normalizeAndGrade_acceptsWhitespaceCaseAndCurlyApostropheAsExactMatch() {
        val cases = listOf(
            " Measures " to "measures",
            "ACHIEVEMENT" to "achievement",
            "don’t" to "don't",
            "  take   urgent\tmeasures " to "take urgent measures",
            "well–known" to "well-known"
        )

        for ((userInput, expected) in cases) {
            val result = TypingDiffGrader.grade(
                userInput = userInput,
                expected = expected,
                hintLevelUsed = 0,
                priorWrongAttempts = 0
            )
            assertTrue("Expected exact match for '$userInput' vs '$expected'", result.isExactMatch)
            assertEquals(0, result.editDistance)
            assertEquals(1.0f, result.accuracy, 0.001f)
            assertEquals(SrsGrade.GOOD, result.suggestedGrade)
            assertTrue(result.tokens.all { it.op == DiffOp.MATCH })
        }
    }

    @Test
    fun grade_flagsIeEiTranspositionWithExactCharDiffTokens() {
        val result = TypingDiffGrader.grade(
            userInput = "acheivement",
            expected = "achievement",
            hintLevelUsed = 0,
            priorWrongAttempts = 0
        )

        assertFalse(result.isExactMatch)
        assertEquals(2, result.editDistance)
        assertTrue(result.accuracy in 0.7f..0.9f)

        val nonMatchTokens = result.tokens.filter { it.op != DiffOp.MATCH }
        assertTrue("Expected non-match tokens highlighting i/e swap", nonMatchTokens.isNotEmpty())
        assertTrue(nonMatchTokens.any { it.char == 'e' || it.char == 'i' })
    }

    @Test
    fun grade_highlightsInsertedAndDeletedLetters() {
        val extraChar = TypingDiffGrader.grade("meassures", "measures", 0, 0)
        assertFalse(extraChar.isExactMatch)
        assertEquals(1, extraChar.editDistance)
        assertTrue(extraChar.tokens.any { it.op == DiffOp.INSERT && it.char == 's' })

        val missingChar = TypingDiffGrader.grade("mesures", "measures", 0, 0)
        assertFalse(missingChar.isExactMatch)
        assertEquals(1, missingChar.editDistance)
        assertTrue(missingChar.tokens.any { it.op == DiffOp.DELETE && it.expectedChar == 'a' })
    }

    @Test
    fun hintMask_followsThreeStepLadderAndLevel3ForcesAgain() {
        val ipa = "/ˈmeʒ.əz/"

        val level1 = TypingDiffGrader.hintMask("measures", level = 1, ipa = ipa)
        assertEquals("m _ _ _ _ _ _ s", level1)

        val level2 = TypingDiffGrader.hintMask("measures", level = 2, ipa = ipa)
        assertTrue("Level 2 must include IPA", level2.contains(ipa))
        assertTrue("Level 2 must reveal alternating letters and blanks", level2.contains("_") && level2.contains("a"))

        val level3 = TypingDiffGrader.hintMask("measures", level = 3, ipa = ipa)
        assertEquals("measures", level3)

        val gradedWithLevel3 = TypingDiffGrader.grade(
            userInput = "measures",
            expected = "measures",
            hintLevelUsed = 3,
            priorWrongAttempts = 0
        )
        assertTrue(gradedWithLevel3.isExactMatch)
        assertEquals(SrsGrade.AGAIN, gradedWithLevel3.suggestedGrade)
    }

    @Test
    fun grade_suggestsHardAfterHint1Or2OrPriorMistake() {
        val withHint1 = TypingDiffGrader.grade("measures", "measures", hintLevelUsed = 1, priorWrongAttempts = 0)
        assertEquals(SrsGrade.HARD, withHint1.suggestedGrade)

        val withRetry = TypingDiffGrader.grade("measures", "measures", hintLevelUsed = 0, priorWrongAttempts = 1)
        assertEquals(SrsGrade.HARD, withRetry.suggestedGrade)
    }
}
