package com.lexivact.app.data.repository

import com.lexivact.app.data.local.BackupManager
import com.lexivact.app.data.local.ContentSources
import com.lexivact.app.data.local.DailyStudyLogEntity
import com.lexivact.app.data.local.DiagnosticSnapshotEntity
import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.FullBackupV1
import com.lexivact.app.data.local.GrammarModuleEntity
import com.lexivact.app.data.local.MockAttemptEntity
import com.lexivact.app.data.local.MockExamEntity
import com.lexivact.app.data.local.OfflineGlossaryEntity
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.ReadingHighlightEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.data.local.UserProfileEntity
import com.lexivact.app.data.local.VocabItemEntity
import com.lexivact.app.data.local.VocabSrsStateEntity
import com.lexivact.app.domain.diagnostic.CefrStartBand
import com.lexivact.app.domain.diagnostic.Confidence
import com.lexivact.app.domain.diagnostic.DiagnosticAnswer
import com.lexivact.app.domain.diagnostic.DiagnosticSection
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
import com.lexivact.app.domain.srs.SrsGrade
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
    val questionsFlow = MutableStateFlow<List<QuestionEntity>>(emptyList())
    val errorsFlow = MutableStateFlow<List<ErrorLogEntity>>(emptyList())
    val mockExamsFlow = MutableStateFlow<List<MockExamEntity>>(emptyList())
    val mockAttemptsFlow = MutableStateFlow<List<MockAttemptEntity>>(emptyList())
    val dailyLogsFlow = MutableStateFlow<List<DailyStudyLogEntity>>(emptyList())
    val snapshotsFlow = MutableStateFlow<List<DiagnosticSnapshotEntity>>(emptyList())
    val highlightsFlow = MutableStateFlow<Map<String, ReadingHighlightEntity>>(emptyMap())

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
    val diagnosticSnapshots = linkedMapOf<String, DiagnosticSnapshotEntity>()
    val readingHighlights = linkedMapOf<String, ReadingHighlightEntity>()
    var transactionCount = 0

    fun emitAll() {
        vocabFlow.value = vocab.values.toList()
        srsFlow.value = srs.values.toList()
        grammarFlow.value = grammar.values.sortedBy { it.orderIndex }
        passagesFlow.value = passages.values.toList()
        questionsFlow.value = questions.values.toList()
        errorsFlow.value = errors.values.toList()
        mockExamsFlow.value = mockExams.values.toList()
        mockAttemptsFlow.value = mockAttempts.values.sortedByDescending { it.completedAtEpochMs }
        dailyLogsFlow.value = dailyLogs.values.sortedByDescending { it.epochDay }
        snapshotsFlow.value = diagnosticSnapshots.values.sortedByDescending { it.takenAtEpochMs }
        highlightsFlow.value = readingHighlights.toMap()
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
        val snapSnapshots = diagnosticSnapshots.toMap()
        val snapHighlights = readingHighlights.toMap()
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
            diagnosticSnapshots.clear(); diagnosticSnapshots.putAll(snapSnapshots)
            readingHighlights.clear(); readingHighlights.putAll(snapHighlights)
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

    override fun observeQuestions(): Flow<List<QuestionEntity>> = questionsFlow
    override suspend fun getAllQuestions(): List<QuestionEntity> = questions.values.toList()
    override suspend fun getQuestionsByIds(ids: List<String>): List<QuestionEntity> =
        ids.mapNotNull { questions[it] }
    override suspend fun getQuestionsByModule(moduleId: String, difficulty: String?): List<QuestionEntity> =
        questions.values.filter { it.moduleId == moduleId && (difficulty == null || it.difficulty == difficulty) }
    override suspend fun getQuestionsByPassage(passageId: String): List<QuestionEntity> =
        questions.values.filter { it.passageId == passageId }
    override suspend fun upsertQuestions(questions: List<QuestionEntity>) {
        questions.forEach { this.questions[it.id] = it }
        questionsFlow.value = this.questions.values.toList()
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

    override fun observeDiagnosticSnapshots(): Flow<List<DiagnosticSnapshotEntity>> = snapshotsFlow
    override suspend fun getAllDiagnosticSnapshots(): List<DiagnosticSnapshotEntity> =
        diagnosticSnapshots.values.sortedByDescending { it.takenAtEpochMs }
    override suspend fun upsertDiagnosticSnapshots(snapshots: List<DiagnosticSnapshotEntity>) {
        snapshots.forEach { diagnosticSnapshots[it.id] = it }
        snapshotsFlow.value = diagnosticSnapshots.values.sortedByDescending { it.takenAtEpochMs }
    }

    override suspend fun deleteVocabById(id: String) {
        vocab.remove(id)
        vocabFlow.value = vocab.values.toList()
    }

    override suspend fun deleteSrsByVocabId(vocabId: String) {
        srs.remove(vocabId)
        srsFlow.value = srs.values.toList()
    }

    override fun observeReadingHighlight(passageId: String): Flow<ReadingHighlightEntity?> =
        highlightsFlow.map { it[passageId] }

    override suspend fun getReadingHighlight(passageId: String): ReadingHighlightEntity? =
        readingHighlights[passageId]

    override suspend fun getAllReadingHighlights(): List<ReadingHighlightEntity> =
        readingHighlights.values.toList()

    override suspend fun upsertReadingHighlights(highlights: List<ReadingHighlightEntity>) {
        highlights.forEach { readingHighlights[it.passageId] = it }
        highlightsFlow.value = readingHighlights.toMap()
    }

    override suspend fun deleteReadingHighlightByPassageId(passageId: String) {
        readingHighlights.remove(passageId)
        highlightsFlow.value = readingHighlights.toMap()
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

        // savedQuestionIds exposed directly on PackImportSummary for instant AI drill launching
        assertEquals(2, sum1.savedQuestionIds.size)
        assertEquals(2, sum2.savedQuestionIds.size)
        assertTrue(sum1.savedQuestionIds.all { it in store.questions.keys })
        assertTrue(sum2.savedQuestionIds.all { it in store.questions.keys })
        assertTrue(sum1.savedQuestionIds.intersect(sum2.savedQuestionIds.toSet()).isEmpty())
    }

    @Test
    fun observeStandaloneReadingPassages_excludesMockDiagnosticAndClozePassages() = runTest {
        val store = InMemoryStudyStore()
        store.passages["p_vact_ok"] = ReadingPassageEntity(
            id = "p_vact_ok", title = "VACT Standalone", phase = ExamPhase.VACT.name, cefrLevel = "B2", textType = "ARTICLE"
        )
        store.passages["p_thpt_ok"] = ReadingPassageEntity(
            id = "p_thpt_ok", title = "THPT Standalone", phase = ExamPhase.THPTQG.name, cefrLevel = "B2", textType = "ARTICLE"
        )
        store.passages["p_mock"] = ReadingPassageEntity(
            id = "p_mock", title = "Mock Passage", phase = ExamPhase.VACT.name, cefrLevel = "B2", textType = "ARTICLE"
        )
        store.passages["p_diag"] = ReadingPassageEntity(
            id = "p_diag", title = "Diagnostic Passage", phase = ExamPhase.VACT.name, cefrLevel = "B2", textType = "ARTICLE"
        )
        store.passages["p_ad_cloze"] = ReadingPassageEntity(
            id = "p_ad_cloze", title = "Ad Cloze", phase = ExamPhase.THPTQG.name, cefrLevel = "B1+", textType = "AD"
        )
        store.passages["p_empty_reading"] = ReadingPassageEntity(
            id = "p_empty_reading", title = "Imported Reading Only", phase = ExamPhase.VACT.name, cefrLevel = "C1", textType = "ESSAY"
        )
        store.passages["p_empty_leaflet"] = ReadingPassageEntity(
            id = "p_empty_leaflet", title = "Empty Leaflet", phase = ExamPhase.THPTQG.name, cefrLevel = "B1+", textType = "LEAFLET"
        )

        store.questions["q_vact_r"] = makeQuestion("q_vact_r", QuestionType.VACT_READING, ExamPhase.VACT)
            .copy(passageId = "p_vact_ok", difficulty = "STARTER")
        store.questions["q_thpt_r"] = makeQuestion("q_thpt_r", QuestionType.THPT_READING, ExamPhase.THPTQG)
            .copy(passageId = "p_thpt_ok", difficulty = "STARTER")
        store.questions["q_mock_r"] = makeQuestion("q_mock_r", QuestionType.VACT_READING, ExamPhase.VACT)
            .copy(passageId = "p_mock", difficulty = "MOCK")
        store.questions["q_diag_r"] = makeQuestion("q_diag_r", QuestionType.VACT_READING, ExamPhase.VACT)
            .copy(passageId = "p_diag", difficulty = "DIAGNOSTIC")
        store.questions["q_ad"] = makeQuestion("q_ad", QuestionType.THPT_AD_CLOZE, ExamPhase.THPTQG)
            .copy(passageId = "p_ad_cloze", difficulty = "STARTER")

        store.mockExams["mock_1"] = MockExamEntity(
            id = "mock_1",
            title = "VACT Mock 1",
            phase = ExamPhase.VACT.name,
            durationMinutes = 40,
            questionIdsJson = """["q_mock_r"]"""
        )
        store.emitAll()

        val repo = StudyRepository(store, BackupManager())
        val standaloneIds = repo.observeStandaloneReadingPassages().first().map { it.id }.toSet()

        assertEquals(setOf("p_vact_ok", "p_thpt_ok", "p_empty_reading"), standaloneIds)
        assertEquals(listOf("p_thpt_ok"), repo.getStandaloneReadingPassages(ExamPhase.THPTQG).map { it.id })
    }

    @Test
    fun observeDashboard_countsActivePhaseStandalonePassagesAndScalesMiniMockScores() = runTest {
        val store = InMemoryStudyStore()
        store.upsertProfile(
            UserProfileEntity(
                id = 1,
                currentPhase = ExamPhase.VACT.name,
                diagnosticBaselineOutOf30 = 18
            )
        )
        store.passages["p_v1"] = ReadingPassageEntity(
            id = "p_v1", title = "V1", phase = ExamPhase.VACT.name, cefrLevel = "B2", textType = "ARTICLE", completed = true
        )
        store.passages["p_v2"] = ReadingPassageEntity(
            id = "p_v2", title = "V2", phase = ExamPhase.VACT.name, cefrLevel = "B2", textType = "SCIENCE", completed = false
        )
        store.passages["p_t1"] = ReadingPassageEntity(
            id = "p_t1", title = "T1", phase = ExamPhase.THPTQG.name, cefrLevel = "B2", textType = "ARTICLE", completed = false
        )
        store.passages["p_mock"] = ReadingPassageEntity(
            id = "p_mock", title = "M1", phase = ExamPhase.VACT.name, cefrLevel = "B2", textType = "ARTICLE", completed = false
        )
        store.questions["q_m1"] = makeQuestion("q_m1", QuestionType.VACT_READING, ExamPhase.VACT)
            .copy(passageId = "p_mock", difficulty = "MOCK")
        store.mockExams["m_1"] = MockExamEntity(
            id = "m_1", title = "Mock 1", phase = ExamPhase.VACT.name, durationMinutes = 40, questionIdsJson = """["q_m1"]"""
        )

        // 15-Q Mini-Mock with 12/15 correct -> scales to 24/30 (NOT raw 12!)
        store.mockAttempts["a_mini"] = MockAttemptEntity(
            id = "a_mini",
            examId = "synthetic_mini_mock_100",
            phase = ExamPhase.VACT.name,
            rawCorrect = 12,
            totalQuestions = 15,
            scaledScore = 240.0,
            maxScaledScore = 300.0,
            completedAtEpochMs = 2000L
        )
        // Corrupt/empty 0-question attempt must be ignored
        store.mockAttempts["a_zero"] = MockAttemptEntity(
            id = "a_zero",
            examId = "bad_attempt",
            phase = ExamPhase.VACT.name,
            rawCorrect = 0,
            totalQuestions = 0,
            scaledScore = 0.0,
            maxScaledScore = 300.0,
            completedAtEpochMs = 3000L
        )
        store.emitAll()

        val repo = StudyRepository(store, BackupManager(), todayEpochDayProvider = { 100L })
        val vactDash = repo.observeDashboard(100L).first()
        assertEquals(2, vactDash.totalReadingCount)
        assertEquals(1, vactDash.completedReadingCount)
        // Scaled 24/30 with baseline 18/30 and no drill history:
        // (0.70 * 24 + 0.15 * 18) / 0.85 = 22.94 -> 23 (whereas unscaled 12/15 would corrupt to 13!)
        assertEquals(23, vactDash.predictedVactScore)

        // Switching to THPTQG phase counts ONLY standalone THPTQG passages (1 total, 0 completed)
        repo.updateProfile { it.copy(currentPhase = ExamPhase.THPTQG.name) }
        val thptDash = repo.observeDashboard(100L).first()
        assertEquals(1, thptDash.totalReadingCount)
        assertEquals(0, thptDash.completedReadingCount)
    }

    @Test
    fun standaloneTypeAndModuleQueries_excludeMockAndDiagnosticQuestions() = runTest {
        val store = InMemoryStudyStore()
        store.questions["q_ad_drill"] = makeQuestion("q_ad_drill", QuestionType.THPT_AD_CLOZE, ExamPhase.THPTQG)
            .copy(difficulty = "STARTER")
        store.questions["q_ad_mock_diff"] = makeQuestion("q_ad_mock_diff", QuestionType.THPT_AD_CLOZE, ExamPhase.THPTQG)
            .copy(difficulty = "MOCK")
        store.questions["q_ad_in_exam"] = makeQuestion("q_ad_in_exam", QuestionType.THPT_AD_CLOZE, ExamPhase.THPTQG)
            .copy(difficulty = "STARTER")
        store.questions["q_mod_starter"] = makeQuestion("q_mod_starter", QuestionType.VACT_WORD_CHOICE, ExamPhase.VACT)
            .copy(moduleId = "gm_01", difficulty = "STARTER")
        store.questions["q_mod_adv"] = makeQuestion("q_mod_adv", QuestionType.VACT_WORD_CHOICE, ExamPhase.VACT)
            .copy(moduleId = "gm_01", difficulty = "ADVANCED")
        store.questions["q_mod_diag"] = makeQuestion("q_mod_diag", QuestionType.VACT_WORD_CHOICE, ExamPhase.VACT)
            .copy(moduleId = "gm_01", difficulty = "DIAGNOSTIC")
        store.questions["q_mod_mock"] = makeQuestion("q_mod_mock", QuestionType.VACT_WORD_CHOICE, ExamPhase.VACT)
            .copy(moduleId = "gm_01", difficulty = "MOCK")
        store.mockExams["mock_thpt"] = MockExamEntity(
            id = "mock_thpt",
            title = "THPT Mock",
            phase = ExamPhase.THPTQG.name,
            durationMinutes = 50,
            questionIdsJson = """["q_ad_in_exam","q_mod_mock"]"""
        )
        store.emitAll()

        val repo = StudyRepository(store, BackupManager())

        val adDrills = repo.getStandaloneQuestionsByType(QuestionType.THPT_AD_CLOZE)
        assertEquals(listOf("q_ad_drill"), adDrills.map { it.id })

        val counts = repo.getStandaloneQuestionCountsByType()
        assertEquals(1, counts[QuestionType.THPT_AD_CLOZE])
        assertEquals(2, counts[QuestionType.VACT_WORD_CHOICE])

        val modulePractice = repo.getQuestionsForModule("gm_01", null)
        assertEquals(setOf("q_mod_starter", "q_mod_adv"), modulePractice.map { it.id }.toSet())
    }

    @Test
    fun buildSyntheticMiniMock_excludesDiagnosticAndMockAndRotatesAcrossDaysAndAttempts() = runTest {
        val store = InMemoryStudyStore()
        (1..25).forEach { i ->
            val id = "q_drill_${i.toString().padStart(2, '0')}"
            store.questions[id] = makeQuestion(id, QuestionType.VACT_WORD_CHOICE, ExamPhase.VACT)
                .copy(difficulty = "STARTER")
        }
        store.questions["q_diag_01"] = makeQuestion("q_diag_01", QuestionType.VACT_WORD_CHOICE, ExamPhase.VACT)
            .copy(difficulty = "DIAGNOSTIC")
        store.questions["q_mock_01"] = makeQuestion("q_mock_01", QuestionType.VACT_WORD_CHOICE, ExamPhase.VACT)
            .copy(difficulty = "MOCK")
        store.questions["q_exam_ref"] = makeQuestion("q_exam_ref", QuestionType.VACT_WORD_CHOICE, ExamPhase.VACT)
            .copy(difficulty = "STARTER")
        store.mockExams["vact_m1"] = MockExamEntity(
            id = "vact_m1",
            title = "VACT Mock",
            phase = ExamPhase.VACT.name,
            durationMinutes = 40,
            questionIdsJson = """["q_mock_01","q_exam_ref"]"""
        )
        // Even an unresolved error pointing at a DIAGNOSTIC question must never leak into Mini-Mock
        store.errors["q_diag_01"] = ErrorLogEntity(
            questionId = "q_diag_01",
            trapTag = "T_DIAG",
            stage = 0,
            nextReviewEpochDay = 90L,
            resolved = false,
            wrongCount = 5
        )
        store.emitAll()

        val repo = StudyRepository(store, BackupManager())
        val day100 = repo.buildSyntheticMiniMock(count = 15, todayEpochDay = 100L)
        val day101 = repo.buildSyntheticMiniMock(count = 15, todayEpochDay = 101L)

        assertEquals(15, day100.questionIds.size)
        assertFalse(day100.questionIds.contains("q_diag_01"))
        assertFalse(day100.questionIds.contains("q_mock_01"))
        assertFalse(day100.questionIds.contains("q_exam_ref"))
        assertFalse("Repeated Mini-Mocks on consecutive days must rotate IDs", day100.questionIds == day101.questionIds)

        // Completing a synthetic mini-mock on the same day also rotates the next one
        store.upsertMockAttempts(
            listOf(
                MockAttemptEntity(
                    id = "att_mini_1",
                    examId = day100.id,
                    phase = ExamPhase.VACT.name,
                    rawCorrect = 11,
                    totalQuestions = 15,
                    scaledScore = 220.0,
                    maxScaledScore = 300.0,
                    completedAtEpochMs = 5000L
                )
            )
        )
        val day100SecondRun = repo.buildSyntheticMiniMock(count = 15, todayEpochDay = 100L)
        assertFalse(
            "Repeated Mini-Mocks on the same day after an attempt must rotate IDs",
            day100.questionIds == day100SecondRun.questionIds
        )
    }

    @Test
    fun grammarMastery_requiresMinSamplesAndDiagnosticSolidDoesNotAutoMaster() = runTest {
        val store = InMemoryStudyStore()
        store.grammar["gm_01"] = GrammarModuleEntity(
            id = "gm_01",
            orderIndex = 1,
            title = "Subject-Verb Agreement",
            coreIdeaVi = "Core",
            starterQuestionCount = 12,
            masteryTier = MasteryTier.GAP.name,
            mastered = false
        )
        store.grammar["gm_02"] = GrammarModuleEntity(
            id = "gm_02",
            orderIndex = 2,
            title = "Tenses",
            coreIdeaVi = "Core",
            starterQuestionCount = 12,
            masteryTier = MasteryTier.RUSTY.name,
            mastered = false
        )
        store.emitAll()

        val repo = StudyRepository(store, BackupManager(), todayEpochDayProvider = { 100L })

        // Onboarding diagnostic marks gm_02 as SOLID (fast-skim) but MUST NOT set mastered = true
        repo.completeDiagnosticOnboarding(
            answers = listOf(
                DiagnosticAnswer("d1", "gm_01", DiagnosticSection.GRAMMAR, isCorrect = false, confidence = Confidence.UNSURE, elapsedSeconds = 25),
                DiagnosticAnswer("d2", "gm_02", DiagnosticSection.GRAMMAR, isCorrect = true, confidence = Confidence.SURE, elapsedSeconds = 18)
            )
        )
        assertEquals(MasteryTier.GAP.name, store.grammar["gm_01"]?.masteryTier)
        assertFalse(store.grammar["gm_01"]!!.mastered)
        assertEquals(MasteryTier.SOLID.name, store.grammar["gm_02"]?.masteryTier)
        assertFalse("Diagnostic SOLID must not auto-master before real drill completion", store.grammar["gm_02"]!!.mastered)

        // Answering 1/1 correct on GAP module gm_01 MUST NOT mark it mastered or SOLID
        val q = makeQuestion("q_gm1", QuestionType.VACT_WORD_CHOICE, ExamPhase.VACT).copy(moduleId = "gm_01")
        repo.recordQuestionAnswer(q, selectedOptionIndex = 0)
        val afterOne = store.grammar["gm_01"]!!
        assertEquals(1, afterOne.practiceCorrect)
        assertEquals(1, afterOne.practiceTotal)
        assertFalse("1/1 must not mark a 12-question module mastered", afterOne.mastered)
        assertEquals(MasteryTier.GAP.name, afterOne.masteryTier)

        // Reach 10/12 (>= 80% with minSamples = 12) -> unlocks mastered = true & SOLID
        repeat(9) { repo.recordQuestionAnswer(q, selectedOptionIndex = 0) }
        repeat(2) { repo.recordQuestionAnswer(q, selectedOptionIndex = 1) }
        val afterTwelve = store.grammar["gm_01"]!!
        assertEquals(10, afterTwelve.practiceCorrect)
        assertEquals(12, afterTwelve.practiceTotal)
        assertTrue("10/12 must unlock mastery", afterTwelve.mastered)
        assertEquals(MasteryTier.SOLID.name, afterTwelve.masteryTier)
    }

    @Test
    fun buildDailyVocabQueue_ranksB2PlusBetweenB2AndC1() = runTest {
        val store = InMemoryStudyStore()
        store.upsertProfile(
            UserProfileEntity(
                id = 1,
                vocabStartBand = CefrStartBand.B2_C1_FASTTRACK.name,
                dailyNewVocabTarget = 5
            )
        )
        listOf("C1" to "v_c1", "B2+" to "v_b2p", "B2" to "v_b2", "B1" to "v_b1").forEach { (cefr, id) ->
            store.vocab[id] = VocabItemEntity(
                id = id,
                word = id,
                pos = "n",
                meaningVi = "nghia",
                cefrLevel = cefr,
                clozeSentence = "Test ____.",
                clozeAnswer = id
            )
        }
        store.emitAll()

        val repo = StudyRepository(store, BackupManager(), todayEpochDayProvider = { 100L })
        val queue = repo.buildDailyVocabQueue(100L)
        assertEquals(listOf("v_b2", "v_b2p", "v_c1", "v_b1"), queue.newCards.map { it.item.id })
    }

    @Test
    fun v102_recordStudyMinutesAndMockAutoLog_respectClampingAndAntiDoubleCount() = runTest {
        val store = InMemoryStudyStore()
        var mutations = 0
        val repo = StudyRepository(
            store = store,
            backupManager = BackupManager(),
            todayEpochDayProvider = { 200L },
            clockEpochMs = { 5_000L },
            onProgressMutated = { mutations++ }
        )

        val log1 = repo.recordStudyMinutes(25, epochDay = 200L)
        assertEquals(25, log1.studyMinutes)
        assertEquals(1, store.profileFlow.value?.currentStreak)
        assertEquals(1, mutations)

        // Mock with autoLogStudyMinutes = false (Pomodoro active) must NOT add minutes
        val q = makeQuestion("qm1", QuestionType.VACT_WORD_CHOICE, ExamPhase.VACT)
        store.upsertQuestions(listOf(q))
        repo.submitMockAttempt(
            examId = "vm1",
            phase = ExamPhase.VACT,
            responses = listOf(com.lexivact.app.domain.exam.MockQuestionResponse("qm1", QuestionType.VACT_WORD_CHOICE, true, 40)),
            selectedIndicesByQuestionId = mapOf("qm1" to 0),
            durationSeconds = 600,
            autoLogStudyMinutes = false,
            todayEpochDay = 200L
        )
        assertEquals(25, store.dailyLogs[200L]?.studyMinutes)

        // Mock with autoLogStudyMinutes = true adds rounded minutes (600s = 10m)
        repo.submitMockAttempt(
            examId = "vm1",
            phase = ExamPhase.VACT,
            responses = listOf(com.lexivact.app.domain.exam.MockQuestionResponse("qm1", QuestionType.VACT_WORD_CHOICE, true, 40)),
            selectedIndicesByQuestionId = mapOf("qm1" to 0),
            durationSeconds = 600,
            autoLogStudyMinutes = true,
            todayEpochDay = 200L
        )
        assertEquals(35, store.dailyLogs[200L]?.studyMinutes)
    }

    @Test
    fun v102_completeDiagnosticRetake_preservesMasteredAndBackupRoundTripsSnapshots() = runTest {
        val store = InMemoryStudyStore()
        var nowMs = 1_000L
        store.upsertGrammarModules(
            listOf(
                GrammarModuleEntity("gm_01", 1, "Thì động từ", "Core", phase = ExamPhase.VACT.name, masteryTier = MasteryTier.GAP.name, practiceCorrect = 2, practiceTotal = 5, mastered = false),
                GrammarModuleEntity("gm_02", 2, "Bị động", "Core", phase = ExamPhase.VACT.name, masteryTier = MasteryTier.SOLID.name, practiceCorrect = 11, practiceTotal = 12, mastered = true)
            )
        )
        store.upsertProfile(
            UserProfileEntity(
                id = 1,
                onboardingCompleted = true,
                diagnosticBaselineOutOf30 = 15
            )
        )
        val repo = StudyRepository(
            store = store,
            backupManager = BackupManager(),
            todayEpochDayProvider = { 130L },
            clockEpochMs = { nowMs++ }
        )

        // Retake without prior snapshot (simulates v1.0.1 upgrader)
        val outcome = repo.completeDiagnosticRetake(
            answers = listOf(
                DiagnosticAnswer("d1", "gm_01", DiagnosticSection.GRAMMAR, isCorrect = true, confidence = Confidence.SURE, elapsedSeconds = 15),
                DiagnosticAnswer("d2", "gm_02", DiagnosticSection.GRAMMAR, isCorrect = false, confidence = Confidence.UNSURE, elapsedSeconds = 35)
            ),
            todayEpochDay = 130L
        )

        // gm_01 upgraded GAP -> SOLID, practice counts untouched
        assertEquals(MasteryTier.SOLID.name, store.grammar["gm_01"]?.masteryTier)
        assertEquals(2, store.grammar["gm_01"]?.practiceCorrect)
        assertEquals(5, store.grammar["gm_01"]?.practiceTotal)
        // gm_02 already mastered=true -> preserved as SOLID & mastered=true despite missing diagnostic Q
        assertEquals(MasteryTier.SOLID.name, store.grammar["gm_02"]?.masteryTier)
        assertTrue(store.grammar["gm_02"]!!.mastered)
        assertEquals(11, store.grammar["gm_02"]?.practiceCorrect)
        assertEquals(listOf("gm_02"), outcome.diff.preservedMasteredModuleIds)
        assertEquals(listOf("gm_01"), outcome.diff.upgradedModules.map { it.moduleId })
        assertEquals(1, store.diagnosticSnapshots.size)

        // Backup round-trip preserves diagnosticSnapshots
        val exported = repo.exportBackupJson("1.0.2")
        store.diagnosticSnapshots.clear()
        store.emitAll()
        assertTrue(repo.restoreBackupJson(exported).isSuccess)
        assertEquals(1, store.diagnosticSnapshots.size)
    }

    @Test
    fun readingHighlights_togglePersistClearAndRoundTripBackup() = runTest {
        val store = InMemoryStudyStore()
        var nowMs = 5_000_000L
        val repo = StudyRepository(
            store = store,
            backupManager = BackupManager(),
            todayEpochDayProvider = { 200L },
            clockEpochMs = { nowMs++ }
        )

        val afterAdd1 = repo.togglePassageHighlight("p_read_1", "0:3")
        val afterAdd2 = repo.togglePassageHighlight("p_read_1", "1:7")
        assertEquals(setOf("0:3", "1:7"), afterAdd2)
        assertEquals(setOf("0:3"), afterAdd1)

        // Backup & restore preserves highlights
        val exported = repo.exportBackupJson("1.1.0")
        repo.clearPassageHighlights("p_read_1")
        assertTrue(repo.observePassageHighlights("p_read_1").first().isEmpty())

        assertTrue(repo.restoreBackupJson(exported).isSuccess)
        assertEquals(setOf("0:3", "1:7"), repo.observePassageHighlights("p_read_1").first())

        // Toggling an existing key removes it
        val afterToggleOff = repo.togglePassageHighlight("p_read_1", "0:3")
        assertEquals(setOf("1:7"), afterToggleOff)
    }

    @Test
    fun weeklyBackupReminder_triggersAfter7DaysAndResetsOnExportOrDismiss() = runTest {
        val store = InMemoryStudyStore()
        val day100EpochMs = java.time.LocalDate.ofEpochDay(100L)
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val day108EpochMs = java.time.LocalDate.ofEpochDay(108L)
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        var currentDay = 100L
        var currentMs = day100EpochMs

        store.upsertProfile(
            UserProfileEntity(
                id = 1,
                onboardingCompleted = true,
                lastBackupEpochMs = 0L
            )
        )
        store.upsertDailyLogs(
            listOf(DailyStudyLogEntity(epochDay = 100L, studyMinutes = 30))
        )

        val repo = StudyRepository(
            store = store,
            backupManager = BackupManager(),
            todayEpochDayProvider = { currentDay },
            clockEpochMs = { currentMs }
        )

        // Day 100 (day 0 of activity): no reminder yet
        assertFalse(repo.observeDashboard(todayEpochDay = 100L).first().showWeeklyBackupReminder)

        // Day 107 (7 days without any backup): reminder triggers
        assertTrue(repo.observeDashboard(todayEpochDay = 107L).first().showWeeklyBackupReminder)

        // Dismiss for 7 days -> hidden on day 107..113, returns on day 114
        currentDay = 107L
        repo.dismissBackupReminderForDays(7, todayEpochDay = 107L)
        assertFalse(repo.observeDashboard(todayEpochDay = 107L).first().showWeeklyBackupReminder)
        assertFalse(repo.observeDashboard(todayEpochDay = 113L).first().showWeeklyBackupReminder)
        assertTrue(repo.observeDashboard(todayEpochDay = 114L).first().showWeeklyBackupReminder)

        // Export recorded on day 108 -> hides reminder until day 115
        currentMs = day108EpochMs
        repo.recordBackupExported()
        val dash108 = repo.observeDashboard(todayEpochDay = 108L).first()
        assertFalse(dash108.showWeeklyBackupReminder)
        assertEquals(0, dash108.daysSinceLastBackup)
        assertTrue(repo.observeDashboard(todayEpochDay = 115L).first().showWeeklyBackupReminder)
    }

    @Test
    fun customMixedDrill_balancesTypesRespectsFiltersAndNeverLeaksMockOrDiagnostic() = runTest {
        val store = InMemoryStudyStore()
        val questions = listOf(
            makeQuestion("err_1", QuestionType.VACT_ERROR_ID),
            makeQuestion("err_2", QuestionType.VACT_ERROR_ID),
            makeQuestion("err_3", QuestionType.VACT_ERROR_ID),
            makeQuestion("cls_1", QuestionType.VACT_CLOSEST_MEANING),
            makeQuestion("cls_2", QuestionType.VACT_CLOSEST_MEANING),
            makeQuestion("mock_err", QuestionType.VACT_ERROR_ID).copy(difficulty = "MOCK"),
            makeQuestion("diag_err", QuestionType.VACT_ERROR_ID).copy(difficulty = "DIAGNOSTIC"),
            makeQuestion("in_mock_exam", QuestionType.VACT_ERROR_ID)
        )
        store.upsertQuestions(questions)
        store.upsertMockExams(
            listOf(
                MockExamEntity(
                    id = "m1",
                    title = "Mock 1",
                    phase = "VACT",
                    durationMinutes = 35,
                    questionIdsJson = """["in_mock_exam"]"""
                )
            )
        )
        store.upsertErrors(
            listOf(
                ErrorLogEntity(questionId = "err_2", trapTag = "T1", resolved = false, wrongCount = 2),
                ErrorLogEntity(questionId = "cls_2", trapTag = "T2", resolved = true, wrongCount = 1)
            )
        )
        val repo = StudyRepository(store = store, todayEpochDayProvider = { 500L })

        val mixed = repo.buildCustomMixedDrill(
            types = setOf(QuestionType.VACT_ERROR_ID, QuestionType.VACT_CLOSEST_MEANING),
            count = 4,
            filter = com.lexivact.app.data.repository.CustomDrillFilter.ALL,
            seed = 500L
        )
        assertEquals(4, mixed.size)
        assertEquals(2, mixed.count { it.type == QuestionType.VACT_ERROR_ID.name })
        assertEquals(2, mixed.count { it.type == QuestionType.VACT_CLOSEST_MEANING.name })
        val leakedIds = setOf("mock_err", "diag_err", "in_mock_exam")
        assertTrue(mixed.none { it.id in leakedIds })

        // MISTAKES_ONLY filter returns only error-logged questions
        val mistakesOnly = repo.buildCustomMixedDrill(
            types = setOf(QuestionType.VACT_ERROR_ID, QuestionType.VACT_CLOSEST_MEANING),
            count = 10,
            filter = com.lexivact.app.data.repository.CustomDrillFilter.MISTAKES_ONLY
        )
        assertEquals(setOf("err_2", "cls_2"), mistakesOnly.map { it.id }.toSet())

        // UNSEEN_FIRST puts non-error questions before error-logged ones
        val unseenFirst = repo.buildCustomMixedDrill(
            types = setOf(QuestionType.VACT_ERROR_ID),
            count = 2,
            filter = com.lexivact.app.data.repository.CustomDrillFilter.UNSEEN_FIRST
        )
        assertTrue(unseenFirst.none { it.id == "err_2" })
    }

    @Test
    fun manualVocabCrud_createsEditsPromotesSeedAndDeletesWithSrsState() = runTest {
        val store = InMemoryStudyStore()
        var nowMs = 10_000L
        store.upsertVocab(
            listOf(
                VocabItemEntity(
                    id = "seed_v1",
                    word = "resilient",
                    pos = "adj",
                    ipa = "/rɪˈzɪl.jənt/",
                    meaningVi = "kiên cường",
                    clozeSentence = "Communities stay ____ after floods.",
                    clozeAnswer = "resilient",
                    source = ContentSources.SEED,
                    createdAtEpochMs = 1000L
                )
            )
        )
        val repo = StudyRepository(store = store, clockEpochMs = { nowMs++ }, todayEpochDayProvider = { 300L })

        // Create new vocab without ____ -> auto-generates cloze blank
        val created = repo.saveManualVocab(
            com.lexivact.app.data.repository.ManualVocabInput(
                word = "pragmatic",
                pos = "adj",
                ipa = "/præɡˈmæt.ɪk/",
                meaningVi = "thực tế",
                clozeSentence = "We need a pragmatic solution right now."
            )
        ).getOrThrow()
        assertEquals(ContentSources.CUSTOM, created.source)
        assertEquals("We need a ____ solution right now.", created.clozeSentence)
        assertEquals("pragmatic", created.clozeAnswer)

        // Duplicate create fails cleanly
        val dup = repo.saveManualVocab(
            com.lexivact.app.data.repository.ManualVocabInput(
                word = "Pragmatic",
                pos = "adj",
                meaningVi = "thực dụng"
            )
        )
        assertTrue(dup.isFailure)

        // Edit SEED item -> promotes to CUSTOM so seed updates never overwrite it
        val edited = repo.saveManualVocab(
            com.lexivact.app.data.repository.ManualVocabInput(
                id = "seed_v1",
                word = "resilient",
                pos = "adj",
                ipa = "/rɪˈzɪl.jənt/",
                meaningVi = "kiên cường, bền bỉ",
                clozeSentence = "Coastal mangroves are ____ against storms.",
                spellingTrapNote = "Một chữ s, một chữ l."
            )
        ).getOrThrow()
        assertEquals("seed_v1", edited.id)
        assertEquals(ContentSources.CUSTOM, edited.source)
        assertEquals(1000L, edited.createdAtEpochMs)
        assertEquals("Coastal mangroves are ____ against storms.", edited.clozeSentence)

        // Flashcard review updates SRS & daily streak, passive listening preserves SRS
        val fcOutcome = repo.submitFlashcardReview(
            vocabId = created.id,
            grade = SrsGrade.GOOD,
            markVocabBlockDone = true,
            studyMinutesDelta = 5,
            todayEpochDay = 300L
        )
        assertEquals(1, fcOutcome.updatedState.repetitions)
        assertTrue(fcOutcome.checklist.vocabBlockDone)

        val srsBeforePassive = store.srs[created.id]
        repo.recordPassiveListeningProgress(studyMinutesDelta = 3, todayEpochDay = 300L)
        assertEquals(srsBeforePassive, store.srs[created.id])
        assertEquals(8, store.dailyLogs[300L]?.studyMinutes)

        // Weak vocab & unresolved errors export queries
        store.upsertSrsStates(
            listOf(
                VocabSrsStateEntity(vocabId = created.id, lapses = 3, intervalDays = 1, easeFactor = 1.8),
                VocabSrsStateEntity(vocabId = "seed_v1", lapses = 1, intervalDays = 6, easeFactor = 2.5)
            )
        )
        val weak = repo.getWeakVocabForExport(minLapses = 2)
        assertEquals(listOf(created.id), weak.map { it.item.id })

        // Delete removes both vocab & SRS state
        assertTrue(repo.deleteVocabItem(created.id))
        assertFalse(created.id in store.vocab)
        assertFalse(created.id in store.srs)
    }

    @Test
    fun customMixedDrill_differentSeedsProduceFreshQuestionSelectionAndOrder() = runTest {
        val store = InMemoryStudyStore()
        val questions = (1..12).map { idx ->
            makeQuestion("err_${idx.toString().padStart(2, '0')}", QuestionType.VACT_ERROR_ID)
        }
        store.upsertQuestions(questions)
        val repo = StudyRepository(store = store, todayEpochDayProvider = { 500L })

        val run1 = repo.buildCustomMixedDrill(
            types = setOf(QuestionType.VACT_ERROR_ID),
            count = 6,
            filter = com.lexivact.app.data.repository.CustomDrillFilter.ALL,
            seed = 1001L
        ).map { it.id }
        val run2 = repo.buildCustomMixedDrill(
            types = setOf(QuestionType.VACT_ERROR_ID),
            count = 6,
            filter = com.lexivact.app.data.repository.CustomDrillFilter.ALL,
            seed = 1002L
        ).map { it.id }

        assertEquals(6, run1.size)
        assertEquals(6, run2.size)
        assertFalse("Different session seeds should yield fresh drill order/selection", run1 == run2)
    }
}
