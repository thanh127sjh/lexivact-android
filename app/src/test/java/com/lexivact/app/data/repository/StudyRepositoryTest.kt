package com.lexivact.app.data.repository

import com.lexivact.app.data.local.BackupManager
import com.lexivact.app.data.local.ContentSources
import com.lexivact.app.data.local.DailyStudyLogEntity
import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.FullBackupV1
import com.lexivact.app.data.local.GrammarModuleEntity
import com.lexivact.app.data.local.MockAttemptEntity
import com.lexivact.app.data.local.MockExamEntity
import com.lexivact.app.data.local.OfflineGlossaryEntity
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.data.local.UserProfileEntity
import com.lexivact.app.data.local.VocabItemEntity
import com.lexivact.app.data.local.VocabSrsStateEntity
import com.lexivact.app.domain.diagnostic.MasteryTier
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.GrammarModuleSeedDto
import com.lexivact.app.domain.model.LexiVactPackV1
import com.lexivact.app.domain.model.MockExamSeedDto
import com.lexivact.app.domain.model.QuestionSeedDto
import com.lexivact.app.domain.model.QuestionType
import com.lexivact.app.domain.model.ReadingPassageSeedDto
import com.lexivact.app.domain.model.TrapRowDto
import com.lexivact.app.domain.model.VocabSeedDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryStudyStore : StudyPersistencePort {
    val profileFlow = MutableStateFlow<UserProfileEntity?>(null)
    val vocabFlow = MutableStateFlow<List<VocabItemEntity>>(emptyList())
    val srsFlow = MutableStateFlow<List<VocabSrsStateEntity>>(emptyList())
    val grammarFlow = MutableStateFlow<List<GrammarModuleEntity>>(emptyList())
    val passagesFlow = MutableStateFlow<List<ReadingPassageEntity>>(emptyList())
    val errorsFlow = MutableStateFlow<List<ErrorLogEntity>>(emptyList())
    val mockExamsFlow = MutableStateFlow<List<MockExamEntity>>(emptyList())
    val mockAttemptsFlow = MutableStateFlow<List<MockAttemptEntity>>(emptyList())
    val dailyLogsFlow = MutableStateFlow<List<DailyStudyLogEntity>>(emptyList())

    val vocab = linkedMapOf<String, VocabItemEntity>()
    val srs = linkedMapOf<String, VocabSrsStateEntity>()
    val glossary = mutableListOf<OfflineGlossaryEntity>()
    val grammar = linkedMapOf<String, GrammarModuleEntity>()
    val passages = linkedMapOf<String, ReadingPassageEntity>()
    val questions = linkedMapOf<String, QuestionEntity>()
    val errors = linkedMapOf<String, ErrorLogEntity>()
    val mockExams = linkedMapOf<String, MockExamEntity>()
    val mockAttempts = linkedMapOf<String, MockAttemptEntity>()
    val dailyLogs = linkedMapOf<Long, DailyStudyLogEntity>()
    var transactionCount = 0

    fun emitAll() {
        vocabFlow.value = vocab.values.toList()
        srsFlow.value = srs.values.toList()
        grammarFlow.value = grammar.values.sortedBy { it.orderIndex }
        passagesFlow.value = passages.values.toList()
        errorsFlow.value = errors.values.toList()
        mockExamsFlow.value = mockExams.values.toList()
        mockAttemptsFlow.value = mockAttempts.values.sortedByDescending { it.completedAtEpochMs }
        dailyLogsFlow.value = dailyLogs.values.sortedByDescending { it.epochDay }
    }

    override suspend fun <T> runInTransaction(block: suspend () -> T): T {
        transactionCount++
        val snapProfile = profileFlow.value
        val snapVocab = vocab.toMap()
        val snapSrs = srs.toMap()
        val snapGrammar = grammar.toMap()
        val snapPassages = passages.toMap()
        val snapQuestions = questions.toMap()
        val snapErrors = errors.toMap()
        val snapExams = mockExams.toMap()
        val snapAttempts = mockAttempts.toMap()
        val snapLogs = dailyLogs.toMap()
        return try {
            val result = block()
            emitAll()
            result
        } catch (e: Throwable) {
            profileFlow.value = snapProfile
            vocab.clear(); vocab.putAll(snapVocab)
            srs.clear(); srs.putAll(snapSrs)
            grammar.clear(); grammar.putAll(snapGrammar)
            passages.clear(); passages.putAll(snapPassages)
            questions.clear(); questions.putAll(snapQuestions)
            errors.clear(); errors.putAll(snapErrors)
            mockExams.clear(); mockExams.putAll(snapExams)
            mockAttempts.clear(); mockAttempts.putAll(snapAttempts)
            dailyLogs.clear(); dailyLogs.putAll(snapLogs)
            emitAll()
            throw e
        }
    }

    override fun observeProfile(): Flow<UserProfileEntity?> = profileFlow
    override suspend fun getProfile(): UserProfileEntity? = profileFlow.value
    override suspend fun upsertProfile(profile: UserProfileEntity) { profileFlow.value = profile }

    override fun observeVocab(): Flow<List<VocabItemEntity>> = vocabFlow
    override fun searchVocab(query: String): Flow<List<VocabItemEntity>> =
        vocabFlow.map { list ->
            list.filter {
                it.word.contains(query, ignoreCase = true) ||
                    it.meaningVi.contains(query, ignoreCase = true) ||
                    it.theme.contains(query, ignoreCase = true)
            }
        }
    override suspend fun getAllVocab(): List<VocabItemEntity> = vocab.values.toList()
    override suspend fun getVocabByIds(ids: List<String>): List<VocabItemEntity> =
        ids.mapNotNull { vocab[it] }
    override suspend fun upsertVocab(items: List<VocabItemEntity>) {
        items.forEach { vocab[it.id] = it }
        vocabFlow.value = vocab.values.toList()
    }

    override fun observeSrsStates(): Flow<List<VocabSrsStateEntity>> = srsFlow
    override suspend fun getAllSrsStates(): List<VocabSrsStateEntity> = srs.values.toList()
    override suspend fun getDueSrsCards(todayEpochDay: Long): List<VocabSrsStateEntity> =
        srs.values.filter { it.dueEpochDay <= todayEpochDay }
            .sortedWith(
                compareBy<VocabSrsStateEntity> { it.dueEpochDay }
                    .thenByDescending { it.lapses }
                    .thenBy { it.easeFactor }
                    .thenBy { it.vocabId }
            )
    override suspend fun getSrsByVocabId(vocabId: String): VocabSrsStateEntity? = srs[vocabId]
    override suspend fun upsertSrsStates(states: List<VocabSrsStateEntity>) {
        states.forEach { srs[it.vocabId] = it }
        srsFlow.value = srs.values.toList()
    }

    override suspend fun lookupGlossaryByCandidates(candidates: List<String>): List<OfflineGlossaryEntity> =
        glossary.filter { it.lemma in candidates }.sortedWith(compareBy({ it.lemma }, { it.pos }))

    override fun observeGrammarModules(): Flow<List<GrammarModuleEntity>> = grammarFlow
    override suspend fun getAllGrammarModules(): List<GrammarModuleEntity> = grammar.values.toList()
    override suspend fun getGrammarModuleById(id: String): GrammarModuleEntity? = grammar[id]
    override suspend fun upsertGrammarModules(modules: List<GrammarModuleEntity>) {
        modules.forEach { grammar[it.id] = it }
        grammarFlow.value = grammar.values.sortedBy { it.orderIndex }
    }
    override suspend fun updateGrammarProgress(
        id: String,
        masteryTier: String,
        practiceCorrect: Int,
        practiceTotal: Int,
        mastered: Boolean
    ) {
        val current = grammar[id] ?: return
        grammar[id] = current.copy(
            masteryTier = masteryTier,
            practiceCorrect = practiceCorrect,
            practiceTotal = practiceTotal,
            mastered = mastered
        )
        grammarFlow.value = grammar.values.sortedBy { it.orderIndex }
    }

    override fun observeReadingPassages(): Flow<List<ReadingPassageEntity>> = passagesFlow
    override suspend fun getAllReadingPassages(): List<ReadingPassageEntity> = passages.values.toList()
    override suspend fun getReadingPassageById(id: String): ReadingPassageEntity? = passages[id]
    override suspend fun upsertReadingPassages(passages: List<ReadingPassageEntity>) {
        passages.forEach { this.passages[it.id] = it }
        passagesFlow.value = this.passages.values.toList()
    }
    override suspend fun updateReadingState(id: String, completed: Boolean, lastReadEpochDay: Long?) {
        val current = passages[id] ?: return
        passages[id] = current.copy(completed = completed, lastReadEpochDay = lastReadEpochDay)
        passagesFlow.value = passages.values.toList()
    }

    override suspend fun getAllQuestions(): List<QuestionEntity> = questions.values.toList()
    override suspend fun getQuestionsByIds(ids: List<String>): List<QuestionEntity> =
        ids.mapNotNull { questions[it] }
    override suspend fun getQuestionsByModule(moduleId: String, difficulty: String?): List<QuestionEntity> =
        questions.values.filter { it.moduleId == moduleId && (difficulty == null || it.difficulty == difficulty) }
    override suspend fun getQuestionsByPassage(passageId: String): List<QuestionEntity> =
        questions.values.filter { it.passageId == passageId }
    override suspend fun upsertQuestions(questions: List<QuestionEntity>) {
        questions.forEach { this.questions[it.id] = it }
    }

    override fun observeActiveErrors(): Flow<List<ErrorLogEntity>> =
        errorsFlow.map { list -> list.filter { !it.resolved }.sortedBy { it.nextReviewEpochDay } }
    override fun observeAllErrors(): Flow<List<ErrorLogEntity>> = errorsFlow
    override suspend fun getAllErrors(): List<ErrorLogEntity> = errors.values.toList()
    override suspend fun getDueErrors(todayEpochDay: Long): List<ErrorLogEntity> =
        errors.values.filter { !it.resolved && it.nextReviewEpochDay <= todayEpochDay }
            .sortedBy { it.nextReviewEpochDay }
    override suspend fun getErrorByQuestionId(questionId: String): ErrorLogEntity? = errors[questionId]
    override suspend fun upsertErrors(errors: List<ErrorLogEntity>) {
        errors.forEach { this.errors[it.questionId] = it }
        errorsFlow.value = this.errors.values.toList()
    }

    override fun observeMockExams(): Flow<List<MockExamEntity>> = mockExamsFlow
    override suspend fun getAllMockExams(): List<MockExamEntity> = mockExams.values.toList()
    override suspend fun getMockExamById(id: String): MockExamEntity? = mockExams[id]
    override suspend fun upsertMockExams(exams: List<MockExamEntity>) {
        exams.forEach { mockExams[it.id] = it }
        mockExamsFlow.value = mockExams.values.toList()
    }

    override fun observeMockAttempts(): Flow<List<MockAttemptEntity>> = mockAttemptsFlow
    override suspend fun getAllMockAttempts(): List<MockAttemptEntity> =
        mockAttempts.values.sortedByDescending { it.completedAtEpochMs }
    override suspend fun upsertMockAttempts(attempts: List<MockAttemptEntity>) {
        attempts.forEach { mockAttempts[it.id] = it }
        mockAttemptsFlow.value = mockAttempts.values.sortedByDescending { it.completedAtEpochMs }
    }

    override fun observeDailyLogs(): Flow<List<DailyStudyLogEntity>> = dailyLogsFlow
    override suspend fun getAllDailyLogs(): List<DailyStudyLogEntity> =
        dailyLogs.values.sortedByDescending { it.epochDay }
    override suspend fun getDailyLog(epochDay: Long): DailyStudyLogEntity? = dailyLogs[epochDay]
    override suspend fun upsertDailyLogs(logs: List<DailyStudyLogEntity>) {
        logs.forEach { dailyLogs[it.epochDay] = it }
        dailyLogsFlow.value = dailyLogs.values.sortedByDescending { it.epochDay }
    }
}

