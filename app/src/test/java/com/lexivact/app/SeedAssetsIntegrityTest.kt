package com.lexivact.app

import com.lexivact.app.data.local.BackupManager
import com.lexivact.app.data.local.DailyStudyLogEntity
import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.GrammarModuleEntity
import com.lexivact.app.data.local.MockAttemptEntity
import com.lexivact.app.data.local.MockExamEntity
import com.lexivact.app.data.local.OfflineGlossaryEntity
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.data.local.SeedLoader
import com.lexivact.app.data.local.SeedPersistencePort
import com.lexivact.app.data.local.UserProfileEntity
import com.lexivact.app.data.local.VocabItemEntity
import com.lexivact.app.data.local.VocabSrsStateEntity
import com.lexivact.app.data.repository.StudyPersistencePort
import com.lexivact.app.data.repository.StudyRepository
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.QuestionType
import com.lexivact.app.domain.model.SeedManifestDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * Verifies real bundled assets in `app/src/main/assets/seed/` directly through
 * Kotlin's [PackValidator] and [SeedLoader] to guarantee 100% JVM deserialization
 * parity with `tools/validate_seed.py`.
 */
class SeedAssetsIntegrityTest {

    private fun resolveSeedDir(): File {
        val candidates = listOf(
            File("src/main/assets/seed"),
            File("app/src/main/assets/seed")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate seed assets directory (checked: ${candidates.joinToString()})")
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(file.readBytes())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun readManifest(seedDir: File): Pair<String, SeedManifestDto> {
        val manifestFile = File(seedDir, "manifest.json")
        assertTrue("Missing manifest.json at ${manifestFile.path}", manifestFile.isFile)
        val raw = manifestFile.readText(Charsets.UTF_8)
        val manifest = PackValidator.json.decodeFromString<SeedManifestDto>(raw)
        return raw to manifest
    }

    @Test
    fun everyManifestPackMatchesSha256AndValidatesWithPackValidator() {
        val seedDir = resolveSeedDir()
        val (_, manifest) = readManifest(seedDir)

        assertEquals(PackValidator.SUPPORTED_SCHEMA_VERSION, manifest.schemaVersion)
        assertTrue("seedVersion must be > 0", manifest.seedVersion > 0)
        assertTrue("manifest.packs must not be empty", manifest.packs.isNotEmpty())

        for (ref in manifest.packs) {
            val packFile = File(seedDir, ref.fileName)
            assertTrue("Missing pack file ${ref.fileName}", packFile.isFile)
            assertTrue(
                "Pack ${ref.packId} is missing sha256 in manifest.json",
                ref.sha256.isNotBlank()
            )
            val actualHash = sha256Hex(packFile)
            assertEquals(
                "SHA-256 mismatch for ${ref.fileName}",
                ref.sha256.lowercase(),
                actualHash
            )

            val rawPack = packFile.readText(Charsets.UTF_8)
            val parsed = PackValidator.parseAndValidate(rawPack)
            assertTrue(
                "Pack ${ref.fileName} failed Kotlin validation: ${parsed.exceptionOrNull()?.message}",
                parsed.isSuccess
            )
            val pack = parsed.getOrThrow()
            assertEquals(
                "packId mismatch between manifest and ${ref.fileName}",
                ref.packId,
                pack.packId
            )
        }
    }

    @Test
    fun offlineGlossaryValidatesAndMeetsMinimumSize() {
        val seedDir = resolveSeedDir()
        val (_, manifest) = readManifest(seedDir)

        val glossaryFile = File(seedDir, manifest.glossaryFile)
        assertTrue("Missing glossary file ${manifest.glossaryFile}", glossaryFile.isFile)

        val parsed = PackValidator.parseAndValidateGlossary(glossaryFile.readText(Charsets.UTF_8))
        assertTrue(
            "Glossary failed Kotlin validation: ${parsed.exceptionOrNull()?.message}",
            parsed.isSuccess
        )
        val glossary = parsed.getOrThrow()
        assertTrue(
            "Expected >= 2500 glossary entries, got ${glossary.entries.size}",
            glossary.entries.size >= 2500
        )
        assertTrue("Glossary license must not be blank", glossary.license.isNotBlank())
        assertTrue("Glossary attribution must not be blank", glossary.attribution.isNotBlank())
    }

    @Test
    fun seedLoaderSyncsAllRealAssetsWithExpectedCountsAndIsIdempotent() = runTest {
        val seedDir = resolveSeedDir()
        val (manifestJson, manifest) = readManifest(seedDir)
        val store = InMemorySeedPersistencePort()
        val loader = SeedLoader(store)

        val result = loader.syncIfNeeded(manifestJson) { fileName ->
            val assetFile = File(seedDir, fileName)
            assertTrue("SeedLoader requested missing file $fileName", assetFile.isFile)
            assetFile.readText(Charsets.UTF_8)
        }

        assertFalse("Initial sync must not skip", result.skipped)
        assertEquals(manifest.seedVersion, result.appliedVersion)
        assertEquals(manifest.seedVersion, result.targetVersion)
        assertEquals(0, result.preservedNonSeedCount)
        assertEquals(1, store.transactionCount)

        assertTrue("Expected vocab >= 1500, got ${result.vocabUpserted}", result.vocabUpserted >= 1500)
        assertEquals("Expected exactly 16 grammar modules", 16, result.grammarUpserted)
        assertTrue("Expected passages >= 107, got ${result.passagesUpserted}", result.passagesUpserted >= 107)
        assertTrue("Expected questions >= 1300, got ${result.questionsUpserted}", result.questionsUpserted >= 1300)
        assertEquals("Expected exactly 16 mock exams (8 V-ACT + 8 THPTQG)", 16, result.mockExamsUpserted)
        assertTrue("Expected glossary >= 2500, got ${result.glossaryUpserted}", result.glossaryUpserted >= 2500)

        assertEquals(result.vocabUpserted, store.vocabItems.size)
        assertEquals(result.grammarUpserted, store.grammarModules.size)
        assertEquals(result.passagesUpserted, store.passages.size)
        assertEquals(result.questionsUpserted, store.questions.size)
        assertEquals(result.mockExamsUpserted, store.mockExams.size)
        assertEquals(result.glossaryUpserted, store.glossary.size)

        val profile = store.userProfile
        assertNotNull(profile)
        assertEquals(manifest.seedVersion, profile?.appliedSeedVersion)
        assertTrue(profile?.glossaryLicense?.isNotBlank() == true)
        assertTrue(profile?.glossaryAttribution?.isNotBlank() == true)

        var readsOnSecondSync = 0
        val secondResult = loader.syncIfNeeded(manifestJson) {
            readsOnSecondSync++
            error("Second sync at same seedVersion must not read assets")
        }
        assertTrue("Second sync must skip", secondResult.skipped)
        assertEquals(0, readsOnSecondSync)
        assertEquals(1, store.transactionCount)
    }

    @Test
    fun realSeedAssets_haveZeroOverlapBetweenMockDiagnosticAndStandaloneDrills() = runTest {
        val seedDir = resolveSeedDir()
        val (manifestJson, _) = readManifest(seedDir)
        val store = InMemorySeedPersistencePort()
        val loader = SeedLoader(store)

        loader.syncIfNeeded(manifestJson) { fileName ->
            File(seedDir, fileName).readText(Charsets.UTF_8)
        }

        val repo = StudyRepository(store, BackupManager())
        val mockQuestionIds = repo.extractMockQuestionIds(store.mockExams.values.toList())
        val diagnosticQuestionIds = store.questions.values
            .filter { it.difficulty.equals("DIAGNOSTIC", ignoreCase = true) }
            .mapTo(HashSet()) { it.id }
        val excludedPassageIds = store.questions.values
            .filter { it.id in mockQuestionIds || it.id in diagnosticQuestionIds }
            .mapNotNullTo(HashSet()) { it.passageId }

        // 1. Standalone reading passages: exact 30 V-ACT + 17 THPTQG (1 starter + 8×8Q + 8×10Q), 0 mock/diagnostic overlap
        val standaloneVact = repo.getStandaloneReadingPassages(ExamPhase.VACT)
        val standaloneThpt = repo.getStandaloneReadingPassages(ExamPhase.THPTQG)
        assertEquals(30, standaloneVact.size)
        assertEquals(17, standaloneThpt.size)
        assertTrue("Expected thpt_drill_read_01 in standalone THPTQG passages", standaloneThpt.any { it.id == "thpt_drill_read_01" })
        val allStandaloneIds = (standaloneVact + standaloneThpt).mapTo(HashSet()) { it.id }
        assertTrue(
            "Standalone reading passages must not overlap mock/diagnostic passages",
            allStandaloneIds.intersect(excludedPassageIds).isEmpty()
        )

        // 2. Phase 2 THPTQG standalone drills: exact 6/6/5/5/154, 0 mock/diagnostic leaks
        val typeCounts = repo.getStandaloneQuestionCountsByType()
        assertEquals(6, typeCounts[QuestionType.THPT_AD_CLOZE])
        assertEquals(6, typeCounts[QuestionType.THPT_LEAFLET_CLOZE])
        assertEquals(5, typeCounts[QuestionType.THPT_ORDERING])
        assertEquals(5, typeCounts[QuestionType.THPT_CLAUSE_INSERT])
        assertEquals(154, typeCounts[QuestionType.THPT_READING])

        val thptDrillTypes = listOf(
            QuestionType.THPT_AD_CLOZE,
            QuestionType.THPT_LEAFLET_CLOZE,
            QuestionType.THPT_ORDERING,
            QuestionType.THPT_CLAUSE_INSERT,
            QuestionType.THPT_READING
        )
        for (qType in thptDrillTypes) {
            val drills = repo.getStandaloneQuestionsByType(qType)
            assertTrue(
                "Phase 2 drill $qType leaked mock/diagnostic questions",
                drills.none { it.id in mockQuestionIds || it.id in diagnosticQuestionIds || it.difficulty == "MOCK" }
            )
        }

        // 3. Grammar modules: getQuestionsForModule(id, null) returns 20 practice questions (12 STARTER + 8 ADVANCED), 0 leaks
        for (module in store.grammarModules.values) {
            val practice = repo.getQuestionsForModule(module.id, null)
            assertEquals("Expected 20 practice questions for ${module.id}", 20, practice.size)
            assertTrue(
                "Module ${module.id} leaked mock/diagnostic questions",
                practice.none { it.id in mockQuestionIds || it.id in diagnosticQuestionIds || it.difficulty == "MOCK" }
            )
        }

        // 4. Synthetic Mini-Mock: 15 unique standalone questions, 0 mock/diagnostic leaks, rotates by day
        val miniDay1 = repo.buildSyntheticMiniMock(count = 15, todayEpochDay = 20_000L)
        val miniDay2 = repo.buildSyntheticMiniMock(count = 15, todayEpochDay = 20_001L)
        assertEquals(15, miniDay1.questionIds.size)
        assertEquals(15, miniDay1.questionIds.toSet().size)
        assertTrue(miniDay1.questionIds.none { it in mockQuestionIds || it in diagnosticQuestionIds })
        assertTrue(miniDay1.questionIds.none { store.questions[it]?.difficulty in setOf("MOCK", "DIAGNOSTIC") })
        assertFalse("Consecutive days must serve rotated Mini-Mock sets", miniDay1.questionIds == miniDay2.questionIds)
    }

    @Test
    fun seedUpgradeFromV1ToV2_preservesUserEditsAndMasteredGrammarWhileAddingPhase2ThptPacks() = runTest {
        val seedDir = resolveSeedDir()
        val (manifestJson, manifest) = readManifest(seedDir)
        assertEquals(2, manifest.seedVersion)

        val store = InMemorySeedPersistencePort()
        // Simulate an existing v1.0.2 user at seedVersion = 1 with mastered grammar & edited CUSTOM vocab
        store.userProfile = UserProfileEntity(id = 1, onboardingCompleted = true, appliedSeedVersion = 1)
        store.grammarModules["g_01"] = GrammarModuleEntity(
            id = "g_01",
            orderIndex = 1,
            title = "Old Title",
            coreIdeaVi = "Old",
            masteryTier = "SOLID",
            practiceCorrect = 18,
            practiceTotal = 20,
            mastered = true,
            source = com.lexivact.app.data.local.ContentSources.SEED
        )
        store.vocabItems["v_custom_user"] = VocabItemEntity(
            id = "v_custom_user",
            word = "pragmatic",
            pos = "adj",
            meaningVi = "thực tế",
            clozeSentence = "Take a ____ approach.",
            clozeAnswer = "pragmatic",
            source = com.lexivact.app.data.local.ContentSources.CUSTOM
        )

        val loader = SeedLoader(store)
        val upgradeRes = loader.syncIfNeeded(manifestJson) { fileName ->
            File(seedDir, fileName).readText(Charsets.UTF_8)
        }

        assertFalse(upgradeRes.skipped)
        assertEquals(2, upgradeRes.appliedVersion)
        assertEquals(16, store.mockExams.size)
        assertTrue("Custom user vocab must be preserved", "v_custom_user" in store.vocabItems)
        val preservedGrammar = store.grammarModules["g_01"]
        assertNotNull(preservedGrammar)
        assertTrue("Mastered grammar progress must survive seed v1->v2 upgrade", preservedGrammar!!.mastered)
        assertEquals(18, preservedGrammar.practiceCorrect)
        assertEquals(20, preservedGrammar.practiceTotal)
    }

    private class InMemorySeedPersistencePort : SeedPersistencePort, StudyPersistencePort {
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
        val diagnosticSnapshots = linkedMapOf<String, com.lexivact.app.data.local.DiagnosticSnapshotEntity>()
        val readingHighlights = linkedMapOf<String, com.lexivact.app.data.local.ReadingHighlightEntity>()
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

        override suspend fun deleteVocabById(id: String) {
            vocabItems.remove(id)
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

        // ---- StudyPersistencePort implementation for real-asset repository verification ----

        override fun observeProfile(): Flow<UserProfileEntity?> = MutableStateFlow(userProfile)
        override suspend fun getProfile(): UserProfileEntity? = userProfile
        override suspend fun upsertProfile(profile: UserProfileEntity) { userProfile = profile }

        override fun observeVocab(): Flow<List<VocabItemEntity>> = MutableStateFlow(vocabItems.values.toList())
        override fun searchVocab(query: String): Flow<List<VocabItemEntity>> =
            observeVocab().map { list -> list.filter { it.word.contains(query, ignoreCase = true) } }
        override suspend fun getAllVocab(): List<VocabItemEntity> = vocabItems.values.toList()
        override suspend fun getVocabByIds(ids: List<String>): List<VocabItemEntity> = ids.mapNotNull { vocabItems[it] }

        override fun observeSrsStates(): Flow<List<VocabSrsStateEntity>> = MutableStateFlow(srsStates.values.toList())
        override suspend fun getAllSrsStates(): List<VocabSrsStateEntity> = srsStates.values.toList()
        override suspend fun getDueSrsCards(todayEpochDay: Long): List<VocabSrsStateEntity> =
            srsStates.values.filter { it.dueEpochDay <= todayEpochDay }
        override suspend fun getSrsByVocabId(vocabId: String): VocabSrsStateEntity? = srsStates[vocabId]
        override suspend fun upsertSrsStates(states: List<VocabSrsStateEntity>) {
            states.forEach { srsStates[it.vocabId] = it }
        }

        override suspend fun deleteSrsByVocabId(vocabId: String) {
            srsStates.remove(vocabId)
        }

        override suspend fun lookupGlossaryByCandidates(candidates: List<String>): List<OfflineGlossaryEntity> =
            glossary.values.filter { it.lemma in candidates }

        override fun observeGrammarModules(): Flow<List<GrammarModuleEntity>> =
            MutableStateFlow(grammarModules.values.sortedBy { it.orderIndex })
        override suspend fun getAllGrammarModules(): List<GrammarModuleEntity> =
            grammarModules.values.sortedBy { it.orderIndex }
        override suspend fun getGrammarModuleById(id: String): GrammarModuleEntity? = grammarModules[id]
        override suspend fun updateGrammarProgress(
            id: String,
            masteryTier: String,
            practiceCorrect: Int,
            practiceTotal: Int,
            mastered: Boolean
        ) {
            grammarModules[id] = grammarModules[id]?.copy(
                masteryTier = masteryTier,
                practiceCorrect = practiceCorrect,
                practiceTotal = practiceTotal,
                mastered = mastered
            ) ?: return
        }

        override fun observeReadingPassages(): Flow<List<ReadingPassageEntity>> =
            MutableStateFlow(passages.values.toList())
        override suspend fun getAllReadingPassages(): List<ReadingPassageEntity> = passages.values.toList()
        override suspend fun getReadingPassageById(id: String): ReadingPassageEntity? = passages[id]
        override suspend fun updateReadingState(id: String, completed: Boolean, lastReadEpochDay: Long?) {
            passages[id] = passages[id]?.copy(completed = completed, lastReadEpochDay = lastReadEpochDay) ?: return
        }

        override fun observeQuestions(): Flow<List<QuestionEntity>> = MutableStateFlow(questions.values.toList())
        override suspend fun getAllQuestions(): List<QuestionEntity> = questions.values.toList()
        override suspend fun getQuestionsByIds(ids: List<String>): List<QuestionEntity> = ids.mapNotNull { questions[it] }
        override suspend fun getQuestionsByModule(moduleId: String, difficulty: String?): List<QuestionEntity> =
            questions.values.filter { it.moduleId == moduleId && (difficulty == null || it.difficulty == difficulty) }
        override suspend fun getQuestionsByPassage(passageId: String): List<QuestionEntity> =
            questions.values.filter { it.passageId == passageId }

        override fun observeActiveErrors(): Flow<List<ErrorLogEntity>> =
            MutableStateFlow(errorLogs.values.filter { !it.resolved })
        override fun observeAllErrors(): Flow<List<ErrorLogEntity>> = MutableStateFlow(errorLogs.values.toList())
        override suspend fun getAllErrors(): List<ErrorLogEntity> = errorLogs.values.toList()
        override suspend fun getDueErrors(todayEpochDay: Long): List<ErrorLogEntity> =
            errorLogs.values.filter { !it.resolved && it.nextReviewEpochDay <= todayEpochDay }
        override suspend fun getErrorByQuestionId(questionId: String): ErrorLogEntity? = errorLogs[questionId]
        override suspend fun upsertErrors(errors: List<ErrorLogEntity>) {
            errors.forEach { errorLogs[it.questionId] = it }
        }

        override fun observeMockExams(): Flow<List<MockExamEntity>> = MutableStateFlow(mockExams.values.toList())
        override suspend fun getAllMockExams(): List<MockExamEntity> = mockExams.values.toList()
        override suspend fun getMockExamById(id: String): MockExamEntity? = mockExams[id]

        override fun observeMockAttempts(): Flow<List<MockAttemptEntity>> =
            MutableStateFlow(mockAttempts.values.sortedByDescending { it.completedAtEpochMs })
        override suspend fun getAllMockAttempts(): List<MockAttemptEntity> =
            mockAttempts.values.sortedByDescending { it.completedAtEpochMs }
        override suspend fun upsertMockAttempts(attempts: List<MockAttemptEntity>) {
            attempts.forEach { mockAttempts[it.id] = it }
        }

        override fun observeDailyLogs(): Flow<List<DailyStudyLogEntity>> =
            MutableStateFlow(dailyStudyLogs.values.sortedByDescending { it.epochDay })
        override suspend fun getAllDailyLogs(): List<DailyStudyLogEntity> =
            dailyStudyLogs.values.sortedByDescending { it.epochDay }
        override suspend fun getDailyLog(epochDay: Long): DailyStudyLogEntity? = dailyStudyLogs[epochDay]
        override suspend fun upsertDailyLogs(logs: List<DailyStudyLogEntity>) {
            logs.forEach { dailyStudyLogs[it.epochDay] = it }
        }

        override fun observeDiagnosticSnapshots(): Flow<List<com.lexivact.app.data.local.DiagnosticSnapshotEntity>> =
            MutableStateFlow(diagnosticSnapshots.values.sortedByDescending { it.takenAtEpochMs })
        override suspend fun getAllDiagnosticSnapshots(): List<com.lexivact.app.data.local.DiagnosticSnapshotEntity> =
            diagnosticSnapshots.values.sortedByDescending { it.takenAtEpochMs }
        override suspend fun upsertDiagnosticSnapshots(snapshots: List<com.lexivact.app.data.local.DiagnosticSnapshotEntity>) {
            snapshots.forEach { diagnosticSnapshots[it.id] = it }
        }

        override fun observeReadingHighlight(passageId: String): Flow<com.lexivact.app.data.local.ReadingHighlightEntity?> =
            MutableStateFlow(readingHighlights[passageId])
        override suspend fun getReadingHighlight(passageId: String): com.lexivact.app.data.local.ReadingHighlightEntity? =
            readingHighlights[passageId]
        override suspend fun getAllReadingHighlights(): List<com.lexivact.app.data.local.ReadingHighlightEntity> =
            readingHighlights.values.toList()
        override suspend fun upsertReadingHighlights(highlights: List<com.lexivact.app.data.local.ReadingHighlightEntity>) {
            highlights.forEach { readingHighlights[it.passageId] = it }
        }
        override suspend fun deleteReadingHighlightByPassageId(passageId: String) {
            readingHighlights.remove(passageId)
        }
    }
}
