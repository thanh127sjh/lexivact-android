package com.lexivact.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackSchemaV1Test {

    private fun validFullPackJson(
        schemaVersion: Int = 1,
        extraVocabJson: String = "",
        extraQuestionJson: String = "",
        clozeSentence: String = "Governments must take urgent ____ to curb carbon emissions.",
        correctIndex: Int = 1,
        optionsJson: String = """["worsening", "reducing", "measuring", "ignoring"]""",
        explanationsJson: String = """["Sai: mang nghĩa trái ngược.", "Đúng: mitigate = giảm nhẹ.", "Sai: nghĩa là đo lường.", "Sai: nghĩa là phớt lờ."]""",
        evidenceSentenceIdx: String = "1",
        passageId: String = """"p_01"""",
        orderingSegmentsJson: String = """["a. Hi Lan, have you read the climate notice?", "b. Yes, the clean-up starts at 7 a.m. this Sunday.", "c. Great, I will bring gloves and reusable bags."]"""
    ): String = """
        {
          "schemaVersion": $schemaVersion,
          "packId": "test_pack_v1",
          "title": "Gói kiểm thử LexiVACT",
          "phase": "SHARED",
          "vocab": [
            {
              "id": "v_01",
              "word": "measures",
              "pos": "n",
              "ipa": "/ˈmeʒ.əz/",
              "meaningVi": "biện pháp",
              "theme": "Environment & Climate",
              "cefrLevel": "B2",
              "wordFamily": ["measure (v/n)", "measurable (adj)"],
              "collocations": ["take urgent measures", "protective measures"],
              "synonyms": ["steps", "actions"],
              "antonyms": ["inaction"],
              "clozeSentence": "$clozeSentence",
              "clozeAnswer": "measures",
              "exampleVi": "Chính phủ phải thực hiện các biện pháp khẩn cấp để cắt giảm khí thải carbon.",
              "spellingTrapNote": "Dễ gõ dư chữ s thành meassures."
            }$extraVocabJson
          ],
          "grammarModules": [
            {
              "id": "g_01",
              "orderIndex": 1,
              "title": "Hòa hợp chủ ngữ – động từ",
              "coreIdeaVi": "Động từ chia theo danh từ trung tâm của chủ ngữ, không chia theo danh từ đứng sau giới từ.",
              "formulaAndSignals": ["The number of + N(pl) + V(sg)", "A number of + N(pl) + V(pl)"],
              "trapMatrix": [
                {
                  "signal": "A/The number of + N số nhiều",
                  "commonMistake": "Dùng động từ số nhiều cho 'The number of'",
                  "reason": "Nhầm danh từ số nhiều sau 'of' là chủ ngữ chính",
                  "rule": "'The number' là chủ ngữ số ít nên động từ chia số ít",
                  "contrastExample": "The number of applicants IS rising. / A number of applicants ARE waiting.",
                  "selfCheck": "The number of electric buses ____ doubled since 2024. (has/have)"
                }
              ],
              "starterQuestionCount": 12,
              "advancedQuestionCount": 8,
              "phase": "VACT"
            }
          ],
          "passages": [
            {
              "id": "p_01",
              "title": "Urban Green Corridors",
              "phase": "VACT",
              "cefrLevel": "B2",
              "textType": "ARTICLE",
              "paragraphs": [
                "Cities across Southeast Asia are expanding tree-lined corridors. These shaded routes mitigate heat island effects during peak summer.",
                "Local planners also combine rain gardens with permeable pavements. As a result, flash flooding decreases significantly."
              ],
              "wordCount": 34
            }
          ],
          "questions": [
            {
              "id": "q_err_01",
              "type": "VACT_ERROR_ID",
              "phase": "VACT",
              "moduleId": "g_01",
              "difficulty": "STARTER",
              "prompt": "The number of students enrolling in online coding courses have risen sharply this year.",
              "segments": ["The number of", "enrolling in", "have risen", "this year"],
              "options": ["The number of", "enrolling in", "have risen", "this year"],
              "correctIndex": 2,
              "optionExplanations": [
                "Đúng ngữ pháp: cụm mở đầu chủ ngữ.",
                "Đúng ngữ pháp: rút gọn mệnh đề quan hệ chủ động.",
                "Sai: chủ ngữ là 'The number' nên phải sửa thành 'has risen'.",
                "Đúng ngữ pháp: trạng ngữ thời gian phù hợp thì hiện tại hoàn thành."
              ],
              "trapTag": "SUBJECT_VERB_AGREEMENT"
            },
            {
              "id": "q_read_01",
              "type": "VACT_READING",
              "phase": "VACT",
              "passageId": $passageId,
              "difficulty": "STARTER",
              "prompt": "The word 'mitigate' in paragraph 1 is closest in meaning to:",
              "options": $optionsJson,
              "correctIndex": $correctIndex,
              "optionExplanations": $explanationsJson,
              "trapTag": "VOCAB_IN_CONTEXT",
              "evidenceSentenceIdx": $evidenceSentenceIdx,
              "sourceLabel": "Đoạn 1 • Nghĩa từ trong bài"
            },
            {
              "id": "q_ord_01",
              "type": "THPT_ORDERING",
              "phase": "THPTQG",
              "difficulty": "STARTER",
              "prompt": "Mark the letter A, B, C, or D to indicate the best arrangement of utterances.",
              "segments": $orderingSegmentsJson,
              "options": ["a-b-c", "b-a-c", "c-a-b", "a-c-b"],
              "correctIndex": 0,
              "optionExplanations": [
                "Đúng: a mở đầu câu hỏi, b trả lời trực tiếp, c chốt hành động.",
                "Sai: b trả lời trước khi có câu hỏi.",
                "Sai: c phản hồi 'Great' khi chưa có thông tin giờ.",
                "Sai: c chen vào trước lời giải thích b."
              ],
              "trapTag": "DISCOURSE_COHESION"
            }$extraQuestionJson
          ],
          "mockExams": [
            {
              "id": "m_01",
              "title": "Đề kiểm thử mẫu",
              "phase": "VACT",
              "durationMinutes": 35,
              "questionIds": ["q_err_01", "q_read_01"],
              "description": "Đề kiểm thử tối thiểu."
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parseValidFullPack_succeeds() {
        val result = PackValidator.parseAndValidate(validFullPackJson())
        assertTrue("Expected success but got: ${result.exceptionOrNull()?.message}", result.isSuccess)
        val pack = result.getOrThrow()
        assertEquals(1, pack.schemaVersion)
        assertEquals("test_pack_v1", pack.packId)
        assertEquals(ExamPhase.SHARED, pack.phase)
        assertEquals(1, pack.vocab.size)
        assertEquals(1, pack.grammarModules.size)
        assertEquals(1, pack.grammarModules[0].trapMatrix.size)
        assertEquals(1, pack.passages.size)
        assertEquals(3, pack.questions.size)
        assertEquals(QuestionType.VACT_ERROR_ID, pack.questions[0].type)
        assertEquals(QuestionType.THPT_ORDERING, pack.questions[2].type)
        assertEquals(3, pack.questions[2].segments.size)
        assertEquals(1, pack.mockExams.size)
    }

    @Test
    fun parseMarkdownFencedAndBomJson_succeeds() {
        val fenced = "\uFEFF```json\r\n${validFullPackJson()}\r\n```\r\n"
        val result = PackValidator.parseAndValidate(fenced)
        assertTrue("Expected fenced JSON success but got: ${result.exceptionOrNull()?.message}", result.isSuccess)
        assertEquals("test_pack_v1", result.getOrThrow().packId)
    }

    @Test
    fun stripMarkdownFences_leavesPlainJsonUntouched() {
        val plain = """{"schemaVersion":1}"""
        assertEquals(plain, PackValidator.stripMarkdownFences("  $plain  "))
    }

    @Test
    fun rejectWrongSchemaVersion_withVietnameseError() {
        val result = PackValidator.parseAndValidate(validFullPackJson(schemaVersion = 2))
        assertTrue(result.isFailure)
        val msg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected Vietnamese schemaVersion error, got: $msg", msg.contains("schemaVersion") && msg.contains("không"))
    }

    @Test
    fun rejectCorrectIndexOutOfRange() {
        val resHigh = PackValidator.parseAndValidate(validFullPackJson(correctIndex = 4))
        assertTrue(resHigh.isFailure)
        assertTrue(resHigh.exceptionOrNull()?.message.orEmpty().contains("correctIndex"))

        val resLow = PackValidator.parseAndValidate(validFullPackJson(correctIndex = -1))
        assertTrue(resLow.isFailure)
        assertTrue(resLow.exceptionOrNull()?.message.orEmpty().contains("correctIndex"))
    }

    @Test
    fun rejectOptionsSizeNotFour() {
        val result = PackValidator.parseAndValidate(
            validFullPackJson(optionsJson = """["a", "b", "c"]""")
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("4 phương án"))
    }

    @Test
    fun rejectOptionExplanationsSizeNotFour() {
        val result = PackValidator.parseAndValidate(
            validFullPackJson(explanationsJson = """["only one", "only two"]""")
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("4 giải thích"))
    }

    @Test
    fun rejectDuplicateQuestionId() {
        val dupQ = """,
            {
              "id": "q_err_01",
              "type": "VACT_WORD_CHOICE",
              "phase": "VACT",
              "prompt": "Duplicate question?",
              "options": ["A", "B", "C", "D"],
              "correctIndex": 0,
              "optionExplanations": ["Đúng", "Sai", "Sai", "Sai"],
              "trapTag": "DUP_TEST"
            }
        """.trimIndent()
        val result = PackValidator.parseAndValidate(validFullPackJson(extraQuestionJson = dupQ))
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("trùng question.id"))
    }

    @Test
    fun rejectDuplicateVocabId() {
        val dupV = """,
            {
              "id": "v_01",
              "word": "mitigate",
              "pos": "v",
              "ipa": "/ˈmɪt.ɪ.ɡeɪt/",
              "meaningVi": "giảm nhẹ",
              "theme": "Environment & Climate",
              "cefrLevel": "B2",
              "clozeSentence": "Trees help ____ urban heat.",
              "clozeAnswer": "mitigate"
            }
        """.trimIndent()
        val result = PackValidator.parseAndValidate(validFullPackJson(extraVocabJson = dupV))
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("trùng vocab.id"))
    }

    @Test
    fun rejectEvidenceSentenceIdxOutOfBounds() {
        val resHigh = PackValidator.parseAndValidate(validFullPackJson(evidenceSentenceIdx = "4"))
        assertTrue(resHigh.isFailure)
        assertTrue(resHigh.exceptionOrNull()?.message.orEmpty().contains("evidenceSentenceIdx"))

        val resNeg = PackValidator.parseAndValidate(validFullPackJson(evidenceSentenceIdx = "-1"))
        assertTrue(resNeg.isFailure)
        assertTrue(resNeg.exceptionOrNull()?.message.orEmpty().contains("evidenceSentenceIdx"))
    }

    @Test
    fun rejectEvidenceSentenceIdxWithoutPassageId() {
        val result = PackValidator.parseAndValidate(validFullPackJson(passageId = "null"))
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("passageId"))
    }

    @Test
    fun rejectClozeSentenceMissingBlank() {
        val result = PackValidator.parseAndValidate(
            validFullPackJson(clozeSentence = "Governments must take urgent measures to curb carbon emissions.")
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("____"))
    }

    @Test
    fun rejectOrderingWithTooFewSegments() {
        val result = PackValidator.parseAndValidate(
            validFullPackJson(orderingSegmentsJson = """["a. Only one.", "b. Only two."]""")
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("THPT_ORDERING"))
    }

    @Test
    fun rejectMalformedAndBlankJson_withVietnameseError() {
        val resBlank = PackValidator.parseAndValidate("   ")
        assertTrue(resBlank.isFailure)
        assertTrue(resBlank.exceptionOrNull()?.message.orEmpty().contains("trống"))

        val resBad = PackValidator.parseAndValidate("{not valid json")
        assertTrue(resBad.isFailure)
        assertTrue(resBad.exceptionOrNull()?.message.orEmpty().contains("không hợp lệ"))
    }

    @Test
    fun generateSamplePackJson_roundTripsCleanly() {
        val sampleJson = PackValidator.generateSamplePackJson()
        val parsed = PackValidator.parseAndValidate(sampleJson)
        assertTrue("Sample pack failed validation: ${parsed.exceptionOrNull()?.message}", parsed.isSuccess)
        val pack = parsed.getOrThrow()
        assertEquals(1, pack.schemaVersion)
        assertTrue(pack.vocab.isNotEmpty())
        assertTrue(pack.grammarModules.isNotEmpty())
        assertTrue(pack.passages.isNotEmpty())
        assertTrue(pack.questions.size >= 3)
        assertTrue(pack.mockExams.isNotEmpty())
    }

    @Test
    fun parseAndValidateGlossary_acceptsValidAndRejectsInvalid() {
        val validGlossary = """
            ```json
            {
              "schemaVersion": 1,
              "license": "CC-BY-SA-4.0",
              "attribution": "Wiktionary contributors via Kaikki.org",
              "entries": [
                {
                  "lemma": "mitigate",
                  "pos": "v",
                  "ipa": "/ˈmɪt.ɪ.ɡeɪt/",
                  "meaningVi": "giảm nhẹ, làm dịu bớt",
                  "cefrLevel": "B2"
                }
              ]
            }
            ```
        """.trimIndent()
        val ok = PackValidator.parseAndValidateGlossary(validGlossary)
        assertTrue("Expected valid glossary, got: ${ok.exceptionOrNull()?.message}", ok.isSuccess)
        assertEquals(1, ok.getOrThrow().entries.size)

        val missingAttr = """{"schemaVersion":1,"license":"CC-BY-SA-4.0","attribution":"","entries":[{"lemma":"go","pos":"v","ipa":"/ɡəʊ/","meaningVi":"đi"}]}"""
        val resAttr = PackValidator.parseAndValidateGlossary(missingAttr)
        assertTrue(resAttr.isFailure)
        assertTrue(resAttr.exceptionOrNull()?.message.orEmpty().contains("attribution"))

        val badEntry = """{"schemaVersion":1,"license":"CC-BY-SA-4.0","attribution":"Kaikki","entries":[{"lemma":"go","pos":"v","ipa":"","meaningVi":"đi"}]}"""
        val resEntry = PackValidator.parseAndValidateGlossary(badEntry)
        assertTrue(resEntry.isFailure)
        assertTrue(resEntry.exceptionOrNull()?.message.orEmpty().contains("ipa"))

        val dupEntry = """{"schemaVersion":1,"license":"CC-BY-SA-4.0","attribution":"Kaikki","entries":[{"lemma":"Go","pos":"v","ipa":"/ɡəʊ/","meaningVi":"đi"},{"lemma":"go","pos":"v","ipa":"/ɡəʊ/","meaningVi":"rời đi"}]}"""
        val resDup = PackValidator.parseAndValidateGlossary(dupEntry)
        assertTrue(resDup.isFailure)
        assertTrue(resDup.exceptionOrNull()?.message.orEmpty().contains("trùng"))
    }

    @Test
    fun rejectReadingQuestionWithoutPassageId() {
        val vactReadingNoPassage = """,
            {
              "id": "q_read_no_p",
              "type": "VACT_READING",
              "phase": "VACT",
              "prompt": "What is the main idea?",
              "options": ["A", "B", "C", "D"],
              "correctIndex": 0,
              "optionExplanations": ["Đúng", "Sai", "Sai", "Sai"],
              "trapTag": "MAIN_IDEA"
            }
        """.trimIndent()
        val resVact = PackValidator.parseAndValidate(validFullPackJson(extraQuestionJson = vactReadingNoPassage))
        assertTrue(resVact.isFailure)
        val vactMsg = resVact.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected VACT_READING passageId error, got: $vactMsg", vactMsg.contains("VACT_READING") && vactMsg.contains("passageId"))

        val thptReadingBlankPassage = """,
            {
              "id": "q_thpt_read_blank_p",
              "type": "THPT_READING",
              "phase": "THPTQG",
              "passageId": "   ",
              "prompt": "Which of the following is NOT mentioned?",
              "options": ["A", "B", "C", "D"],
              "correctIndex": 1,
              "optionExplanations": ["Sai", "Đúng", "Sai", "Sai"],
              "trapTag": "NOT_MENTIONED"
            }
        """.trimIndent()
        val resThpt = PackValidator.parseAndValidate(validFullPackJson(extraQuestionJson = thptReadingBlankPassage))
        assertTrue(resThpt.isFailure)
        val thptMsg = resThpt.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected THPT_READING passageId error, got: $thptMsg", thptMsg.contains("THPT_READING") && thptMsg.contains("passageId"))
    }

    @Test
    fun vocabWordPosUniqueness_allowsHomographsAndRejectsDuplicatePair() {
        val homograph = """,
            {
              "id": "v_02",
              "word": "Measures",
              "pos": "v",
              "ipa": "/ˈmeʒ.əz/",
              "meaningVi": "đo lường",
              "theme": "Science & Research",
              "cefrLevel": "B1",
              "clozeSentence": "This sensor ____ air humidity continuously.",
              "clozeAnswer": "measures"
            }
        """.trimIndent()
        val okHomograph = PackValidator.parseAndValidate(validFullPackJson(extraVocabJson = homograph))
        assertTrue("Expected homograph with different POS to pass, got: ${okHomograph.exceptionOrNull()?.message}", okHomograph.isSuccess)

        val dupPair = """,
            {
              "id": "v_03",
              "word": "MEASURES",
              "pos": "N",
              "ipa": "/ˈmeʒ.əz/",
              "meaningVi": "giải pháp",
              "theme": "Environment & Climate",
              "cefrLevel": "B2",
              "clozeSentence": "We need strict ____ today.",
              "clozeAnswer": "measures"
            }
        """.trimIndent()
        val resDup = PackValidator.parseAndValidate(validFullPackJson(extraVocabJson = dupPair))
        assertTrue(resDup.isFailure)
        assertTrue(resDup.exceptionOrNull()?.message.orEmpty().contains("trùng từ vựng"))
    }
}