class StudyRepositoryTest {

    private fun makeQuestion(
        id: String,
        type: QuestionType = QuestionType.VACT_WORD_CHOICE,
        phase: ExamPhase = ExamPhase.VACT,
        source: String = ContentSources.SEED
    ): QuestionEntity = QuestionEntity(
        id = id,
        type = type.name,
        phase = phase.name,
        prompt = "Prompt $id",
        optionsJson = """["A","B","C","D"]""",
        correctIndex = 0,
        optionExplanationsJson = """["e1","e2","e3","e4"]""",
        trapTag = "TRAP_$id",
        source = source
    )

    @Test
    fun buildSyntheticMiniMock_prioritizesUnresolvedErrorsAndTopsUpTo15UniqueQuestions() = runTest {
        val store = InMemoryStudyStore()
        (1..20).forEach { i ->
            val q = makeQuestion(
                id = "q_${i.toString().padStart(2, '0')}",
                type = if (i <= 18) QuestionType.VACT_WORD_CHOICE else QuestionType.VACT_READING
            )
            store.questions[q.id] = q
        }
        // Unresolved due error with high wrongCount
        store.errors["q_17"] = ErrorLogEntity(
            questionId = "q_17",
            trapTag = "T17",
            stage = 0,
            nextReviewEpochDay = 100L,
            resolved = false,
            wrongCount = 4
        )
        // Unresolved later error
        store.errors["q_12"] = ErrorLogEntity(
            questionId = "q_12",
            trapTag = "T12",
            stage = 1,
            nextReviewEpochDay = 102L,
            resolved = false,
            wrongCount = 2
        )
        // Unresolved reading error (still prioritized because it is unresolved!)
        store.errors["q_20"] = ErrorLogEntity(
            questionId = "q_20",
            trapTag = "T20",
            stage = 0,
            nextReviewEpochDay = 101L,
            resolved = false,
            wrongCount = 3
        )
        // Resolved error — should NOT be force-prioritized ahead of other unresolved errors
        store.errors["q_19"] = ErrorLogEntity(
            questionId = "q_19",
            trapTag = "T19",
            stage = 3,
            nextReviewEpochDay = 99L,
            resolved = true,
            wrongCount = 5
        )
        store.emitAll()

        val repo = StudyRepository(store, BackupManager(), todayEpochDayProvider = { 101L })
        val mock = repo.buildSyntheticMiniMock(count = 15)

        assertEquals(15, mock.questionIds.size)
        assertEquals(15, mock.questionIds.toSet().size)
        // First 3 items must be the 3 unresolved errors ordered by dueEpochDay ASC
        assertEquals(listOf("q_17", "q_20", "q_12"), mock.questionIds.take(3))
        // Resolved reading item q_19 should not be picked over standalone drill questions q_01..q_12
        assertFalse(mock.questionIds.contains("q_19"))
    }

