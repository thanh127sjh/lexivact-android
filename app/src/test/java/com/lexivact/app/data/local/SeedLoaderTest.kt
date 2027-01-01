package com.lexivact.app.data.local

import com.lexivact.app.domain.diagnostic.CefrStartBand
import com.lexivact.app.domain.diagnostic.MasteryTier
import com.lexivact.app.domain.diagnostic.ReadingStartTier
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeedLoaderTest {

    @Test
    fun initialLoadPopulatesAllTablesAndSetsMetadata() = runTest {
        val store = FakeSeedPersistencePort()
        val loader = SeedLoader(store)

        val result = loader.syncIfNeeded(manifestJson(seedVersion = 1)) { fileName ->
            when (fileName) {
                "pack_core_v1.json" -> packV1Json()
                "offline_glossary_v1.json" -> glossaryV1Json()
                else -> error("Unexpected asset: $fileName")
            }
        }

        assertFalse(result.skipped)
        assertEquals(1, result.appliedVersion)
        assertEquals(1, result.targetVersion)
        assertEquals(1, store.getAppliedSeedVersion())
        assertEquals(1, result.vocabUpserted)
        assertEquals(1, result.grammarUpserted)
        assertEquals(1, result.passagesUpserted)
        assertEquals(2, result.questionsUpserted)
        assertEquals(1, result.mockExamsUpserted)
        assertEquals(2, result.glossaryUpserted)
        assertEquals(0, result.preservedNonSeedCount)

        assertEquals(1, store.vocabItems.size)
        assertEquals("SEED", store.vocabItems["v_001"]?.source)
        assertEquals(1, store.grammarModules.size)
        assertEquals(MasteryTier.RUSTY.name, store.grammarModules["g_001"]?.masteryTier)
        assertEquals(1, store.passages.size)
        assertEquals(2, store.questions.size)
        assertEquals(1, store.mockExams.size)
        assertEquals(2, store.glossary.size)
        assertNotNull(store.glossary["mitigate" to "v"])

        val profile = store.userProfile
        assertNotNull(profile)
        assertEquals(1, profile?.appliedSeedVersion)
        assertEquals("CC-BY-SA-4.0", profile?.glossaryLicense)
        assertTrue(profile?.glossaryAttribution?.contains("Kaikki") == true)
    }

    @Test
    fun sameSeedVersionIsNoOpAndDoesNotReadAssets() = runTest {
        val store = FakeSeedPersistencePort()
        val loader = SeedLoader(store)

        loader.syncIfNeeded(manifestJson(seedVersion = 1)) { fileName ->
            when (fileName) {
                "pack_core_v1.json" -> packV1Json()
                "offline_glossary_v1.json" -> glossaryV1Json()
                else -> error("Unexpected asset: $fileName")
            }
        }

        var assetReadCount = 0
        val secondResult = loader.syncIfNeeded(manifestJson(seedVersion = 1)) {
            assetReadCount++
            error("Should not read assets when seedVersion is unchanged")
        }

        assertTrue(secondResult.skipped)
        assertEquals(1, secondResult.appliedVersion)
        assertEquals(1, secondResult.targetVersion)
        assertEquals(0, assetReadCount)
        assertEquals(1, store.transactionCount)
    }

    @Test
    fun upgradeFromV1ToV2PreservesUserProgressAndNonSeedRows() = runTest {
        val store = FakeSeedPersistencePort()
        val loader = SeedLoader(store)

        // Seed v1
        loader.syncIfNeeded(manifestJson(seedVersion = 1)) { fileName ->
            when (fileName) {
                "pack_core_v1.json" -> packV1Json()
                "offline_glossary_v1.json" -> glossaryV1Json()
                else -> error("Unexpected asset: $fileName")
            }
        }

        // Simulate user profile edits & progress across all protected tables
        val profileBefore = store.userProfile!!.copy(
            onboardingCompleted = true,
            currentPhase = "THPTQG",
            vactExamEpochDay = 20900L,
            dailyNewVocabTarget = 22,
            currentStreak = 14,
            longestStreak = 21,
            diagnosticBaselineOutOf30 = 19,
            vocabStartBand = CefrStartBand.B1_PLUS_MIXED.name,
            readingStartTier = ReadingStartTier.STANDARD_VACT_B2.name
        )
        store.userProfile = profileBefore

        val srsState = VocabSrsStateEntity(
            vocabId = "v_001",
            easeFactor = 2.65,
            intervalDays = 14,
            repetitions = 3,
            lapses = 1,
            dueEpochDay = 20850L,
            lastTypingAccuracy = 0.94f,
            lastReviewedEpochDay = 20836L
        )
        store.srsStates["v_001"] = srsState

        val errorLog = ErrorLogEntity(
            questionId = "q_err_001",
            selectedOptionIndex = 0,
            trapTag = "SUBJECT_VERB_AGREEMENT",
            stage = 2,
            nextReviewEpochDay = 20843L,
            resolved = false,
            wrongCount = 2,
            lastAttemptEpochDay = 20836L
        )
        store.errorLogs["q_err_001"] = errorLog

        val mockAttempt = MockAttemptEntity(
            id = "att_001",
            examId = "mock_001",
            phase = "VACT",
            rawCorrect = 24,
            totalQuestions = 30,
            scaledScore = 242.5,
            maxScaledScore = 300.0,
            completedAtEpochMs = 1_798_700_000_000L
        )
        store.mockAttempts["att_001"] = mockAttempt

        val dailyLog = DailyStudyLogEntity(
            epochDay = 20836L,
            studyMinutes = 85,
            vocabBlockDone = true,
            grammarBlockDone = true,
            readingBlockDone = true,
            vocabTypedCount = 42,
            drillAnsweredCount = 15,
            drillCorrectCount = 13,
            errorReviewedCount = 4
        )
        store.dailyStudyLogs[20836L] = dailyLog

        // User already has diagnostic progress on SEED grammar module g_001 & read passage p_001
        store.grammarModules["g_001"] = store.grammarModules["g_001"]!!.copy(
            masteryTier = MasteryTier.GAP.name,
            practiceCorrect = 9,
            practiceTotal = 12,
            mastered = false
        )
        store.passages["p_001"] = store.passages["p_001"]!!.copy(
            completed = true,
            lastReadEpochDay = 20836L
        )

        // Add CUSTOM, READING, and AI records (including ID collisions with v2 seed!)
        val customVocab = VocabItemEntity(
            id = "custom_v_001",
            word = "resilience",
            pos = "n",
            ipa = "/rɪˈzɪl.jəns/",
            meaningVi = "sự bền bỉ",
            clozeSentence = "Her ____ inspired the team.",
            clozeAnswer = "resilience",
            source = ContentSources.CUSTOM,
            createdAtEpochMs = 1_798_000_000_000L
        )
        val readingVocab = VocabItemEntity(
            id = "v_collision_reading",
            word = "corridor",
            pos = "n",
            ipa = "/ˈkɒr.ɪ.dɔːr/",
            meaningVi = "hành lang (tự lưu)",
            clozeSentence = "Shaded green ____ lower urban heat.",
            clozeAnswer = "corridor",
            source = ContentSources.READING,
            createdAtEpochMs = 1_798_100_000_000L
        )
        val aiQuestion = QuestionEntity(
            id = "q_collision_ai",
            type = "VACT_WORD_CHOICE",
            phase = "VACT",
            prompt = "My AI-generated question must survive upgrade",
            optionsJson = """["a","b","c","d"]""",
            correctIndex = 1,
            optionExplanationsJson = """["e1","e2","e3","e4"]""",
            trapTag = "COLLOCATION",
            source = ContentSources.AI
        )
        val customExam = MockExamEntity(
            id = "mock_custom_001",
            title = "Đề tự tạo",
            phase = "VACT",
            durationMinutes = 30,
            questionIdsJson = """["q_collision_ai"]""",
            source = ContentSources.CUSTOM
        )
        store.vocabItems[customVocab.id] = customVocab
        store.vocabItems[readingVocab.id] = readingVocab
        store.questions[aiQuestion.id] = aiQuestion
        store.mockExams[customExam.id] = customExam

        // Upgrade to seedVersion = 2
        val result = loader.syncIfNeeded(manifestJson(seedVersion = 2)) { fileName ->
            when (fileName) {
                "pack_core_v1.json" -> packV2Json()
                "offline_glossary_v1.json" -> glossaryV2Json()
                else -> error("Unexpected asset: $fileName")
            }
        }

        assertFalse(result.skipped)
        assertEquals(2, result.appliedVersion)
        assertEquals(2, store.getAppliedSeedVersion())
        assertEquals(2, result.preservedNonSeedCount) // v_collision_reading + q_collision_ai

        // SEED rows updated and new rows inserted
        assertEquals("biện pháp hiệu quả", store.vocabItems["v_001"]?.meaningVi)
        assertNotNull(store.vocabItems["v_002"])
        assertEquals("Hòa hợp chủ ngữ – động từ (cập nhật v2)", store.grammarModules["g_001"]?.title)
        assertEquals("Urban Green Corridors v2", store.passages["p_001"]?.title)
        assertNotNull(store.glossary["resilient" to "adj"])

        // Diagnostic/drill progress inside SEED grammar module & passage read state preserved
        val upgradedGrammar = store.grammarModules["g_001"]!!
        assertEquals(MasteryTier.GAP.name, upgradedGrammar.masteryTier)
        assertEquals(9, upgradedGrammar.practiceCorrect)
        assertEquals(12, upgradedGrammar.practiceTotal)
        assertFalse(upgradedGrammar.mastered)

        val upgradedPassage = store.passages["p_001"]!!
        assertTrue(upgradedPassage.completed)
        assertEquals(20836L, upgradedPassage.lastReadEpochDay)

        // All CUSTOM / READING / AI rows 100% untouched (even on ID collision)
        assertEquals(customVocab, store.vocabItems["custom_v_001"])
        assertEquals(readingVocab, store.vocabItems["v_collision_reading"])
        assertEquals(aiQuestion, store.questions["q_collision_ai"])
        assertEquals(customExam, store.mockExams["mock_custom_001"])

        // All protected user tables 100% untouched except seed metadata
        assertEquals(
            profileBefore.copy(
                appliedSeedVersion = 2,
                glossaryLicense = "CC-BY-SA-4.0",
                glossaryAttribution = "Wiktionary via Kaikki v2",
                updatedAtEpochMs = store.userProfile!!.updatedAtEpochMs
            ),
            store.userProfile
        )
        assertEquals(srsState, store.srsStates["v_001"])
        assertEquals(errorLog, store.errorLogs["q_err_001"])
        assertEquals(mockAttempt, store.mockAttempts["att_001"])
        assertEquals(dailyLog, store.dailyStudyLogs[20836L])
    }

    @Test
    fun invalidPackFailsAtomicallyWithoutMutatingDatabase() = runTest {
        val store = FakeSeedPersistencePort()
        val loader = SeedLoader(store)

        val exception = runCatching {
            loader.syncIfNeeded(manifestJson(seedVersion = 1)) { fileName ->
                when (fileName) {
                    "pack_core_v1.json" -> """{"schemaVersion": 1, "packId": "broken", "title": "Broken", "phase": "VACT", "questions": [{"id": "q1", "type": "VACT_WORD_CHOICE", "prompt": "Test?", "options": ["a","b","c","d"], "correctIndex": 9, "optionExplanations": ["1","2","3","4"], "trapTag": "T"}]}"""
                    "offline_glossary_v1.json" -> glossaryV1Json()
                    else -> error("Unexpected asset: $fileName")
                }
            }
        }.exceptionOrNull()

        assertNotNull(exception)
        assertTrue(exception!!.message!!.contains("correctIndex"))
        assertEquals(0, store.transactionCount)
        assertEquals(0, store.getAppliedSeedVersion())
        assertTrue(store.vocabItems.isEmpty())
        assertTrue(store.glossary.isEmpty())
    }

    private fun manifestJson(seedVersion: Int): String = """
        {
          "schemaVersion": 1,
          "seedVersion": $seedVersion,
          "glossaryFile": "offline_glossary_v1.json",
          "packs": [
            { "packId": "pack_core_v1", "fileName": "pack_core_v1.json", "phase": "VACT" }
          ]
        }
    """.trimIndent()

    private fun glossaryV1Json(): String = """
        {
          "schemaVersion": 1,
          "license": "CC-BY-SA-4.0",
          "attribution": "Wiktionary via Kaikki",
          "entries": [
            { "lemma": "Mitigate", "pos": "V", "ipa": "/ˈmɪt.ɪ.ɡeɪt/", "meaningVi": "giảm nhẹ", "cefrLevel": "B2" },
            { "lemma": "measure", "pos": "n", "ipa": "/ˈmeʒ.ər/", "meaningVi": "biện pháp", "cefrLevel": "B1" }
          ]
        }
    """.trimIndent()

    private fun glossaryV2Json(): String = """
        {
          "schemaVersion": 1,
          "license": "CC-BY-SA-4.0",
          "attribution": "Wiktionary via Kaikki v2",
          "entries": [
            { "lemma": "mitigate", "pos": "v", "ipa": "/ˈmɪt.ɪ.ɡeɪt/", "meaningVi": "giảm nhẹ, xoa dịu", "cefrLevel": "B2" },
            { "lemma": "resilient", "pos": "adj", "ipa": "/rɪˈzɪl.jənt/", "meaningVi": "kiên cường", "cefrLevel": "B2" }
          ]
        }
    """.trimIndent()

    private fun packV1Json(): String = """
        {
          "schemaVersion": 1,
          "packId": "pack_core_v1",
          "title": "Core Pack V1",
          "phase": "VACT",
          "vocab": [
            {
              "id": "v_001",
              "word": "measures",
              "pos": "n",
              "ipa": "/ˈmeʒ.əz/",
              "meaningVi": "biện pháp",
              "theme": "Environment",
              "cefrLevel": "B2",
              "wordFamily": ["measure (v/n)"],
              "collocations": ["take urgent measures"],
              "synonyms": ["steps"],
              "antonyms": ["inaction"],
              "clozeSentence": "Cities must take ____ to cut emissions.",
              "clozeAnswer": "measures"
            }
          ],
          "grammarModules": [
            {
              "id": "g_001",
              "orderIndex": 1,
              "title": "Hòa hợp chủ ngữ – động từ",
              "coreIdeaVi": "Động từ chia theo danh từ trung tâm.",
              "formulaAndSignals": ["The number of + N(pl) + V(sg)"],
              "trapMatrix": [
                {
                  "signal": "The number of",
                  "commonMistake": "Chia V số nhiều",
                  "reason": "Nhầm N sau of",
                  "rule": "Chủ ngữ là The number",
                  "contrastExample": "The number of cars IS high.",
                  "selfCheck": "The number of buses ____ doubled."
                }
              ],
              "phase": "VACT"
            }
          ],
          "passages": [
            {
              "id": "p_001",
              "title": "Urban Green Corridors",
              "phase": "VACT",
              "cefrLevel": "B2",
              "textType": "ARTICLE",
              "paragraphs": [
                "Cities are planting shaded corridors. These corridors mitigate urban heat."
              ],
              "wordCount": 11
            }
          ],
          "questions": [
            {
              "id": "q_err_001",
              "type": "VACT_ERROR_ID",
              "phase": "VACT",
              "moduleId": "g_001",
              "prompt": "The number of buses have increased.",
              "segments": ["The number of", "buses", "have increased", "today"],
              "options": ["The number of", "buses", "have increased", "today"],
              "correctIndex": 2,
              "optionExplanations": ["ok", "ok", "must be has increased", "ok"],
              "trapTag": "SUBJECT_VERB_AGREEMENT"
            },
            {
              "id": "q_read_001",
              "type": "VACT_READING",
              "phase": "VACT",
              "passageId": "p_001",
              "prompt": "What does mitigate mean?",
              "options": ["worsen", "reduce", "ignore", "build"],
              "correctIndex": 1,
              "optionExplanations": ["opposite", "correct", "wrong", "wrong"],
              "trapTag": "VOCAB_IN_CONTEXT",
              "evidenceSentenceIdx": 1
            }
          ],
          "mockExams": [
            {
              "id": "mock_001",
              "title": "V-ACT Mini Mock 1",
              "phase": "VACT",
              "durationMinutes": 20,
              "questionIds": ["q_err_001", "q_read_001"]
            }
          ]
        }
    """.trimIndent()

    private fun packV2Json(): String = """
        {
          "schemaVersion": 1,
          "packId": "pack_core_v1",
          "title": "Core Pack V2",
          "phase": "VACT",
          "vocab": [
            {
              "id": "v_001",
              "word": "measures",
              "pos": "n",
              "ipa": "/ˈmeʒ.əz/",
              "meaningVi": "biện pháp hiệu quả",
              "theme": "Environment",
              "cefrLevel": "B2",
              "clozeSentence": "Cities must take ____ to cut emissions.",
              "clozeAnswer": "measures"
            },
            {
              "id": "v_002",
              "word": "mitigate",
              "pos": "v",
              "ipa": "/ˈmɪt.ɪ.ɡeɪt/",
              "meaningVi": "giảm nhẹ",
              "theme": "Environment",
              "cefrLevel": "B2",
              "clozeSentence": "Trees help ____ urban heat.",
              "clozeAnswer": "mitigate"
            },
            {
              "id": "v_collision_reading",
              "word": "corridor",
              "pos": "n",
              "ipa": "/ˈkɒr.ɪ.dɔːr/",
              "meaningVi": "SEED overwrite attempt",
              "theme": "Environment",
              "cefrLevel": "B2",
              "clozeSentence": "A green ____ cools the street.",
              "clozeAnswer": "corridor"
            }
          ],
          "grammarModules": [
            {
              "id": "g_001",
              "orderIndex": 1,
              "title": "Hòa hợp chủ ngữ – động từ (cập nhật v2)",
              "coreIdeaVi": "Động từ chia theo danh từ trung tâm (mở rộng v2).",
              "formulaAndSignals": ["The number of + N(pl) + V(sg)", "A number of + N(pl) + V(pl)"],
              "trapMatrix": [
                {
                  "signal": "The number of",
                  "commonMistake": "Chia V số nhiều",
                  "reason": "Nhầm N sau of",
                  "rule": "Chủ ngữ là The number",
                  "contrastExample": "The number of cars IS high.",
                  "selfCheck": "The number of buses ____ doubled."
                }
              ],
              "phase": "VACT"
            }
          ],
          "passages": [
            {
              "id": "p_001",
              "title": "Urban Green Corridors v2",
              "phase": "VACT",
              "cefrLevel": "B2",
              "textType": "ARTICLE",
              "paragraphs": [
                "Cities are planting shaded corridors. These corridors mitigate urban heat significantly."
              ],
              "wordCount": 12
            }
          ],
          "questions": [
            {
              "id": "q_collision_ai",
              "type": "VACT_WORD_CHOICE",
              "phase": "VACT",
              "prompt": "SEED overwrite attempt on AI question",
              "options": ["x","y","z","w"],
              "correctIndex": 0,
              "optionExplanations": ["e1","e2","e3","e4"],
              "trapTag": "SEED_TAG"
            }
          ],
          "mockExams": []
        }
    """.trimIndent()

    private class FakeSeedPersistencePort : SeedPersistencePort {
        var userProfile: UserProfileEntity? = null
        val vocabItems = linkedMapOf<String, VocabItemEntity>()
        val srsStates = linkedMapOf<String, VocabSrsStateEntity>()
        val grammarModules = linkedMapOf<String, GrammarModuleEntity>()
        val passages = linkedMapOf<String, ReadingPassageEntity>()
        val questions = linkedMapOf<String, QuestionEntity>()
        val errorLogs = linkedMapOf<String, ErrorLogEntity>()
        val mockExams = linkedMapOf<String, MockExamEntity>()
        val mockAttempts = linkedMapOf<String, MockAttemptEntity>()
        val dailyStudyLogs = linkedMapOf<Long, DailyStudyLogEntity>()
        val glossary = linkedMapOf<Pair<String, String>, OfflineGlossaryEntity>()
        var transactionCount = 0

        override suspend fun getAppliedSeedVersion(): Int =
            userProfile?.appliedSeedVersion ?: 0

        override suspend fun <T> runInTransaction(block: suspend () -> T): T {
            transactionCount++
            return block()
        }

        override suspend fun getVocabSources(): Map<String, String> =
            vocabItems.mapValues { it.value.source }

        override suspend fun getVocabCreatedAt(ids: Set<String>): Map<String, Long> =
            vocabItems.filterKeys { it in ids }.mapValues { it.value.createdAtEpochMs }

        override suspend fun upsertVocab(items: List<VocabItemEntity>) {
            items.forEach { vocabItems[it.id] = it }
        }

        override suspend fun getGrammarModules(): Map<String, GrammarModuleEntity> =
            grammarModules.toMap()

        override suspend fun upsertGrammarModules(modules: List<GrammarModuleEntity>) {
            modules.forEach { grammarModules[it.id] = it }
        }

        override suspend fun getReadingPassages(): Map<String, ReadingPassageEntity> =
            passages.toMap()

        override suspend fun upsertReadingPassages(passages: List<ReadingPassageEntity>) {
            passages.forEach { this.passages[it.id] = it }
        }

        override suspend fun getQuestionSources(): Map<String, String> =
            questions.mapValues { it.value.source }

        override suspend fun upsertQuestions(questions: List<QuestionEntity>) {
            questions.forEach { this.questions[it.id] = it }
        }

        override suspend fun getMockExamSources(): Map<String, String> =
            mockExams.mapValues { it.value.source }

        override suspend fun upsertMockExams(exams: List<MockExamEntity>) {
            exams.forEach { mockExams[it.id] = it }
        }

        override suspend fun upsertGlossary(entries: List<OfflineGlossaryEntity>) {
            entries.forEach { glossary[it.lemma to it.pos] = it }
        }

        override suspend fun updateSeedMetadata(
            seedVersion: Int,
            glossaryLicense: String,
            glossaryAttribution: String,
            updatedAtEpochMs: Long
        ) {
            val existing = userProfile
            userProfile = existing?.copy(
                appliedSeedVersion = seedVersion,
                glossaryLicense = glossaryLicense,
                glossaryAttribution = glossaryAttribution,
                updatedAtEpochMs = updatedAtEpochMs
            ) ?: UserProfileEntity(
                id = 1,
                appliedSeedVersion = seedVersion,
                glossaryLicense = glossaryLicense,
                glossaryAttribution = glossaryAttribution,
                updatedAtEpochMs = updatedAtEpochMs
            )
        }
    }
}
