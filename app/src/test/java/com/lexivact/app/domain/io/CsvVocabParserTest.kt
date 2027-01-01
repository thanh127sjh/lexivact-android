package com.lexivact.app.domain.io

import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.VocabSeedDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvVocabParserTest {

    @Test
    fun parsesTwoColumnCsvWithClozeFallbackAndDefaults() {
        val csv = """
            word,meaning
            mitigate,giảm nhẹ
            carbon footprint,dấu chân carbon
        """.trimIndent()

        val result = CsvVocabParser.parse(csv)

        assertTrue("Expected no skipped rows, got ${result.skippedRows}", result.skippedRows.isEmpty())
        assertEquals(2, result.items.size)

        val first = result.items[0]
        assertEquals("custom_csv_mitigate", first.id)
        assertEquals("mitigate", first.word)
        assertEquals("n/v", first.pos)
        assertEquals("giảm nhẹ", first.meaningVi)
        assertEquals("Custom", first.theme)
        assertEquals("Type the word for 'giảm nhẹ': ____", first.clozeSentence)
        assertEquals("mitigate", first.clozeAnswer)
        assertTrue(PackValidator.CLOZE_PLACEHOLDER in first.clozeSentence)

        val second = result.items[1]
        assertEquals("custom_csv_carbon_footprint", second.id)
        assertEquals("carbon footprint", second.word)
        assertEquals("dấu chân carbon", second.meaningVi)
        assertEquals("Type the word for 'dấu chân carbon': ____", second.clozeSentence)
        assertEquals("carbon footprint", second.clozeAnswer)
    }

    @Test
    fun parsesTwoColumnCsvWithoutHeader() {
        val csv = "resilient,kiên cường\nsustainable,bền vững\n"

        val result = CsvVocabParser.parse(csv)

        assertTrue(result.skippedRows.isEmpty())
        assertEquals(2, result.items.size)
        assertEquals("resilient", result.items[0].word)
        assertEquals("sustainable", result.items[1].word)
    }

    @Test
    fun parsesSevenColumnCsvWithOptionalHeaderAutoDetection() {
        val csvWithHeader = """
            word,pos,meaning,ipa,clozeSentence,collocation,theme
            measures,n,biện pháp,/ˈmeʒ.əz/,Governments must take urgent ____ to curb emissions.,take urgent measures; effective measures,Environment
        """.trimIndent()

        val withHeaderResult = CsvVocabParser.parse(csvWithHeader)
        assertTrue(withHeaderResult.skippedRows.isEmpty())
        assertEquals(1, withHeaderResult.items.size)

        val item = withHeaderResult.items[0]
        assertEquals("custom_csv_measures", item.id)
        assertEquals("measures", item.word)
        assertEquals("n", item.pos)
        assertEquals("biện pháp", item.meaningVi)
        assertEquals("/ˈmeʒ.əz/", item.ipa)
        assertEquals("Governments must take urgent ____ to curb emissions.", item.clozeSentence)
        assertEquals("measures", item.clozeAnswer)
        assertEquals(listOf("take urgent measures", "effective measures"), item.collocations)
        assertEquals("Environment", item.theme)

        val csvWithoutHeader =
            "measures,n,biện pháp,/ˈmeʒ.əz/,Governments must take urgent ____ to curb emissions.,take urgent measures; effective measures,Environment"
        val withoutHeaderResult = CsvVocabParser.parse(csvWithoutHeader)
        assertEquals(withHeaderResult, withoutHeaderResult)
    }

    @Test
    fun normalizesSevenColumnClozeSentenceWithoutPlaceholder() {
        val csv = """
            word,pos,meaning,ipa,clozeSentence,collocation,theme
            mitigate,v,giảm nhẹ,/ˈmɪt.ɪ.ɡeɪt/,Cities must mitigate heat island effects.,,Environment
            curb,v,kiềm chế,/kɜːb/,,,Environment
            adapt,v,thích nghi,/əˈdæpt/,Change happens quickly.,,General
        """.trimIndent()

        val result = CsvVocabParser.parse(csv)

        assertTrue(result.skippedRows.isEmpty())
        assertEquals(3, result.items.size)
        assertEquals("Cities must ____ heat island effects.", result.items[0].clozeSentence)
        assertEquals("Type the word for 'kiềm chế': ____", result.items[1].clozeSentence)
        assertTrue(PackValidator.CLOZE_PLACEHOLDER in result.items[2].clozeSentence)
        assertEquals("adapt", result.items[2].clozeAnswer)
    }

    @Test
    fun reviewFocus4_handlesUtf8BomCrlfQuotedCommasAndEscapedQuotes() {
        val csv = "\uFEFF" +
            "word,pos,meaning,ipa,clozeSentence,collocation,theme\r\n" +
            "mitigate,v,\"reduce, mitigate\",/ˈmɪt.ɪ.ɡeɪt/,\"She said \"\"we must ____ risks, fast\"\" today.\",\"mitigate risks, losses; curb emissions\",\"Climate, Policy\"\r\n" +
            "\"alleviate, ease\",v,\"làm dịu, giảm bớt\",/əˈliː.vi.eɪt/,\"Programs ____ poverty.\",,\r\n"

        val result = CsvVocabParser.parse(csv)

        assertTrue("Expected no skipped rows, got ${result.skippedRows}", result.skippedRows.isEmpty())
        assertEquals(2, result.items.size)

        val first = result.items[0]
        assertEquals("mitigate", first.word)
        assertEquals("reduce, mitigate", first.meaningVi)
        assertEquals("""She said "we must ____ risks, fast" today.""", first.clozeSentence)
        assertEquals(listOf("mitigate risks, losses", "curb emissions"), first.collocations)
        assertEquals("Climate, Policy", first.theme)

        val second = result.items[1]
        assertEquals("alleviate, ease", second.word)
        assertEquals("làm dịu, giảm bớt", second.meaningVi)
        assertEquals("Custom", second.theme)
    }

    @Test
    fun reviewFocus4_skipsBlankAndMalformedRowsWithExactOneBasedLineNumbers() {
        val csv = listOf(
            "word,pos,meaning,ipa,clozeSentence,collocation,theme", // line 1 (header)
            "mitigate,v,giảm nhẹ,/ˈmɪt.ɪ.ɡeɪt/,Policies ____ harm.,mitigate harm,Environment", // line 2 (valid)
            "", // line 3 (blank)
            "   ", // line 4 (whitespace blank)
            "only_one_column", // line 5 (malformed: 1 col)
            "col1,col2,col3", // line 6 (malformed: 3 cols)
            ",n,thiếu từ,,____,,General", // line 7 (malformed: blank word)
            "missingmeaning,n,,,____,,General", // line 8 (malformed: blank meaning)
            "resilient,adj,kiên cường,/rɪˈzɪl.i.ənt/,Communities stay ____.,resilient city,Society", // line 9 (valid)
            "\"unclosed,n,lỗi ngoặc kép" // line 10 (malformed: unclosed quote)
        ).joinToString("\r\n")

        val result = CsvVocabParser.parse(csv)

        assertEquals(2, result.items.size)
        assertEquals("mitigate", result.items[0].word)
        assertEquals("resilient", result.items[1].word)
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 10), result.skippedRows.map { it.first })
        assertTrue(result.skippedRows.all { it.second.isNotBlank() })
    }

    @Test
    fun exportAndParseRoundTripPreservesTwoColumnAndSevenColumnData() {
        val twoColSource = CsvVocabParser.parse("word,meaning\nmitigate,\"giảm nhẹ, xoa dịu\"\n").items
        val customSevenCol = VocabSeedDto(
            id = "custom_csv_quote_test",
            word = "quote test",
            pos = "n",
            ipa = "/kwəʊt/",
            meaningVi = "trích dẫn \"mẫu\", đặc biệt",
            theme = "Academic, Writing",
            collocations = listOf("direct quote", "cite a quote"),
            clozeSentence = "Add a \"____\" here, please.",
            clozeAnswer = "quote test"
        )
        val combined = twoColSource + customSevenCol

        val exported = CsvVocabParser.export(combined)
        val reparsed = CsvVocabParser.parse(exported)

        assertTrue("Expected no skipped rows on round-trip, got ${reparsed.skippedRows}", reparsed.skippedRows.isEmpty())
        assertEquals(combined, reparsed.items)
    }

    @Test
    fun emptyAndHeaderOnlyInputsReturnEmptyWithoutErrors() {
        assertEquals(CsvImportResult(emptyList(), emptyList()), CsvVocabParser.parse(""))
        assertEquals(CsvImportResult(emptyList(), emptyList()), CsvVocabParser.parse("\uFEFF"))
        assertEquals(
            CsvImportResult(emptyList(), emptyList()),
            CsvVocabParser.parse("word,pos,meaning,ipa,clozeSentence,collocation,theme\r\n")
        )
        assertEquals(
            CsvImportResult(emptyList(), emptyList()),
            CsvVocabParser.parse(CsvVocabParser.export(emptyList()))
        )
    }

    @Test
    fun duplicateWordsReceiveUniqueDeterministicIds() {
        val csv = """
            word,pos,meaning,ipa,clozeSentence,collocation,theme
            lead,v,dẫn dắt,/liːd/,Leaders ____ by example.,,Work
            lead,n,chì,/led/,Pipes contained ____.,,Science
        """.trimIndent()

        val result = CsvVocabParser.parse(csv)

        assertTrue(result.skippedRows.isEmpty())
        assertEquals(2, result.items.size)
        assertEquals("custom_csv_lead", result.items[0].id)
        assertEquals("custom_csv_lead_2", result.items[1].id)
    }
}