    @Test
    fun dailyThreeBlockCompletion_incrementsStreakOncePerEpochDayAndHandlesGap() = runTest {
        var today = 50L
        val store = InMemoryStudyStore()
        store.upsertProfile(UserProfileEntity(id = 1, currentStreak = 0, longestStreak = 0, lastActiveEpochDay = null))
        val repo = StudyRepository(store, BackupManager(), todayEpochDayProvider = { today })

        // Day 50: complete all 3 blocks — streak increments ONCE to 1
        repo.markDailyBlockCompleted(DailyBlock.VOCAB, studyMinutesDelta = 25)
        assertEquals(1, store.getProfile()!!.currentStreak)
        assertEquals(1, store.getProfile()!!.longestStreak)
        assertEquals(50L, store.getProfile()!!.lastActiveEpochDay)

        repo.markDailyBlockCompleted(DailyBlock.GRAMMAR, studyMinutesDelta = 30)
        val day50Done = repo.markDailyBlockCompleted(DailyBlock.READING, studyMinutesDelta = 35)
        assertTrue(day50Done.allBlocksDone)
        assertEquals(90, day50Done.studyMinutes)
        assertEquals(1, store.getProfile()!!.currentStreak)
        assertEquals(1, store.getProfile()!!.longestStreak)

        // Day 51 (consecutive): streak increments ONCE to 2
        today = 51L
        repo.markDailyBlockCompleted(DailyBlock.VOCAB, studyMinutesDelta = 20)
        repo.markDailyBlockCompleted(DailyBlock.GRAMMAR, studyMinutesDelta = 20)
        assertEquals(2, store.getProfile()!!.currentStreak)
        assertEquals(2, store.getProfile()!!.longestStreak)
        assertEquals(51L, store.getProfile()!!.lastActiveEpochDay)

        // Day 54 (gap >= 2 days): resets to 1, preserves longestStreak = 2
        today = 54L
        repo.markDailyBlockCompleted(DailyBlock.READING, studyMinutesDelta = 15)
        assertEquals(1, store.getProfile()!!.currentStreak)
        assertEquals(2, store.getProfile()!!.longestStreak)
        assertEquals(54L, store.getProfile()!!.lastActiveEpochDay)
    }

