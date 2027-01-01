package com.lexivact.app.domain.reading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimpleLemmatizerTest {

    @Test
    fun reviewFocus5_punctuationAndIngWithERestoration_mitigating() {
        val candidates = SimpleLemmatizer.candidateLemmas("mitigating,")
        assertTrue("Expected 'mitigate' in $candidates", "mitigate" in candidates)
    }

    @Test
    fun reviewFocus5_punctuationAndIesToY_cities() {
        val candidates = SimpleLemmatizer.candidateLemmas("cities.")
        assertTrue("Expected 'city' in $candidates", "city" in candidates)
    }

    @Test
    fun reviewFocus5_possessiveAsciiAndCurlyApostrophe_childrens() {
        val ascii = SimpleLemmatizer.candidateLemmas("children's")
        val curly = SimpleLemmatizer.candidateLemmas("children’s")

        assertTrue("Expected 'child' in $ascii", "child" in ascii)
        assertTrue("Expected 'child' in $curly", "child" in curly)
    }

    @Test
    fun reviewFocus5_irregularDoubledConsonantAndIesForms() {
        val written = SimpleLemmatizer.candidateLemmas("written")
        val benefitted = SimpleLemmatizer.candidateLemmas("benefitted")
        val studies = SimpleLemmatizer.candidateLemmas("studies")

        assertTrue("Expected 'write' in $written", "write" in written)
        assertTrue("Expected 'benefit' in $benefitted", "benefit" in benefitted)
        assertTrue("Expected 'study' in $studies", "study" in studies)
    }

    @Test
    fun handlesMixedCaseQuotesBracketsAndDoubledIng() {
        val quoted = SimpleLemmatizer.candidateLemmas("“Running?”")
        assertTrue("Expected 'run' in $quoted", "run" in quoted)

        val bracketed = SimpleLemmatizer.candidateLemmas("(TAKEN);")
        assertTrue("Expected 'take' in $bracketed", "take" in bracketed)

        val led = SimpleLemmatizer.candidateLemmas("led—")
        assertTrue("Expected 'lead' in $led", "lead" in led)
    }

    @Test
    fun handlesAdditionalSuffixesAndPluralPossessives() {
        assertTrue("city" in SimpleLemmatizer.candidateLemmas("cities’"))
        assertTrue("watch" in SimpleLemmatizer.candidateLemmas("watches"))
        assertTrue("wolf" in SimpleLemmatizer.candidateLemmas("wolves"))
        assertTrue("easy" in SimpleLemmatizer.candidateLemmas("easiest"))
        assertTrue("big" in SimpleLemmatizer.candidateLemmas("bigger"))
        assertTrue("lie" in SimpleLemmatizer.candidateLemmas("lying"))
        assertTrue("analysis" in SimpleLemmatizer.candidateLemmas("analyses"))
    }

    @Test
    fun blankOrPunctuationOnly_returnsEmptyList() {
        assertEquals(emptyList<String>(), SimpleLemmatizer.candidateLemmas(""))
        assertEquals(emptyList<String>(), SimpleLemmatizer.candidateLemmas("   "))
        assertEquals(emptyList<String>(), SimpleLemmatizer.candidateLemmas("...—!"))
    }
}
