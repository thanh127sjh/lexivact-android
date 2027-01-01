package com.lexivact.app.ui.grammar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ErrorIdSegmentMatcherTest {

    @Test
    fun matchesWholeWordIsNotInsideThis() {
        val prompt = "This is a test sentence here."
        val segments = listOf("is", "a", "test", "sentence")

        val matches = findSequentialSegmentRanges(prompt, segments)
        assertNotNull(matches)
        assertEquals(4, matches!!.size)

        // "is" must start at index 5 (exclusive end 7), NOT inside "This" (index 2)
        val firstRange = matches[0].second
        assertEquals(5..6, firstRange)
        assertEquals("is", prompt.substring(firstRange.first, firstRange.last + 1))

        val secondRange = matches[1].second
        assertEquals(8..8, secondRange)
        assertEquals("a", prompt.substring(secondRange.first, secondRange.last + 1))
    }

    @Test
    fun matchesWholeWordANotInsideWas() {
        val prompt = "It was a plan for today."
        val segments = listOf("a", "plan", "for", "today")

        val matches = findSequentialSegmentRanges(prompt, segments)
        assertNotNull(matches)

        // "a" must match index 7 (NOT index 4 inside "was")
        val aRange = matches!![0].second
        assertEquals(7..7, aRange)
        assertEquals("a", prompt.substring(aRange.first, aRange.last + 1))
    }

    @Test
    fun returnsNullWhenSegmentOnlyExistsMidWord() {
        val prompt = "Since he arrived late home."
        val segments = listOf("in", "he", "arrived", "late")

        assertNull(findSequentialSegmentRanges(prompt, segments))
    }

    @Test
    fun handlesPunctuationAndCaseInsensitiveSequentialMatch() {
        val prompt = "Students who study hard often achieves high scores!"
        val segments = listOf("WHO", "hard", "achieves", "!")

        val matches = findSequentialSegmentRanges(prompt, segments)
        assertNotNull(matches)
        assertEquals("who", prompt.substring(matches!![0].second.first, matches[0].second.last + 1))
        assertEquals("!", prompt.substring(matches[3].second.first, matches[3].second.last + 1))
    }
}