    @Test
    fun lookupReadingWord_selectsEarliestCandidateLemmaAndFallsBackToVocab() = runTest {
        val store = InMemoryStudyStore()
        // "cities." candidates include ["cities", "city", "citie"] — note "citie" < "city" alphabetically!
        store.glossary.add(
            OfflineGlossaryEntity(
                lemma = "citie",
                pos = "err",
                ipa = "/bad/",
                meaningVi = "nhiễu xếp sau"
            )
        )
        store.glossary.add(
            OfflineGlossaryEntity(
                lemma = "city",
                pos = "n",
                ipa = "/ˈsɪt.i/",
                meaningVi = "thành phố"
            )
        )
        store.vocab["v_fallback"] = VocabItemEntity(
            id = "v_fallback",
            word = "mitigate",
            pos = "v",
            ipa = "/ˈmɪt.ɪ.ɡeɪt/",
            meaningVi = "làm giảm nhẹ",
            clozeSentence = "Trees ____ heat.",
            clozeAnswer = "mitigate",
            source = ContentSources.CUSTOM
        )
        store.emitAll()

        val repo = StudyRepository(store, BackupManager())

        val cityLookup = repo.lookupReadingWord("cities.")
        assertEquals("city", cityLookup.matchedCandidate)
        assertEquals(1, cityLookup.glossaryMatches.size)
        assertEquals("thành phố", cityLookup.glossaryMatches.single().meaningVi)
        assertFalse(cityLookup.alreadySavedInVocab)

        // Absent from glossary -> falls back to VocabDao match using lemmatized candidate
        val vocabFallback = repo.lookupReadingWord("mitigating,")
        assertEquals("mitigate", vocabFallback.matchedCandidate)
        assertTrue(vocabFallback.glossaryMatches.isEmpty())
        assertNotNull(vocabFallback.vocabMatch)
        assertEquals("v_fallback", vocabFallback.vocabMatch?.id)
        assertTrue(vocabFallback.alreadySavedInVocab)
    }

    @Test
    fun restoreBackupJson_preservesMaxSeedVersionAndNeverWipesSeedRows() = runTest {
        val store = InMemoryStudyStore()
        val backupManager = BackupManager()
        // Existing DB is on seedVersion = 3 with SEED content
        store.upsertProfile(UserProfileEntity(id = 1, appliedSeedVersion = 3, glossaryLicense = "CC-BY-SA"))
        store.vocab["seed_v_1"] = VocabItemEntity(
            id = "seed_v_1",
            word = "measures",
            pos = "n",
            meaningVi = "biện pháp (seed v3)",
            clozeSentence = "Take ____ now.",
            clozeAnswer = "measures",
            source = ContentSources.SEED
        )
        store.grammar["seed_g_1"] = GrammarModuleEntity(
            id = "seed_g_1",
            orderIndex = 1,
            title = "Module v3 title",
            coreIdeaVi = "Seed v3 core idea",
            masteryTier = MasteryTier.RUSTY.name,
            source = ContentSources.SEED
        )
        store.passages["seed_p_1"] = ReadingPassageEntity(
            id = "seed_p_1",
            title = "Passage v3 title",
            cefrLevel = "B2",
            completed = false,
            source = ContentSources.SEED
        )
        store.emitAll()

        // Backup came from older seedVersion = 2 with user progress & custom vocab
        val backup = FullBackupV1(
            userProfile = UserProfileEntity(
                id = 1,
                onboardingCompleted = true,
                appliedSeedVersion = 2,
                currentStreak = 7
            ),
            customVocab = listOf(
                VocabItemEntity(
                    id = "custom_v_1",
                    word = "resilient",
                    pos = "adj",
                    meaningVi = "kiên cường",
                    clozeSentence = "A ____ city recovers fast.",
                    clozeAnswer = "resilient",
                    source = ContentSources.CUSTOM
                ),
                // Hostile/stale collision attempting to overwrite SEED row
                VocabItemEntity(
                    id = "seed_v_1",
                    word = "corrupted",
                    pos = "n",
                    meaningVi = "ghi đè xấu",
                    clozeSentence = "Bad ____.",
                    clozeAnswer = "corrupted",
                    source = ContentSources.CUSTOM
                )
            ),
            vocabSrsStates = listOf(
                VocabSrsStateEntity(vocabId = "seed_v_1", intervalDays = 10, repetitions = 3, dueEpochDay = 200L)
            ),
            grammarProgress = listOf(
                GrammarModuleEntity(
                    id = "seed_g_1",
                    orderIndex = 1,
                    title = "Old v2 title",
                    coreIdeaVi = "Old v2 core",
                    masteryTier = MasteryTier.SOLID.name,
                    practiceCorrect = 10,
                    practiceTotal = 12,
                    mastered = true,
                    source = ContentSources.SEED
                )
            ),
            readingPassages = listOf(
                ReadingPassageEntity(
                    id = "seed_p_1",
                    title = "Old v2 passage",
                    cefrLevel = "B2",
                    completed = true,
                    lastReadEpochDay = 190L,
                    source = ContentSources.SEED
                )
            ),
            errorLogs = listOf(
                ErrorLogEntity(questionId = "q_err_1", trapTag = "TENSE", stage = 1, nextReviewEpochDay = 195L)
            ),
            dailyStudyLogs = listOf(
                DailyStudyLogEntity(epochDay = 190L, studyMinutes = 80, vocabBlockDone = true)
            )
        )
        val rawJson = backupManager.serialize(backup)
        val repo = StudyRepository(store, backupManager)

        val result = repo.restoreBackupJson(rawJson)
        assertTrue(result.isSuccess)
        val summary = result.getOrThrow()
        assertEquals(3, summary.appliedSeedVersionPreserved)
        assertFalse(summary.needsSeedResync)
        assertEquals(1, store.transactionCount)

        // Profile merged with preserved max seedVersion
        val profile = store.getProfile()!!
        assertEquals(3, profile.appliedSeedVersion)
        assertEquals(7, profile.currentStreak)
        assertTrue(profile.onboardingCompleted)
        assertEquals("CC-BY-SA", profile.glossaryLicense)

        // SEED vocab intact, custom vocab added
        assertEquals("measures", store.vocab["seed_v_1"]?.word)
        assertEquals("biện pháp (seed v3)", store.vocab["seed_v_1"]?.meaningVi)
        assertEquals("resilient", store.vocab["custom_v_1"]?.word)
        assertEquals(10, store.srs["seed_v_1"]?.intervalDays)

        // SEED grammar content preserved, progress restored
        val g = store.grammar["seed_g_1"]!!
        assertEquals("Module v3 title", g.title)
        assertEquals(MasteryTier.SOLID.name, g.masteryTier)
        assertTrue(g.mastered)

        // SEED passage content preserved, completed state restored
        val p = store.passages["seed_p_1"]!!
        assertEquals("Passage v3 title", p.title)
        assertTrue(p.completed)
        assertEquals(190L, p.lastReadEpochDay)

        // Malformed backup fails without mutating anything
        val badResult = repo.restoreBackupJson("{bad json")
        assertTrue(badResult.isFailure)
        assertEquals(3, store.getProfile()?.appliedSeedVersion)
    }

    @Test
    fun restoreBackupJson_flagsResyncWhenBackupSeedVersionIsNewer() = runTest {
        val store = InMemoryStudyStore()
        val backupManager = BackupManager()
        store.upsertProfile(UserProfileEntity(id = 1, appliedSeedVersion = 1))
        val rawJson = backupManager.serialize(
            FullBackupV1(userProfile = UserProfileEntity(id = 1, appliedSeedVersion = 4))
        )
        val repo = StudyRepository(store, backupManager)

        val result = repo.restoreBackupJson(rawJson)
        assertTrue(result.isSuccess)
        assertEquals(4, result.getOrThrow().appliedSeedVersionPreserved)
        assertTrue(result.getOrThrow().needsSeedResync)
        assertNull(store.vocab["nonexistent"])
    }

    @Test
    fun saveAiExtractedVocab_remintsCollidingAiIdsAndSavesBothDistinctWords() = runTest {
        val store = InMemoryStudyStore()
        val repo = StudyRepository(store, BackupManager(), clockEpochMs = { 1000L })

        val firstWord = VocabSeedDto(
            id = "ai_vocab_001",
            word = "mitigate",
            pos = "v",
            meaningVi = "làm giảm nhẹ",
            clozeSentence = "Trees ____ heat.",
            clozeAnswer = "mitigate"
        )
        val secondWordWithSameId = VocabSeedDto(
            id = "ai_vocab_001",
            word = "resilient",
            pos = "adj",
            meaningVi = "kiên cường",
            clozeSentence = "A ____ city recovers quickly.",
            clozeAnswer = "resilient"
        )
        val duplicateOfFirst = firstWord.copy(id = "ai_vocab_999", meaningVi = "giảm bớt")

        val saved1 = repo.saveAiExtractedVocab(listOf(firstWord))
        val saved2 = repo.saveAiExtractedVocab(listOf(secondWordWithSameId))
        val savedDup = repo.saveAiExtractedVocab(listOf(duplicateOfFirst))

        assertEquals(2, store.vocab.size)
        assertEquals("mitigate", saved1.single().word)
        assertEquals("resilient", saved2.single().word)
        assertEquals(saved1.single().id, savedDup.single().id)
        assertTrue(saved1.single().id != saved2.single().id)

        // Direct saveVocabFromDto collision with different (word, pos) also remints instead of dropping
        val collidingCustom = VocabSeedDto(
            id = saved1.single().id,
            word = "sustainable",
            pos = "adj",
            meaningVi = "bền vững",
            clozeSentence = "We need ____ energy.",
            clozeAnswer = "sustainable"
        )
        val saved3 = repo.saveVocabFromDto(collidingCustom, source = ContentSources.CUSTOM)
        assertEquals(3, store.vocab.size)
        assertEquals("sustainable", saved3.word)
        assertTrue(saved3.id != saved1.single().id)
    }

    @Test
    fun saveAiGeneratedPack_namespacesCollidingIdsAndPreservesInternalAndSeedRefs() = runTest {
        val store = InMemoryStudyStore()
        // Pre-populate a SEED grammar module that an AI question references
        store.grammar["seed_g_01"] = GrammarModuleEntity(
            id = "seed_g_01",
            orderIndex = 1,
            title = "Seed Agreement",
            coreIdeaVi = "Seed rule",
            source = ContentSources.SEED
        )
        store.emitAll()

        val repo = StudyRepository(store, BackupManager(), clockEpochMs = { 5000L })

        val pack1 = LexiVactPackV1(
            packId = "ai_drill",
            title = "AI Drill 1",
            phase = ExamPhase.VACT,
            grammarModules = listOf(
                GrammarModuleSeedDto(
                    id = "g_local",
                    orderIndex = 99,
                    title = "Local AI Note",
                    coreIdeaVi = "Local rule",
                    formulaAndSignals = listOf("S + V"),
                    trapMatrix = listOf(TrapRowDto("s", "m", "r", "rule", "ex", "sc"))
                )
            ),
            passages = listOf(
                ReadingPassageSeedDto(
                    id = "p_01",
                    title = "Passage 1",
                    cefrLevel = "B2",
                    paragraphs = listOf("First sentence.")
                )
            ),
            questions = listOf(
                QuestionSeedDto(
                    id = "q_01",
                    type = QuestionType.VACT_WORD_CHOICE,
                    phase = ExamPhase.VACT,
                    moduleId = "seed_g_01",
                    prompt = "Drill 1 Q1",
                    options = listOf("A", "B", "C", "D"),
                    correctIndex = 0,
                    optionExplanations = listOf("e1", "e2", "e3", "e4"),
                    trapTag = "TRAP_1"
                ),
                QuestionSeedDto(
                    id = "q_02",
                    type = QuestionType.VACT_READING,
                    phase = ExamPhase.VACT,
                    moduleId = "g_local",
                    passageId = "p_01",
                    prompt = "Drill 1 Q2",
                    options = listOf("A", "B", "C", "D"),
                    correctIndex = 1,
                    optionExplanations = listOf("e1", "e2", "e3", "e4"),
                    trapTag = "TRAP_2",
                    evidenceSentenceIdx = 0
                )
            ),
            mockExams = listOf(
                MockExamSeedDto(
                    id = "m_01",
                    title = "Mini 1",
                    phase = ExamPhase.VACT,
                    durationMinutes = 10,
                    questionIds = listOf("q_01", "q_02")
                )
            )
        )

        val pack2 = pack1.copy(
            title = "AI Drill 2",
            questions = listOf(
                pack1.questions[0].copy(prompt = "Drill 2 Q1"),
                pack1.questions[1].copy(prompt = "Drill 2 Q2")
            )
        )

        val sum1 = repo.saveAiGeneratedPack(pack1)
        val sum2 = repo.saveAiGeneratedPack(pack2)

        assertTrue(sum1.packId != sum2.packId)
        assertEquals(4, store.questions.size)
        assertEquals(2, store.passages.size)
        assertEquals(2, store.mockExams.size)
        assertEquals(3, store.grammar.size) // 1 SEED + 2 namespaced local AI modules

        val prompts = store.questions.values.map { it.prompt }.toSet()
        assertTrue("Drill 1 Q1" in prompts)
        assertTrue("Drill 2 Q1" in prompts)

        // Seed grammar module reference preserved; local module & passage refs remapped
        val q1s = store.questions.values.filter { it.prompt.endsWith("Q1") }
        assertTrue(q1s.all { it.moduleId == "seed_g_01" })

        val q2s = store.questions.values.filter { it.prompt.endsWith("Q2") }
        assertTrue(q2s.all { it.moduleId in store.grammar.keys && it.moduleId != "g_local" })
        assertTrue(q2s.all { it.passageId in store.passages.keys && it.passageId != "p_01" })

        // Mock exam questionIds remapped to live namespaced question IDs
        val allMockQIds = store.mockExams.values.flatMap {
            com.lexivact.app.domain.model.PackValidator.json.decodeFromString<List<String>>(it.questionIdsJson)
        }
        assertEquals(4, allMockQIds.toSet().size)
        assertTrue(allMockQIds.all { it in store.questions.keys })
    }
}
