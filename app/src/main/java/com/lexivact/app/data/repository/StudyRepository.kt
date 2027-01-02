package com.lexivact.app.data.repository

import androidx.room.withTransaction
import com.lexivact.app.data.local.BackupManager
import com.lexivact.app.data.local.ContentSources
import com.lexivact.app.data.local.DailyStudyLogEntity
import com.lexivact.app.data.local.DiagnosticSnapshotEntity
import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.FullBackupV1
import com.lexivact.app.data.local.GrammarModuleEntity
import com.lexivact.app.data.local.LexiVactDatabase
import com.lexivact.app.data.local.MockAttemptEntity
import com.lexivact.app.data.local.MockExamEntity
import com.lexivact.app.data.local.OfflineGlossaryEntity
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.ReadingHighlightEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.data.local.UserProfileEntity
import com.lexivact.app.data.local.VocabItemEntity
import com.lexivact.app.data.local.VocabSrsStateEntity
import com.lexivact.app.data.local.toEntity
import com.lexivact.app.domain.analytics.DiagnosticRetakeDiff
import com.lexivact.app.domain.analytics.StudyAnalyticsEngine
import com.lexivact.app.domain.diagnostic.CefrStartBand
import com.lexivact.app.domain.diagnostic.DiagnosticAnswer
import com.lexivact.app.domain.diagnostic.DiagnosticEngine
import com.lexivact.app.domain.diagnostic.DiagnosticReport
import com.lexivact.app.domain.diagnostic.MasteryTier
import com.lexivact.app.domain.errorlog.ErrorLogScheduler
import com.lexivact.app.domain.exam.ExamScoringEngine
import com.lexivact.app.domain.exam.MockQuestionResponse
import com.lexivact.app.domain.exam.MockScoreReport
import com.lexivact.app.domain.io.CsvVocabParser
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.LexiVactPackV1
import com.lexivact.app.domain.model.MockExamSeedDto
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.QuestionType
import com.lexivact.app.domain.model.VocabSeedDto
import com.lexivact.app.domain.reading.SimpleLemmatizer
import com.lexivact.app.domain.srs.Sm2Scheduler
import com.lexivact.app.domain.srs.SrsCardState
import com.lexivact.app.domain.srs.SrsGrade
import com.lexivact.app.domain.srs.TypingDiffGrader
import com.lexivact.app.domain.srs.TypingGradeResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

enum class DailyBlock {
    VOCAB,
    GRAMMAR,
    READING
}

data class DailyChecklistState(
    val epochDay: Long,
    val studyMinutes: Int = 0,
    val vocabBlockDone: Boolean = false,
    val grammarBlockDone: Boolean = false,
    val readingBlockDone: Boolean = false,
    val vocabTypedCount: Int = 0,
    val drillAnsweredCount: Int = 0,
    val drillCorrectCount: Int = 0,
    val errorReviewedCount: Int = 0
) {
    val completedBlocks: Int
        get() = listOf(vocabBlockDone, grammarBlockDone, readingBlockDone).count { it }

    val allBlocksDone: Boolean
        get() = vocabBlockDone && grammarBlockDone && readingBlockDone
}

data class DashboardState(
    val profile: UserProfileEntity,
    val todayEpochDay: Long,
    val checklist: DailyChecklistState,
    val predictedVactScore: Int,
    val dueVocabCount: Int,
    val masteredVocabCount: Int,
    val totalVocabCount: Int,
    val dueErrorCount: Int,
    val activeErrorCount: Int,
    val masteredGrammarCount: Int,
    val totalGrammarCount: Int,
    val completedReadingCount: Int,
    val totalReadingCount: Int,
    val recentAttempts: List<MockAttemptEntity>,
    val daysUntilVact: Long?,
    val daysUntilThpt: Long?,
    val showWeeklyBackupReminder: Boolean = false,
    val daysSinceLastBackup: Int? = null
)

data class VocabStudyCard(
    val item: VocabItemEntity,
    val srsState: VocabSrsStateEntity?,
    val isNew: Boolean
)

data class VocabQueueState(
    val reviewCards: List<VocabStudyCard>,
    val newCards: List<VocabStudyCard>,
    val deferredOverdueCount: Int,
    val totalDueCount: Int,
    val effectiveNewCap: Int
) {
    val allCards: List<VocabStudyCard>
        get() = reviewCards + newCards
}

data class VocabReviewOutcome(
    val gradeResult: TypingGradeResult,
    val appliedGrade: SrsGrade,
    val updatedState: VocabSrsStateEntity,
    val checklist: DailyChecklistState
)

data class QuestionAnswerOutcome(
    val isCorrect: Boolean,
    val correctIndex: Int,
    val errorLogUpdated: ErrorLogEntity?
)

data class ReadingPassageDetail(
    val passage: ReadingPassageEntity,
    val questions: List<QuestionEntity>
)

data class ReadingWordLookupResult(
    val rawToken: String,
    val matchedCandidate: String?,
    val candidates: List<String>,
    val glossaryMatches: List<OfflineGlossaryEntity>,
    val vocabMatch: VocabItemEntity?,
    val alreadySavedInVocab: Boolean
)

data class MockExamDetail(
    val exam: MockExamEntity,
    val questions: List<QuestionEntity>
)

data class MockSubmissionResult(
    val attempt: MockAttemptEntity,
    val report: MockScoreReport,
    val loggedErrorsCount: Int
)

data class DiagnosticRetakeOutcome(
    val report: DiagnosticReport,
    val snapshot: DiagnosticSnapshotEntity,
    val diff: DiagnosticRetakeDiff
)

enum class CustomDrillFilter {
    ALL,
    MISTAKES_ONLY,
    UNSEEN_FIRST
}

data class ManualVocabInput(
    val id: String? = null,
    val word: String,
    val pos: String,
    val ipa: String = "",
    val meaningVi: String,
    val theme: String = "Tự thêm",
    val cefrLevel: String = "B2",
    val clozeSentence: String = "",
    val clozeAnswer: String = "",
    val exampleVi: String = "",
    val collocations: List<String> = emptyList(),
    val spellingTrapNote: String = ""
)

data class WeakVocabExportRow(
    val item: VocabItemEntity,
    val lapses: Int,
    val intervalDays: Int,
    val easeFactor: Double
)

data class UnresolvedErrorExportRow(
    val error: ErrorLogEntity,
    val question: QuestionEntity
)

data class PackImportSummary(
    val packId: String,
    val title: String,
    val vocabImported: Int,
    val grammarImported: Int,
    val passagesImported: Int,
    val questionsImported: Int,
    val mockExamsImported: Int,
    val skippedSeedCollisions: Int,
    val savedQuestionIds: List<String> = emptyList()
)

data class CsvImportSummary(
    val importedCount: Int,
    val updatedCount: Int,
    val skippedRows: List<Pair<Int, String>>
)

data class BackupRestoreSummary(
    val restoredVocabCount: Int,
    val restoredSrsCount: Int,
    val restoredErrorCount: Int,
    val restoredAttemptsCount: Int,
    val restoredStudyLogCount: Int,
    val appliedSeedVersionPreserved: Int,
    val needsSeedResync: Boolean
)

@Serializable
data class StoredMockResponse(
    val questionId: String,
    val type: String,
    val selectedOptionIndex: Int,
    val isCorrect: Boolean,
    val elapsedSeconds: Int
)

/**
 * Persistence boundary mirroring the Room DAOs so [StudyRepository] runs
 * transactionally on Android and deterministically in pure JVM unit tests.
 */
interface StudyPersistencePort {
    suspend fun <T> runInTransaction(block: suspend () -> T): T

    fun observeProfile(): Flow<UserProfileEntity?>
    suspend fun getProfile(): UserProfileEntity?
    suspend fun upsertProfile(profile: UserProfileEntity)

    fun observeVocab(): Flow<List<VocabItemEntity>>
    fun searchVocab(query: String): Flow<List<VocabItemEntity>>
    suspend fun getAllVocab(): List<VocabItemEntity>
    suspend fun getVocabByIds(ids: List<String>): List<VocabItemEntity>
    suspend fun upsertVocab(items: List<VocabItemEntity>)
    suspend fun deleteVocabById(id: String)

    fun observeSrsStates(): Flow<List<VocabSrsStateEntity>>
    suspend fun getAllSrsStates(): List<VocabSrsStateEntity>
    suspend fun getDueSrsCards(todayEpochDay: Long): List<VocabSrsStateEntity>
    suspend fun getSrsByVocabId(vocabId: String): VocabSrsStateEntity?
    suspend fun upsertSrsStates(states: List<VocabSrsStateEntity>)
    suspend fun deleteSrsByVocabId(vocabId: String)

    suspend fun lookupGlossaryByCandidates(candidates: List<String>): List<OfflineGlossaryEntity>

    fun observeGrammarModules(): Flow<List<GrammarModuleEntity>>
    suspend fun getAllGrammarModules(): List<GrammarModuleEntity>
    suspend fun getGrammarModuleById(id: String): GrammarModuleEntity?
    suspend fun upsertGrammarModules(modules: List<GrammarModuleEntity>)
    suspend fun updateGrammarProgress(
        id: String,
        masteryTier: String,
        practiceCorrect: Int,
        practiceTotal: Int,
        mastered: Boolean
    )

    fun observeReadingPassages(): Flow<List<ReadingPassageEntity>>
    suspend fun getAllReadingPassages(): List<ReadingPassageEntity>
    suspend fun getReadingPassageById(id: String): ReadingPassageEntity?
    suspend fun upsertReadingPassages(passages: List<ReadingPassageEntity>)
    suspend fun updateReadingState(id: String, completed: Boolean, lastReadEpochDay: Long?)

    fun observeQuestions(): Flow<List<QuestionEntity>>
    suspend fun getAllQuestions(): List<QuestionEntity>
    suspend fun getQuestionsByIds(ids: List<String>): List<QuestionEntity>
    suspend fun getQuestionsByModule(moduleId: String, difficulty: String?): List<QuestionEntity>
    suspend fun getQuestionsByPassage(passageId: String): List<QuestionEntity>
    suspend fun upsertQuestions(questions: List<QuestionEntity>)

    fun observeActiveErrors(): Flow<List<ErrorLogEntity>>
    fun observeAllErrors(): Flow<List<ErrorLogEntity>>
    suspend fun getAllErrors(): List<ErrorLogEntity>
    suspend fun getDueErrors(todayEpochDay: Long): List<ErrorLogEntity>
    suspend fun getErrorByQuestionId(questionId: String): ErrorLogEntity?
    suspend fun upsertErrors(errors: List<ErrorLogEntity>)

    fun observeMockExams(): Flow<List<MockExamEntity>>
    suspend fun getAllMockExams(): List<MockExamEntity>
    suspend fun getMockExamById(id: String): MockExamEntity?
    suspend fun upsertMockExams(exams: List<MockExamEntity>)

    fun observeMockAttempts(): Flow<List<MockAttemptEntity>>
    suspend fun getAllMockAttempts(): List<MockAttemptEntity>
    suspend fun upsertMockAttempts(attempts: List<MockAttemptEntity>)

    fun observeDailyLogs(): Flow<List<DailyStudyLogEntity>>
    suspend fun getAllDailyLogs(): List<DailyStudyLogEntity>
    suspend fun getDailyLog(epochDay: Long): DailyStudyLogEntity?
    suspend fun upsertDailyLogs(logs: List<DailyStudyLogEntity>)

    fun observeDiagnosticSnapshots(): Flow<List<DiagnosticSnapshotEntity>>
    suspend fun getAllDiagnosticSnapshots(): List<DiagnosticSnapshotEntity>
    suspend fun upsertDiagnosticSnapshots(snapshots: List<DiagnosticSnapshotEntity>)

    fun observeReadingHighlight(passageId: String): Flow<ReadingHighlightEntity?>
    suspend fun getReadingHighlight(passageId: String): ReadingHighlightEntity?
    suspend fun getAllReadingHighlights(): List<ReadingHighlightEntity>
    suspend fun upsertReadingHighlights(highlights: List<ReadingHighlightEntity>)
    suspend fun deleteReadingHighlightByPassageId(passageId: String)
}

class RoomStudyPersistenceAdapter(
    private val db: LexiVactDatabase
) : StudyPersistencePort {

    override suspend fun <T> runInTransaction(block: suspend () -> T): T =
        db.withTransaction { block() }

    override fun observeProfile(): Flow<UserProfileEntity?> =
        db.userProfileDao().observeProfile()

    override suspend fun getProfile(): UserProfileEntity? =
        db.userProfileDao().getProfile()

    override suspend fun upsertProfile(profile: UserProfileEntity) =
        db.userProfileDao().upsert(profile)

    override fun observeVocab(): Flow<List<VocabItemEntity>> =
        db.vocabDao().observeAll()

    override fun searchVocab(query: String): Flow<List<VocabItemEntity>> =
        db.vocabDao().search(query)

    override suspend fun getAllVocab(): List<VocabItemEntity> =
        db.vocabDao().getAll()

    override suspend fun getVocabByIds(ids: List<String>): List<VocabItemEntity> {
        if (ids.isEmpty()) return emptyList()
        return ids.chunked(SQLITE_IN_CHUNK_SIZE).flatMap { db.vocabDao().getByIds(it) }
    }

    override suspend fun upsertVocab(items: List<VocabItemEntity>) {
        if (items.isNotEmpty()) db.vocabDao().upsertAll(items)
    }

    override suspend fun deleteVocabById(id: String) =
        db.vocabDao().deleteById(id)

    override fun observeSrsStates(): Flow<List<VocabSrsStateEntity>> =
        db.vocabSrsDao().observeAll()

    override suspend fun getAllSrsStates(): List<VocabSrsStateEntity> =
        db.vocabSrsDao().getAll()

    override suspend fun getDueSrsCards(todayEpochDay: Long): List<VocabSrsStateEntity> =
        db.vocabSrsDao().getDueCards(todayEpochDay)

    override suspend fun getSrsByVocabId(vocabId: String): VocabSrsStateEntity? =
        db.vocabSrsDao().getByVocabId(vocabId)

    override suspend fun upsertSrsStates(states: List<VocabSrsStateEntity>) {
        if (states.isNotEmpty()) db.vocabSrsDao().upsertAll(states)
    }

    override suspend fun deleteSrsByVocabId(vocabId: String) =
        db.vocabSrsDao().deleteByVocabId(vocabId)

    override suspend fun lookupGlossaryByCandidates(candidates: List<String>): List<OfflineGlossaryEntity> {
        if (candidates.isEmpty()) return emptyList()
        return db.glossaryDao().lookupByCandidates(candidates)
    }

    override fun observeGrammarModules(): Flow<List<GrammarModuleEntity>> =
        db.grammarModuleDao().observeAll()

    override suspend fun getAllGrammarModules(): List<GrammarModuleEntity> =
        db.grammarModuleDao().getAll()

    override suspend fun getGrammarModuleById(id: String): GrammarModuleEntity? =
        db.grammarModuleDao().getById(id)

    override suspend fun upsertGrammarModules(modules: List<GrammarModuleEntity>) {
        if (modules.isNotEmpty()) db.grammarModuleDao().upsertAll(modules)
    }

    override suspend fun updateGrammarProgress(
        id: String,
        masteryTier: String,
        practiceCorrect: Int,
        practiceTotal: Int,
        mastered: Boolean
    ) = db.grammarModuleDao().updateProgress(id, masteryTier, practiceCorrect, practiceTotal, mastered)

    override fun observeReadingPassages(): Flow<List<ReadingPassageEntity>> =
        db.readingPassageDao().observeAll()

    override suspend fun getAllReadingPassages(): List<ReadingPassageEntity> =
        db.readingPassageDao().getAll()

    override suspend fun getReadingPassageById(id: String): ReadingPassageEntity? =
        db.readingPassageDao().getById(id)

    override suspend fun upsertReadingPassages(passages: List<ReadingPassageEntity>) {
        if (passages.isNotEmpty()) db.readingPassageDao().upsertAll(passages)
    }

    override suspend fun updateReadingState(id: String, completed: Boolean, lastReadEpochDay: Long?) =
        db.readingPassageDao().updateReadState(id, completed, lastReadEpochDay)

    override fun observeQuestions(): Flow<List<QuestionEntity>> =
        db.questionDao().observeAll()

    override suspend fun getAllQuestions(): List<QuestionEntity> =
        db.questionDao().getAll()

    override suspend fun getQuestionsByIds(ids: List<String>): List<QuestionEntity> {
        if (ids.isEmpty()) return emptyList()
        return ids.chunked(SQLITE_IN_CHUNK_SIZE).flatMap { db.questionDao().getByIds(it) }
    }

    override suspend fun getQuestionsByModule(moduleId: String, difficulty: String?): List<QuestionEntity> {
        return if (difficulty == null) {
            db.questionDao().getByModuleId(moduleId)
        } else {
            db.questionDao().getByModuleAndDifficulty(moduleId, difficulty)
        }
    }

    override suspend fun getQuestionsByPassage(passageId: String): List<QuestionEntity> =
        db.questionDao().getByPassageId(passageId)

    override suspend fun upsertQuestions(questions: List<QuestionEntity>) {
        if (questions.isNotEmpty()) db.questionDao().upsertAll(questions)
    }

    override fun observeActiveErrors(): Flow<List<ErrorLogEntity>> =
        db.errorLogDao().observeActive()

    override fun observeAllErrors(): Flow<List<ErrorLogEntity>> =
        db.errorLogDao().observeAll()

    override suspend fun getAllErrors(): List<ErrorLogEntity> =
        db.errorLogDao().getAll()

    override suspend fun getDueErrors(todayEpochDay: Long): List<ErrorLogEntity> =
        db.errorLogDao().getDueErrors(todayEpochDay)

    override suspend fun getErrorByQuestionId(questionId: String): ErrorLogEntity? =
        db.errorLogDao().getByQuestionId(questionId)

    override suspend fun upsertErrors(errors: List<ErrorLogEntity>) {
        if (errors.isNotEmpty()) db.errorLogDao().upsertAll(errors)
    }

    override fun observeMockExams(): Flow<List<MockExamEntity>> =
        db.mockExamDao().observeAll()

    override suspend fun getAllMockExams(): List<MockExamEntity> =
        db.mockExamDao().getAll()

    override suspend fun getMockExamById(id: String): MockExamEntity? =
        db.mockExamDao().getById(id)

    override suspend fun upsertMockExams(exams: List<MockExamEntity>) {
        if (exams.isNotEmpty()) db.mockExamDao().upsertAll(exams)
    }

    override fun observeMockAttempts(): Flow<List<MockAttemptEntity>> =
        db.mockAttemptDao().observeAll()

    override suspend fun getAllMockAttempts(): List<MockAttemptEntity> =
        db.mockAttemptDao().getAll()

    override suspend fun upsertMockAttempts(attempts: List<MockAttemptEntity>) {
        if (attempts.isNotEmpty()) db.mockAttemptDao().upsertAll(attempts)
    }

    override fun observeDailyLogs(): Flow<List<DailyStudyLogEntity>> =
        db.dailyStudyLogDao().observeAll()

    override suspend fun getAllDailyLogs(): List<DailyStudyLogEntity> =
        db.dailyStudyLogDao().getAll()

    override suspend fun getDailyLog(epochDay: Long): DailyStudyLogEntity? =
        db.dailyStudyLogDao().getByEpochDay(epochDay)

    override suspend fun upsertDailyLogs(logs: List<DailyStudyLogEntity>) {
        if (logs.isNotEmpty()) db.dailyStudyLogDao().upsertAll(logs)
    }

    override fun observeDiagnosticSnapshots(): Flow<List<DiagnosticSnapshotEntity>> =
        db.diagnosticSnapshotDao().observeAll()

    override suspend fun getAllDiagnosticSnapshots(): List<DiagnosticSnapshotEntity> =
        db.diagnosticSnapshotDao().getAll()

    override suspend fun upsertDiagnosticSnapshots(snapshots: List<DiagnosticSnapshotEntity>) {
        if (snapshots.isNotEmpty()) db.diagnosticSnapshotDao().upsertAll(snapshots)
    }

    override fun observeReadingHighlight(passageId: String): Flow<ReadingHighlightEntity?> =
        db.readingHighlightDao().observeByPassageId(passageId)

    override suspend fun getReadingHighlight(passageId: String): ReadingHighlightEntity? =
        db.readingHighlightDao().getByPassageId(passageId)

    override suspend fun getAllReadingHighlights(): List<ReadingHighlightEntity> =
        db.readingHighlightDao().getAll()

    override suspend fun upsertReadingHighlights(highlights: List<ReadingHighlightEntity>) {
        if (highlights.isNotEmpty()) db.readingHighlightDao().upsertAll(highlights)
    }

    override suspend fun deleteReadingHighlightByPassageId(passageId: String) =
        db.readingHighlightDao().deleteByPassageId(passageId)

    private companion object {
        const val SQLITE_IN_CHUNK_SIZE = 500
    }
}

/**
 * Single source of truth coordinating Room persistence, domain schedulers/graders,
 * daily 3-block checklist & streak tracking, tap-to-lookup glossary matching,
 * synthetic mini-mocks, pack/CSV imports, and safe transactional backup/restore.
 */
class StudyRepository(
    private val store: StudyPersistencePort,
    private val backupManager: BackupManager = BackupManager(),
    private val todayEpochDayProvider: () -> Long = { LocalDate.now(ZoneId.systemDefault()).toEpochDay() },
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() },
    private val onProgressMutated: (() -> Unit)? = null
) {
    constructor(
        db: LexiVactDatabase,
        backupManager: BackupManager = BackupManager(),
        todayEpochDayProvider: () -> Long = { LocalDate.now(ZoneId.systemDefault()).toEpochDay() },
        clockEpochMs: () -> Long = { System.currentTimeMillis() },
        onProgressMutated: (() -> Unit)? = null
    ) : this(
        store = RoomStudyPersistenceAdapter(db),
        backupManager = backupManager,
        todayEpochDayProvider = todayEpochDayProvider,
        clockEpochMs = clockEpochMs,
        onProgressMutated = onProgressMutated
    )

    private val json = PackValidator.json

    // ---- Reactive Flows ----

    fun observeProfile(): Flow<UserProfileEntity> =
        store.observeProfile().map { it ?: UserProfileEntity(id = 1) }

    fun observeTodayChecklist(
        todayEpochDay: Long = todayEpochDayProvider()
    ): Flow<DailyChecklistState> = store.observeDailyLogs().map { logs ->
        logs.firstOrNull { it.epochDay == todayEpochDay }.toChecklistState(todayEpochDay)
    }

    fun observeDashboard(
        todayEpochDay: Long = todayEpochDayProvider()
    ): Flow<DashboardState> {
        val coreCountsFlow = combine(
            observeProfile(),
            store.observeVocab(),
            store.observeSrsStates(),
            store.observeGrammarModules()
        ) { profile, vocab, srs, grammar ->
            CoreSnapshot(profile, vocab, srs, grammar)
        }
        val activityFlow = combine(
            observeStandaloneReadingPassages(),
            store.observeAllErrors(),
            store.observeMockAttempts(),
            store.observeDailyLogs()
        ) { passages, errors, attempts, logs ->
            ActivitySnapshot(passages, errors, attempts, logs)
        }
        return combine(coreCountsFlow, activityFlow) { core, activity ->
            val checklist = activity.logs
                .firstOrNull { it.epochDay == todayEpochDay }
                .toChecklistState(todayEpochDay)

            val recentLogs = activity.logs.take(7)
            val totalDrillAnswered = recentLogs.sumOf { it.drillAnsweredCount }
            val totalDrillCorrect = recentLogs.sumOf { it.drillCorrectCount }
            val recentDrillAccuracy = if (totalDrillAnswered > 0) {
                totalDrillCorrect.toFloat() / totalDrillAnswered.toFloat()
            } else {
                0f
            }

            val recentVactRaws = activity.attempts
                .filter { it.phase == ExamPhase.VACT.name && it.totalQuestions > 0 }
                .take(5)
                .reversed()
                .map { attempt ->
                    if (attempt.totalQuestions == 30) {
                        attempt.rawCorrect.coerceIn(0, 30)
                    } else {
                        (attempt.rawCorrect * 30f / attempt.totalQuestions).roundToInt().coerceIn(0, 30)
                    }
                }

            val activePhaseName = if (core.profile.currentPhase == ExamPhase.THPTQG.name) {
                ExamPhase.THPTQG.name
            } else {
                ExamPhase.VACT.name
            }
            val activePhasePassages = activity.passages.filter {
                it.phase == activePhaseName || it.phase == ExamPhase.SHARED.name
            }

            val masteredVocabCount = core.srs.count { it.intervalDays >= MASTERED_VOCAB_INTERVAL_DAYS }
            val dueVocabCount = core.srs.count { it.dueEpochDay <= todayEpochDay }
            val predicted = ExamScoringEngine.predictVactScore(
                diagnosticBaseline = core.profile.diagnosticBaselineOutOf30,
                recentMockRaws = recentVactRaws,
                recentDrillAccuracy = recentDrillAccuracy,
                masteredVocabCount = masteredVocabCount,
                hasDrillHistory = totalDrillAnswered > 0
            )

            val hasMeaningfulProgress = core.srs.isNotEmpty() || activity.attempts.isNotEmpty() || activity.logs.isNotEmpty()
            val daysSinceBackup = if (core.profile.lastBackupEpochMs > 0L) {
                val lastBackupDay = Instant.ofEpochMilli(core.profile.lastBackupEpochMs)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()
                    .toEpochDay()
                (todayEpochDay - lastBackupDay).coerceAtLeast(0L).toInt()
            } else {
                null
            }
            val earliestActivityDay = activity.logs.minOfOrNull { it.epochDay }
            val daysSinceFirstActivity = earliestActivityDay?.let { (todayEpochDay - it).coerceAtLeast(0L).toInt() } ?: 0
            val isBackupOverdue = if (daysSinceBackup != null) {
                daysSinceBackup >= WEEKLY_BACKUP_REMINDER_DAYS
            } else {
                daysSinceFirstActivity >= WEEKLY_BACKUP_REMINDER_DAYS ||
                    (hasMeaningfulProgress && core.profile.currentStreak >= WEEKLY_BACKUP_REMINDER_DAYS)
            }
            val showWeeklyBackupReminder = core.profile.onboardingCompleted &&
                hasMeaningfulProgress &&
                isBackupOverdue &&
                todayEpochDay >= core.profile.backupReminderDismissedUntilEpochDay

            DashboardState(
                profile = core.profile,
                todayEpochDay = todayEpochDay,
                checklist = checklist,
                predictedVactScore = predicted,
                dueVocabCount = dueVocabCount,
                masteredVocabCount = masteredVocabCount,
                totalVocabCount = core.vocab.size,
                dueErrorCount = activity.errors.count { !it.resolved && it.nextReviewEpochDay <= todayEpochDay },
                activeErrorCount = activity.errors.count { !it.resolved },
                masteredGrammarCount = core.grammar.count { it.mastered },
                totalGrammarCount = core.grammar.size,
                completedReadingCount = activePhasePassages.count { it.completed },
                totalReadingCount = activePhasePassages.size,
                recentAttempts = activity.attempts.take(10),
                daysUntilVact = core.profile.vactExamEpochDay?.let { (it - todayEpochDay).coerceAtLeast(0L) },
                daysUntilThpt = core.profile.thptExamEpochDay?.let { (it - todayEpochDay).coerceAtLeast(0L) },
                showWeeklyBackupReminder = showWeeklyBackupReminder,
                daysSinceLastBackup = daysSinceBackup
            )
        }
    }

    fun observeVocab(): Flow<List<VocabItemEntity>> = store.observeVocab()
    fun searchVocab(query: String): Flow<List<VocabItemEntity>> = store.searchVocab(query)
    fun observeSrsStates(): Flow<List<VocabSrsStateEntity>> = store.observeSrsStates()
    fun observeGrammarModules(): Flow<List<GrammarModuleEntity>> = store.observeGrammarModules()
    fun observeReadingPassages(): Flow<List<ReadingPassageEntity>> = store.observeReadingPassages()
    fun observeAllDailyLogs(): Flow<List<DailyStudyLogEntity>> = store.observeDailyLogs()
    fun observeAllMockAttempts(): Flow<List<MockAttemptEntity>> = store.observeMockAttempts()
    fun observeDiagnosticSnapshots(): Flow<List<DiagnosticSnapshotEntity>> = store.observeDiagnosticSnapshots()

    /**
     * Authoritative standalone reading passages stream: excludes any passage tied to a mock exam
     * or diagnostic question, as well as non-reading cloze texts (AD / LEAFLET / CLOZE).
     */
    fun observeStandaloneReadingPassages(): Flow<List<ReadingPassageEntity>> = combine(
        store.observeReadingPassages(),
        store.observeQuestions(),
        store.observeMockExams()
    ) { passages, questions, mockExams ->
        filterStandaloneReadingPassages(passages, questions, mockExams)
    }

    suspend fun getStandaloneReadingPassages(phase: ExamPhase? = null): List<ReadingPassageEntity> {
        val standalone = filterStandaloneReadingPassages(
            passages = store.getAllReadingPassages(),
            questions = store.getAllQuestions(),
            mockExams = store.getAllMockExams()
        )
        return if (phase == null) {
            standalone
        } else {
            standalone.filter { it.phase == phase.name || it.phase == ExamPhase.SHARED.name }
        }
    }

    suspend fun getStandaloneQuestionsByType(type: QuestionType): List<QuestionEntity> {
        val mockQuestionIds = extractMockQuestionIds(store.getAllMockExams())
        return store.getAllQuestions()
            .asSequence()
            .filter { q ->
                q.type == type.name &&
                    !isNonPracticeDifficulty(q.difficulty) &&
                    q.id !in mockQuestionIds
            }
            .sortedBy { it.id }
            .toList()
    }

    suspend fun getStandaloneQuestionCountsByType(): Map<QuestionType, Int> {
        val mockQuestionIds = extractMockQuestionIds(store.getAllMockExams())
        val counts = mutableMapOf<QuestionType, Int>()
        for (q in store.getAllQuestions()) {
            if (isNonPracticeDifficulty(q.difficulty) || q.id in mockQuestionIds) continue
            val type = QuestionType.entries.firstOrNull { it.name == q.type } ?: continue
            counts[type] = (counts[type] ?: 0) + 1
        }
        return counts
    }

    /**
     * Builds a custom mixed drill across one or more [QuestionType]s strictly from standalone
     * practice pools (never leaking mock or diagnostic questions), balanced round-robin across
     * selected types.
     */
    suspend fun buildCustomMixedDrill(
        types: Set<QuestionType>,
        count: Int = 10,
        filter: CustomDrillFilter = CustomDrillFilter.ALL,
        seed: Long = todayEpochDayProvider()
    ): List<QuestionEntity> {
        if (types.isEmpty()) return emptyList()
        val targetCount = count.coerceIn(1, 50)
        val mockQuestionIds = extractMockQuestionIds(store.getAllMockExams())
        val typeNames = types.mapTo(HashSet()) { it.name }
        val errorsById = store.getAllErrors().associateBy { it.questionId }

        val eligible = store.getAllQuestions()
            .asSequence()
            .filter { q ->
                q.type in typeNames &&
                    !isNonPracticeDifficulty(q.difficulty) &&
                    q.id !in mockQuestionIds
            }
            .filter { q ->
                when (filter) {
                    CustomDrillFilter.MISTAKES_ONLY -> q.id in errorsById
                    CustomDrillFilter.ALL, CustomDrillFilter.UNSEEN_FIRST -> true
                }
            }
            .toList()

        if (eligible.isEmpty()) return emptyList()

        val rng = Random(seed * 31L + targetCount * 17L + filter.ordinal)
        val orderedTypes = types.sortedBy { it.ordinal }
        val buckets = linkedMapOf<String, ArrayDeque<QuestionEntity>>()

        for (type in orderedTypes) {
            val rawGroup = eligible.filter { it.type == type.name }
            if (rawGroup.isEmpty()) continue
            val prioritized = when (filter) {
                CustomDrillFilter.MISTAKES_ONLY -> {
                    val unresolved = rawGroup.filter { errorsById[it.id]?.resolved == false }.shuffled(rng)
                    val resolved = rawGroup.filter { errorsById[it.id]?.resolved == true }.shuffled(rng)
                    unresolved + resolved
                }
                CustomDrillFilter.UNSEEN_FIRST -> {
                    val unseen = rawGroup.filter { it.id !in errorsById }.shuffled(rng)
                    val seen = rawGroup.filter { it.id in errorsById }.shuffled(rng)
                    unseen + seen
                }
                CustomDrillFilter.ALL -> rawGroup.shuffled(rng)
            }
            buckets[type.name] = ArrayDeque(prioritized)
        }

        val picked = mutableListOf<QuestionEntity>()
        while (picked.size < targetCount && buckets.values.any { it.isNotEmpty() }) {
            for (queue in buckets.values) {
                if (picked.size >= targetCount) break
                val next = queue.removeFirstOrNull()
                if (next != null) {
                    picked += next
                }
            }
        }
        return picked
    }
    fun observeActiveErrors(): Flow<List<ErrorLogEntity>> = store.observeActiveErrors()
    fun observeAllErrors(): Flow<List<ErrorLogEntity>> = store.observeAllErrors()
    fun observeMockExams(): Flow<List<MockExamEntity>> = store.observeMockExams()
    fun observeMockAttempts(): Flow<List<MockAttemptEntity>> = store.observeMockAttempts()
    fun observeDailyLogs(): Flow<List<DailyStudyLogEntity>> = store.observeDailyLogs()

    // ---- Profile, Onboarding & Daily 3-Block Streak ----

    suspend fun getProfile(): UserProfileEntity =
        store.getProfile() ?: UserProfileEntity(id = 1)

    suspend fun updateProfile(transform: (UserProfileEntity) -> UserProfileEntity): UserProfileEntity {
        val result = store.runInTransaction {
            val current = store.getProfile() ?: UserProfileEntity(id = 1)
            val updated = transform(current).copy(id = 1, updatedAtEpochMs = clockEpochMs())
            store.upsertProfile(updated)
            updated
        }
        onProgressMutated?.invoke()
        return result
    }

    suspend fun completeDiagnosticOnboarding(
        answers: List<DiagnosticAnswer>,
        vactExamEpochDay: Long? = null,
        thptExamEpochDay: Long? = null
    ): DiagnosticReport {
        val result = store.runInTransaction {
            val now = clockEpochMs()
            val today = todayEpochDayProvider()
            val modules = store.getAllGrammarModules().sortedBy { it.orderIndex }
            val report = DiagnosticEngine.evaluate(
                answers = answers,
                allModuleIdsInDefaultOrder = modules.map { it.id }
            )

            val finalTiers = linkedMapOf<String, String>()
            for (module in modules) {
                val tier = report.grammarTiers[module.id] ?: MasteryTier.RUSTY
                finalTiers[module.id] = tier.name
                store.updateGrammarProgress(
                    id = module.id,
                    masteryTier = tier.name,
                    practiceCorrect = module.practiceCorrect,
                    practiceTotal = module.practiceTotal,
                    mastered = module.mastered
                )
            }

            if (answers.isNotEmpty()) {
                val solidCount = finalTiers.values.count { it == MasteryTier.SOLID.name }
                val rustyCount = finalTiers.values.count { it == MasteryTier.RUSTY.name }
                val gapCount = finalTiers.values.count { it == MasteryTier.GAP.name }
                store.upsertDiagnosticSnapshots(
                    listOf(
                        DiagnosticSnapshotEntity(
                            id = "diag_init_$now",
                            takenAtEpochMs = now,
                            epochDay = today,
                            estimatedBaselineOutOf30 = report.estimatedBaselineOutOf30,
                            vocabStartBand = report.vocabStartBand.name,
                            readingStartTier = report.readingStartTier.name,
                            solidCount = solidCount,
                            rustyCount = rustyCount,
                            gapCount = gapCount,
                            moduleTiersJson = json.encodeToString(finalTiers),
                            isInitial = true
                        )
                    )
                )
            }

            val currentProfile = store.getProfile() ?: UserProfileEntity(id = 1)
            store.upsertProfile(
                currentProfile.copy(
                    id = 1,
                    onboardingCompleted = true,
                    vactExamEpochDay = vactExamEpochDay ?: currentProfile.vactExamEpochDay,
                    thptExamEpochDay = thptExamEpochDay ?: currentProfile.thptExamEpochDay,
                    diagnosticBaselineOutOf30 = report.estimatedBaselineOutOf30,
                    vocabStartBand = report.vocabStartBand.name,
                    readingStartTier = report.readingStartTier.name,
                    updatedAtEpochMs = now
                )
            )
            report
        }
        onProgressMutated?.invoke()
        return result
    }

    suspend fun completeDiagnosticRetake(
        answers: List<DiagnosticAnswer>,
        todayEpochDay: Long = todayEpochDayProvider()
    ): DiagnosticRetakeOutcome {
        val result = store.runInTransaction {
            val now = clockEpochMs()
            val modules = store.getAllGrammarModules().sortedBy { it.orderIndex }
            val currentProfile = store.getProfile() ?: UserProfileEntity(id = 1)
            val existingSnapshots = store.getAllDiagnosticSnapshots().sortedByDescending { it.takenAtEpochMs }
            val latestSnapshot = existingSnapshots.firstOrNull()

            val previousBaseline = latestSnapshot?.estimatedBaselineOutOf30
                ?: currentProfile.diagnosticBaselineOutOf30
            val previousTiers: Map<String, MasteryTier> = if (latestSnapshot != null) {
                decodeModuleTiers(latestSnapshot.moduleTiersJson)
            } else {
                modules.associate { it.id to parseMasteryTier(it.masteryTier) }
            }

            val report = DiagnosticEngine.evaluate(
                answers = answers,
                allModuleIdsInDefaultOrder = modules.map { it.id }
            )

            val preservedMasteredIds = mutableListOf<String>()
            val finalTiers = linkedMapOf<String, MasteryTier>()
            val moduleTitlesById = modules.associate { it.id to it.title }

            for (module in modules) {
                val evaluatedTier = report.grammarTiers[module.id] ?: MasteryTier.RUSTY
                val effectiveTier = if (module.mastered) {
                    preservedMasteredIds += module.id
                    MasteryTier.SOLID
                } else {
                    evaluatedTier
                }
                finalTiers[module.id] = effectiveTier
                store.updateGrammarProgress(
                    id = module.id,
                    masteryTier = effectiveTier.name,
                    practiceCorrect = module.practiceCorrect,
                    practiceTotal = module.practiceTotal,
                    mastered = module.mastered
                )
            }

            val solidCount = finalTiers.values.count { it == MasteryTier.SOLID }
            val rustyCount = finalTiers.values.count { it == MasteryTier.RUSTY }
            val gapCount = finalTiers.values.count { it == MasteryTier.GAP }
            val snapshot = DiagnosticSnapshotEntity(
                id = "diag_retake_$now",
                takenAtEpochMs = now,
                epochDay = todayEpochDay,
                estimatedBaselineOutOf30 = report.estimatedBaselineOutOf30,
                vocabStartBand = report.vocabStartBand.name,
                readingStartTier = report.readingStartTier.name,
                solidCount = solidCount,
                rustyCount = rustyCount,
                gapCount = gapCount,
                moduleTiersJson = json.encodeToString(finalTiers.mapValues { it.value.name }),
                isInitial = false
            )
            store.upsertDiagnosticSnapshots(listOf(snapshot))

            val updatedProfile = applyStreakUpdate(
                currentProfile.copy(
                    id = 1,
                    onboardingCompleted = true,
                    diagnosticBaselineOutOf30 = report.estimatedBaselineOutOf30,
                    vocabStartBand = report.vocabStartBand.name,
                    readingStartTier = report.readingStartTier.name,
                    updatedAtEpochMs = now
                ),
                todayEpochDay
            )
            store.upsertProfile(updatedProfile)

            val diff = StudyAnalyticsEngine.computeDiagnosticDiff(
                previousBaselineOutOf30 = previousBaseline,
                previousTiers = previousTiers,
                newReport = report,
                finalTiers = finalTiers,
                preservedMasteredIds = preservedMasteredIds,
                moduleTitlesById = moduleTitlesById
            )
            DiagnosticRetakeOutcome(
                report = report,
                snapshot = snapshot,
                diff = diff
            )
        }
        onProgressMutated?.invoke()
        return result
    }

    suspend fun recordStudyMinutes(
        minutesDelta: Int,
        epochDay: Long = todayEpochDayProvider()
    ): DailyChecklistState {
        val clamped = minutesDelta.coerceIn(0, 120)
        if (clamped == 0) {
            return store.getDailyLog(epochDay).toChecklistState(epochDay)
        }
        val result = store.runInTransaction {
            val existing = store.getDailyLog(epochDay) ?: DailyStudyLogEntity(epochDay = epochDay)
            val updated = existing.copy(studyMinutes = existing.studyMinutes + clamped)
            store.upsertDailyLogs(listOf(updated))

            val profile = store.getProfile() ?: UserProfileEntity(id = 1)
            val updatedProfile = applyStreakUpdate(profile, epochDay)
            if (updatedProfile != profile) {
                store.upsertProfile(updatedProfile)
            }
            updated.toChecklistState(epochDay)
        }
        onProgressMutated?.invoke()
        return result
    }

    suspend fun markDailyBlockCompleted(
        block: DailyBlock,
        studyMinutesDelta: Int = 0,
        epochDay: Long = todayEpochDayProvider()
    ): DailyChecklistState {
        val result = store.runInTransaction {
            val existing = store.getDailyLog(epochDay) ?: DailyStudyLogEntity(epochDay = epochDay)
            val updated = existing.copy(
                studyMinutes = existing.studyMinutes + studyMinutesDelta.coerceAtLeast(0),
                vocabBlockDone = existing.vocabBlockDone || block == DailyBlock.VOCAB,
                grammarBlockDone = existing.grammarBlockDone || block == DailyBlock.GRAMMAR,
                readingBlockDone = existing.readingBlockDone || block == DailyBlock.READING
            )
            store.upsertDailyLogs(listOf(updated))

            val profile = store.getProfile() ?: UserProfileEntity(id = 1)
            val updatedProfile = applyStreakUpdate(profile, epochDay)
            if (updatedProfile != profile) {
                store.upsertProfile(updatedProfile)
            }
            updated.toChecklistState(epochDay)
        }
        onProgressMutated?.invoke()
        return result
    }

    // ---- Vocabulary Typing SRS ----

    suspend fun buildDailyVocabQueue(
        todayEpochDay: Long = todayEpochDayProvider()
    ): VocabQueueState {
        val profile = getProfile()
        val dueEntities = store.getDueSrsCards(todayEpochDay)
        val allSrsIds = store.getAllSrsStates().mapTo(HashSet()) { it.vocabId }
        val allVocab = store.getAllVocab()
        val vocabById = allVocab.associateBy { it.id }

        val cefrPriority = cefrPriorityOrder(profile.vocabStartBand)
        val unseenIds = allVocab
            .asSequence()
            .filter { it.id !in allSrsIds }
            .sortedWith(
                compareBy<VocabItemEntity> { cefrPriority[it.cefrLevel.uppercase(Locale.ROOT)] ?: 99 }
                    .thenBy { it.id }
            )
            .map { it.id }
            .toList()

        val plan = Sm2Scheduler.buildDailyQueue(
            dueCards = dueEntities.map { it.toDomain() },
            newVocabIds = unseenIds,
            todayEpochDay = todayEpochDay,
            newCap = profile.dailyNewVocabTarget,
            reviewCap = profile.dailyReviewCap
        )

        val srsById = dueEntities.associateBy { it.vocabId }
        val reviewCards = plan.reviewCards.mapNotNull { state ->
            val item = vocabById[state.vocabId] ?: return@mapNotNull null
            VocabStudyCard(item = item, srsState = srsById[state.vocabId], isNew = false)
        }
        val newCards = plan.newVocabIds.mapNotNull { id ->
            val item = vocabById[id] ?: return@mapNotNull null
            VocabStudyCard(item = item, srsState = null, isNew = true)
        }
        return VocabQueueState(
            reviewCards = reviewCards,
            newCards = newCards,
            deferredOverdueCount = plan.deferredOverdueCount,
            totalDueCount = plan.totalDueCount,
            effectiveNewCap = plan.effectiveNewCap
        )
    }

    suspend fun recordVocabReview(
        vocabId: String,
        userInput: String,
        expectedAnswer: String,
        hintLevelUsed: Int,
        priorWrongAttempts: Int,
        overrideGrade: SrsGrade? = null,
        markVocabBlockDone: Boolean = false,
        studyMinutesDelta: Int = 0,
        todayEpochDay: Long = todayEpochDayProvider()
    ): VocabReviewOutcome {
        val outcome = store.runInTransaction {
            val gradeResult = TypingDiffGrader.grade(
                userInput = userInput,
                expected = expectedAnswer,
                hintLevelUsed = hintLevelUsed,
                priorWrongAttempts = priorWrongAttempts
            )
            val appliedGrade = overrideGrade ?: gradeResult.suggestedGrade
            val currentDomain = store.getSrsByVocabId(vocabId)?.toDomain()
                ?: SrsCardState(vocabId = vocabId, dueEpochDay = todayEpochDay)
            val nextDomain = Sm2Scheduler.nextState(currentDomain, appliedGrade, todayEpochDay)
            val nextEntity = nextDomain.toEntity(
                lastTypingAccuracy = gradeResult.accuracy,
                lastReviewedEpochDay = todayEpochDay
            )
            store.upsertSrsStates(listOf(nextEntity))

            val existingLog = store.getDailyLog(todayEpochDay) ?: DailyStudyLogEntity(epochDay = todayEpochDay)
            val safeMinutes = studyMinutesDelta.coerceIn(0, 60)
            val updatedLog = existingLog.copy(
                studyMinutes = existingLog.studyMinutes + safeMinutes,
                vocabTypedCount = existingLog.vocabTypedCount + 1,
                vocabBlockDone = existingLog.vocabBlockDone || markVocabBlockDone
            )
            store.upsertDailyLogs(listOf(updatedLog))

            if (markVocabBlockDone || safeMinutes > 0) {
                val profile = store.getProfile() ?: UserProfileEntity(id = 1)
                val updatedProfile = applyStreakUpdate(profile, todayEpochDay)
                if (updatedProfile != profile) {
                    store.upsertProfile(updatedProfile)
                }
            }

            VocabReviewOutcome(
                gradeResult = gradeResult,
                appliedGrade = appliedGrade,
                updatedState = nextEntity,
                checklist = updatedLog.toChecklistState(todayEpochDay)
            )
        }
        onProgressMutated?.invoke()
        return outcome
    }

    suspend fun saveVocabFromDto(
        dto: VocabSeedDto,
        source: String = ContentSources.CUSTOM
    ): VocabItemEntity = store.runInTransaction {
        val allVocab = store.getAllVocab()
        val key = normalizedWordPosKey(dto.word, dto.pos)
        val existingByWordPos = allVocab.firstOrNull { normalizedWordPosKey(it.word, it.pos) == key }
        if (existingByWordPos != null) {
            return@runInTransaction existingByWordPos
        }

        val existingIds = allVocab.mapTo(HashSet()) { it.id }
        val resolvedId = if (dto.id.isBlank() || dto.id in existingIds) {
            mintUniqueVocabId(source = source, word = dto.word, pos = dto.pos, usedIds = existingIds)
        } else {
            dto.id
        }

        val entity = dto.copy(id = resolvedId).toEntity(source = source, createdAtEpochMs = clockEpochMs())
        store.upsertVocab(listOf(entity))
        entity
    }

    suspend fun submitFlashcardReview(
        vocabId: String,
        grade: SrsGrade,
        markVocabBlockDone: Boolean = false,
        studyMinutesDelta: Int = 0,
        todayEpochDay: Long = todayEpochDayProvider()
    ): VocabReviewOutcome {
        val outcome = store.runInTransaction {
            val accuracy = when (grade) {
                SrsGrade.AGAIN -> 0f
                SrsGrade.HARD -> 0.7f
                SrsGrade.GOOD -> 0.9f
                SrsGrade.EASY -> 1.0f
            }
            val currentDomain = store.getSrsByVocabId(vocabId)?.toDomain()
                ?: SrsCardState(vocabId = vocabId, dueEpochDay = todayEpochDay)
            val nextDomain = Sm2Scheduler.nextState(currentDomain, grade, todayEpochDay)
            val nextEntity = nextDomain.toEntity(
                lastTypingAccuracy = accuracy,
                lastReviewedEpochDay = todayEpochDay
            )
            store.upsertSrsStates(listOf(nextEntity))

            val existingLog = store.getDailyLog(todayEpochDay) ?: DailyStudyLogEntity(epochDay = todayEpochDay)
            val safeMinutes = studyMinutesDelta.coerceIn(0, 60)
            val updatedLog = existingLog.copy(
                studyMinutes = existingLog.studyMinutes + safeMinutes,
                vocabTypedCount = existingLog.vocabTypedCount + 1,
                vocabBlockDone = existingLog.vocabBlockDone || markVocabBlockDone
            )
            store.upsertDailyLogs(listOf(updatedLog))

            val profile = store.getProfile() ?: UserProfileEntity(id = 1)
            val updatedProfile = applyStreakUpdate(profile, todayEpochDay)
            if (updatedProfile != profile) {
                store.upsertProfile(updatedProfile)
            }

            VocabReviewOutcome(
                gradeResult = TypingGradeResult(
                    accuracy = accuracy,
                    editDistance = if (grade == SrsGrade.AGAIN) 1 else 0,
                    isExactMatch = grade == SrsGrade.EASY || grade == SrsGrade.GOOD,
                    suggestedGrade = grade,
                    tokens = emptyList()
                ),
                appliedGrade = grade,
                updatedState = nextEntity,
                checklist = updatedLog.toChecklistState(todayEpochDay)
            )
        }
        onProgressMutated?.invoke()
        return outcome
    }

    suspend fun recordPassiveListeningProgress(
        studyMinutesDelta: Int = 0,
        markVocabBlockDone: Boolean = false,
        todayEpochDay: Long = todayEpochDayProvider()
    ): DailyChecklistState {
        val result = store.runInTransaction {
            val existingLog = store.getDailyLog(todayEpochDay) ?: DailyStudyLogEntity(epochDay = todayEpochDay)
            val safeMinutes = studyMinutesDelta.coerceIn(0, 60)
            val updatedLog = existingLog.copy(
                studyMinutes = existingLog.studyMinutes + safeMinutes,
                vocabBlockDone = existingLog.vocabBlockDone || markVocabBlockDone
            )
            store.upsertDailyLogs(listOf(updatedLog))

            val profile = store.getProfile() ?: UserProfileEntity(id = 1)
            val updatedProfile = applyStreakUpdate(profile, todayEpochDay)
            if (updatedProfile != profile) {
                store.upsertProfile(updatedProfile)
            }
            updatedLog.toChecklistState(todayEpochDay)
        }
        onProgressMutated?.invoke()
        return result
    }

    suspend fun saveManualVocab(input: ManualVocabInput): Result<VocabItemEntity> {
        val cleanWord = input.word.trim()
        val cleanPos = input.pos.trim()
        val cleanMeaning = input.meaningVi.trim()
        if (cleanWord.isEmpty()) {
            return Result.failure(IllegalArgumentException("Vui lòng nhập từ tiếng Anh."))
        }
        if (cleanPos.isEmpty()) {
            return Result.failure(IllegalArgumentException("Vui lòng nhập từ loại (n, v, adj, adv...)."))
        }
        if (cleanMeaning.isEmpty()) {
            return Result.failure(IllegalArgumentException("Vui lòng nhập nghĩa tiếng Việt."))
        }

        val cleanAnswer = input.clozeAnswer.trim().ifEmpty { cleanWord }
        val resolvedCloze = resolveManualClozeSentence(
            rawSentence = input.clozeSentence,
            answer = cleanAnswer,
            word = cleanWord
        )
        val cleanCollocations = input.collocations.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        val result = store.runInTransaction {
            val allVocab = store.getAllVocab()
            val targetKey = normalizedWordPosKey(cleanWord, cleanPos)
            val editingId = input.id?.trim()?.takeIf { it.isNotEmpty() }

            if (editingId != null) {
                val existing = allVocab.firstOrNull { it.id == editingId }
                    ?: return@runInTransaction Result.failure<VocabItemEntity>(
                        IllegalArgumentException("Không tìm thấy thẻ từ vựng cần sửa.")
                    )
                val conflicting = allVocab.firstOrNull {
                    it.id != editingId && normalizedWordPosKey(it.word, it.pos) == targetKey
                }
                if (conflicting != null) {
                    return@runInTransaction Result.failure<VocabItemEntity>(
                        IllegalArgumentException("Từ '$cleanWord' ($cleanPos) đã tồn tại trong kho từ.")
                    )
                }
                val updated = existing.copy(
                    word = cleanWord,
                    pos = cleanPos,
                    ipa = input.ipa.trim(),
                    meaningVi = cleanMeaning,
                    theme = input.theme.trim().ifEmpty { existing.theme.ifBlank { "Tự thêm" } },
                    cefrLevel = input.cefrLevel.trim().ifEmpty { existing.cefrLevel.ifBlank { "B2" } },
                    collocationsJson = json.encodeToString(cleanCollocations),
                    clozeSentence = resolvedCloze,
                    clozeAnswer = cleanAnswer,
                    exampleVi = input.exampleVi.trim(),
                    spellingTrapNote = input.spellingTrapNote.trim(),
                    // Promote to CUSTOM so future seed syncs never overwrite user edits.
                    source = ContentSources.CUSTOM
                )
                store.upsertVocab(listOf(updated))
                Result.success(updated)
            } else {
                val duplicate = allVocab.firstOrNull { normalizedWordPosKey(it.word, it.pos) == targetKey }
                if (duplicate != null) {
                    return@runInTransaction Result.failure<VocabItemEntity>(
                        IllegalArgumentException("Từ '$cleanWord' ($cleanPos) đã có trong kho từ. Hãy mở thẻ đó để sửa.")
                    )
                }
                val existingIds = allVocab.mapTo(HashSet()) { it.id }
                val newId = mintUniqueVocabId(
                    source = ContentSources.CUSTOM,
                    word = cleanWord,
                    pos = cleanPos,
                    usedIds = existingIds
                )
                val created = VocabItemEntity(
                    id = newId,
                    word = cleanWord,
                    pos = cleanPos,
                    ipa = input.ipa.trim(),
                    meaningVi = cleanMeaning,
                    theme = input.theme.trim().ifEmpty { "Tự thêm" },
                    cefrLevel = input.cefrLevel.trim().ifEmpty { "B2" },
                    collocationsJson = json.encodeToString(cleanCollocations),
                    clozeSentence = resolvedCloze,
                    clozeAnswer = cleanAnswer,
                    exampleVi = input.exampleVi.trim(),
                    spellingTrapNote = input.spellingTrapNote.trim(),
                    source = ContentSources.CUSTOM,
                    createdAtEpochMs = clockEpochMs()
                )
                store.upsertVocab(listOf(created))
                Result.success(created)
            }
        }
        if (result.isSuccess) {
            onProgressMutated?.invoke()
        }
        return result
    }

    suspend fun deleteVocabItem(vocabId: String): Boolean {
        val cleanId = vocabId.trim()
        if (cleanId.isEmpty()) return false
        val deleted = store.runInTransaction {
            val existing = store.getVocabByIds(listOf(cleanId)).firstOrNull() ?: return@runInTransaction false
            store.deleteSrsByVocabId(existing.id)
            store.deleteVocabById(existing.id)
            true
        }
        if (deleted) {
            onProgressMutated?.invoke()
        }
        return deleted
    }

    suspend fun getWeakVocabForExport(minLapses: Int = 2): List<WeakVocabExportRow> {
        val threshold = minLapses.coerceAtLeast(1)
        val vocabById = store.getAllVocab().associateBy { it.id }
        return store.getAllSrsStates()
            .asSequence()
            .filter { it.lapses >= threshold }
            .mapNotNull { srs ->
                val item = vocabById[srs.vocabId] ?: return@mapNotNull null
                WeakVocabExportRow(
                    item = item,
                    lapses = srs.lapses,
                    intervalDays = srs.intervalDays,
                    easeFactor = srs.easeFactor
                )
            }
            .sortedWith(
                compareByDescending<WeakVocabExportRow> { it.lapses }
                    .thenBy { it.easeFactor }
                    .thenBy { it.item.word.lowercase(Locale.ROOT) }
            )
            .toList()
    }

    suspend fun getUnresolvedErrorsForExport(): List<UnresolvedErrorExportRow> {
        val questionsById = store.getAllQuestions().associateBy { it.id }
        return store.getAllErrors()
            .asSequence()
            .filter { !it.resolved }
            .mapNotNull { err ->
                val q = questionsById[err.questionId] ?: return@mapNotNull null
                UnresolvedErrorExportRow(error = err, question = q)
            }
            .sortedWith(
                compareByDescending<UnresolvedErrorExportRow> { it.error.wrongCount }
                    .thenBy { it.error.nextReviewEpochDay }
                    .thenBy { it.question.id }
            )
            .toList()
    }

    private fun resolveManualClozeSentence(
        rawSentence: String,
        answer: String,
        word: String
    ): String {
        val trimmed = rawSentence.trim()
        if (trimmed.contains(PackValidator.CLOZE_PLACEHOLDER)) {
            return trimmed
        }
        if (trimmed.isNotEmpty()) {
            val targets = listOf(answer, word).filter { it.isNotBlank() }.distinct()
            for (target in targets) {
                val pattern = Regex("(?i)\\b${Regex.escape(target)}\\b")
                if (pattern.containsMatchIn(trimmed)) {
                    return pattern.replaceFirst(trimmed, PackValidator.CLOZE_PLACEHOLDER)
                }
            }
            return "$trimmed (${PackValidator.CLOZE_PLACEHOLDER})"
        }
        return "Remember to apply ${PackValidator.CLOZE_PLACEHOLDER} accurately in exam contexts."
    }

    // ---- Grammar Micro-Lessons & Drills ----

    suspend fun getQuestionsForModule(
        moduleId: String,
        difficulty: String? = null
    ): List<QuestionEntity> {
        val raw = store.getQuestionsByModule(moduleId, difficulty)
        if (difficulty != null) return raw
        val mockQuestionIds = extractMockQuestionIds(store.getAllMockExams())
        return raw.filter { q ->
            !isNonPracticeDifficulty(q.difficulty) && q.id !in mockQuestionIds
        }
    }

    suspend fun recordQuestionAnswer(
        question: QuestionEntity,
        selectedOptionIndex: Int,
        markGrammarBlockDone: Boolean = false,
        studyMinutesDelta: Int = 0,
        todayEpochDay: Long = todayEpochDayProvider()
    ): QuestionAnswerOutcome {
        val outcome = store.runInTransaction {
            val isCorrect = selectedOptionIndex == question.correctIndex
            val existingLog = store.getDailyLog(todayEpochDay) ?: DailyStudyLogEntity(epochDay = todayEpochDay)
            val safeMinutes = studyMinutesDelta.coerceIn(0, 60)
            val updatedLog = existingLog.copy(
                studyMinutes = existingLog.studyMinutes + safeMinutes,
                drillAnsweredCount = existingLog.drillAnsweredCount + 1,
                drillCorrectCount = existingLog.drillCorrectCount + if (isCorrect) 1 else 0,
                grammarBlockDone = existingLog.grammarBlockDone || markGrammarBlockDone
            )
            store.upsertDailyLogs(listOf(updatedLog))

            var updatedError: ErrorLogEntity? = null
            if (!isCorrect) {
                val prevError = store.getErrorByQuestionId(question.id)
                val mistake = ErrorLogScheduler.recordMistake(
                    questionId = question.id,
                    trapTag = question.trapTag,
                    todayEpochDay = todayEpochDay
                )
                updatedError = mistake.toEntity(
                    selectedOptionIndex = selectedOptionIndex,
                    wrongCount = (prevError?.wrongCount ?: 0) + 1,
                    lastAttemptEpochDay = todayEpochDay
                )
                store.upsertErrors(listOf(updatedError))
            }

            val moduleId = question.moduleId
            if (!moduleId.isNullOrBlank()) {
                val module = store.getGrammarModuleById(moduleId)
                if (module != null) {
                    val nextTotal = module.practiceTotal + 1
                    val nextCorrect = module.practiceCorrect + if (isCorrect) 1 else 0
                    val minSamples = module.starterQuestionCount.coerceAtLeast(1)
                    val qualifiesMastery = nextTotal >= minSamples &&
                        DiagnosticEngine.isModuleMastered(nextCorrect, nextTotal, minSamples)
                    val mastered = module.mastered || qualifiesMastery
                    val nextTier = if (mastered) MasteryTier.SOLID.name else module.masteryTier
                    store.updateGrammarProgress(
                        id = module.id,
                        masteryTier = nextTier,
                        practiceCorrect = nextCorrect,
                        practiceTotal = nextTotal,
                        mastered = mastered
                    )
                }
            }

            if (markGrammarBlockDone || safeMinutes > 0) {
                val profile = store.getProfile() ?: UserProfileEntity(id = 1)
                val updatedProfile = applyStreakUpdate(profile, todayEpochDay)
                if (updatedProfile != profile) {
                    store.upsertProfile(updatedProfile)
                }
            }

            QuestionAnswerOutcome(
                isCorrect = isCorrect,
                correctIndex = question.correctIndex,
                errorLogUpdated = updatedError
            )
        }
        onProgressMutated?.invoke()
        return outcome
    }

    // ---- Reading Studio & Tap-to-Lookup ----

    suspend fun getReadingPassageDetail(passageId: String): ReadingPassageDetail? {
        val passage = store.getReadingPassageById(passageId) ?: return null
        val questions = store.getQuestionsByPassage(passageId)
        return ReadingPassageDetail(passage = passage, questions = questions)
    }

    suspend fun lookupReadingWord(rawToken: String): ReadingWordLookupResult {
        val candidates = SimpleLemmatizer.candidateLemmas(rawToken)
        if (candidates.isEmpty()) {
            return ReadingWordLookupResult(
                rawToken = rawToken,
                matchedCandidate = null,
                candidates = emptyList(),
                glossaryMatches = emptyList(),
                vocabMatch = null,
                alreadySavedInVocab = false
            )
        }

        val candidateRank = candidates.withIndex().associate { (index, lemma) -> lemma to index }
        val glossaryRows = store.lookupGlossaryByCandidates(candidates)
        val allVocab = store.getAllVocab()
        val vocabByLemma = allVocab.groupBy { it.word.trim().lowercase(Locale.ROOT) }

        if (glossaryRows.isNotEmpty()) {
            val bestRank = glossaryRows.minOf {
                candidateRank[it.lemma.trim().lowercase(Locale.ROOT)] ?: Int.MAX_VALUE
            }
            val earliestLemma = if (bestRank < candidates.size) candidates[bestRank] else glossaryRows.first().lemma
            val bestGlossaryRows = glossaryRows
                .filter { it.lemma.trim().lowercase(Locale.ROOT) == earliestLemma }
                .sortedBy { it.pos }
            val matchingVocab = vocabByLemma[earliestLemma]?.firstOrNull()
                ?: candidates.firstNotNullOfOrNull { vocabByLemma[it]?.firstOrNull() }

            return ReadingWordLookupResult(
                rawToken = rawToken,
                matchedCandidate = earliestLemma,
                candidates = candidates,
                glossaryMatches = bestGlossaryRows,
                vocabMatch = matchingVocab,
                alreadySavedInVocab = matchingVocab != null
            )
        }

        // Fall back to VocabDao match in earliest candidate order
        for (candidate in candidates) {
            val match = vocabByLemma[candidate]?.firstOrNull()
            if (match != null) {
                return ReadingWordLookupResult(
                    rawToken = rawToken,
                    matchedCandidate = candidate,
                    candidates = candidates,
                    glossaryMatches = emptyList(),
                    vocabMatch = match,
                    alreadySavedInVocab = true
                )
            }
        }

        return ReadingWordLookupResult(
            rawToken = rawToken,
            matchedCandidate = candidates.first(),
            candidates = candidates,
            glossaryMatches = emptyList(),
            vocabMatch = null,
            alreadySavedInVocab = false
        )
    }

    suspend fun saveReadingWordToVocab(
        word: String,
        pos: String,
        ipa: String,
        meaningVi: String,
        contextSentence: String,
        cefrLevel: String = "B2"
    ): VocabItemEntity {
        val cleanWord = word.trim()
        val cleanPos = pos.trim().ifEmpty { "n/v" }
        val cloze = buildClozeFromContext(contextSentence, cleanWord, meaningVi)
        val slug = cleanWord.lowercase(Locale.ROOT).replace(NON_ALNUM_REGEX, "_").trim('_').ifEmpty { "word" }
        val dto = VocabSeedDto(
            id = "reading_${slug}_${cleanPos.lowercase(Locale.ROOT).replace(NON_ALNUM_REGEX, "_")}",
            word = cleanWord,
            pos = cleanPos,
            ipa = ipa.trim(),
            meaningVi = meaningVi.trim(),
            theme = "Reading Studio",
            cefrLevel = cefrLevel.trim().ifEmpty { "B2" },
            clozeSentence = cloze,
            clozeAnswer = cleanWord
        )
        return saveVocabFromDto(dto, source = ContentSources.READING)
    }

    suspend fun markReadingPassageCompleted(
        passageId: String,
        studyMinutesDelta: Int = 0,
        todayEpochDay: Long = todayEpochDayProvider()
    ): DailyChecklistState {
        val result = store.runInTransaction {
            store.updateReadingState(id = passageId, completed = true, lastReadEpochDay = todayEpochDay)
            val existing = store.getDailyLog(todayEpochDay) ?: DailyStudyLogEntity(epochDay = todayEpochDay)
            val updated = existing.copy(
                studyMinutes = existing.studyMinutes + studyMinutesDelta.coerceIn(0, 60),
                readingBlockDone = true
            )
            store.upsertDailyLogs(listOf(updated))

            val profile = store.getProfile() ?: UserProfileEntity(id = 1)
            val updatedProfile = applyStreakUpdate(profile, todayEpochDay)
            if (updatedProfile != profile) {
                store.upsertProfile(updatedProfile)
            }
            updated.toChecklistState(todayEpochDay)
        }
        onProgressMutated?.invoke()
        return result
    }

    // ---- Error Notebook (1–3–7) ----

    suspend fun getDueErrors(
        todayEpochDay: Long = todayEpochDayProvider()
    ): List<ErrorLogEntity> = store.getDueErrors(todayEpochDay)

    suspend fun getQuestionsByIds(ids: List<String>): List<QuestionEntity> =
        store.getQuestionsByIds(ids)

    suspend fun recordErrorReview(
        questionId: String,
        selectedOptionIndex: Int,
        isCorrect: Boolean,
        todayEpochDay: Long = todayEpochDayProvider()
    ): ErrorLogEntity? = store.runInTransaction {
        val existing = store.getErrorByQuestionId(questionId) ?: return@runInTransaction null
        val nextDomain = ErrorLogScheduler.recordReviewResult(
            current = existing.toDomain(),
            isCorrect = isCorrect,
            todayEpochDay = todayEpochDay
        )
        val updated = nextDomain.toEntity(
            selectedOptionIndex = selectedOptionIndex,
            wrongCount = if (isCorrect) existing.wrongCount else existing.wrongCount + 1,
            lastAttemptEpochDay = todayEpochDay
        )
        store.upsertErrors(listOf(updated))

        val log = store.getDailyLog(todayEpochDay) ?: DailyStudyLogEntity(epochDay = todayEpochDay)
        store.upsertDailyLogs(listOf(log.copy(errorReviewedCount = log.errorReviewedCount + 1)))
        updated
    }

    // ---- Mocks & Synthetic Mini-Mock ----

    suspend fun getMockExamDetail(examId: String): MockExamDetail? {
        val exam = store.getMockExamById(examId) ?: return null
        val ids = try {
            json.decodeFromString<List<String>>(exam.questionIdsJson)
        } catch (_: Exception) {
            emptyList()
        }
        val fetched = store.getQuestionsByIds(ids).associateBy { it.id }
        val orderedQuestions = ids.mapNotNull { fetched[it] }
        return MockExamDetail(exam = exam, questions = orderedQuestions)
    }

    suspend fun buildSyntheticMiniMock(
        count: Int = 15,
        todayEpochDay: Long = todayEpochDayProvider()
    ): MockExamSeedDto {
        val targetCount = count.coerceAtLeast(1)
        val profile = getProfile()
        val targetPhase = when (profile.currentPhase) {
            ExamPhase.THPTQG.name -> ExamPhase.THPTQG
            else -> ExamPhase.VACT
        }

        val allQuestions = store.getAllQuestions()
        val questionsById = allQuestions.associateBy { it.id }
        val allErrors = store.getAllErrors()
        val mockQuestionIds = extractMockQuestionIds(store.getAllMockExams())
        val priorMiniCount = store.getAllMockAttempts()
            .count { it.examId.startsWith(SYNTHETIC_MINI_PREFIX) }

        val selected = LinkedHashSet<String>()

        // 1. Prioritize unresolved error_logs items (excluding DIAGNOSTIC items),
        // ordered by due earliest then highest wrongCount.
        allErrors
            .asSequence()
            .filter { err ->
                if (err.resolved) return@filter false
                val q = questionsById[err.questionId] ?: return@filter false
                !q.difficulty.equals(DIFFICULTY_DIAGNOSTIC, ignoreCase = true)
            }
            .sortedWith(
                compareBy<ErrorLogEntity> { it.nextReviewEpochDay }
                    .thenByDescending { it.wrongCount }
                    .thenBy { it.questionId }
            )
            .forEach { err ->
                if (selected.size < targetCount) {
                    selected.add(err.questionId)
                }
            }

        // 2. Top up to targetCount from standalone non-mock, non-diagnostic drill questions,
        // rotating deterministically by day and prior synthetic mini-mock count within each priority tier.
        if (selected.size < targetCount) {
            val rotationSeed = todayEpochDay * 1009L + priorMiniCount * 97L + targetPhase.ordinal
            val rng = Random(rotationSeed)
            val buckets = allQuestions
                .asSequence()
                .filter { q ->
                    q.id !in selected &&
                        !isNonPracticeDifficulty(q.difficulty) &&
                        q.id !in mockQuestionIds
                }
                .groupBy { q ->
                    phasePriority(q.phase, targetPhase) * 2 + if (isReadingType(q.type)) 1 else 0
                }
                .toSortedMap()

            for ((_, bucket) in buckets) {
                val rotated = bucket.sortedBy { it.id }.shuffled(rng)
                for (q in rotated) {
                    if (selected.size >= targetCount) break
                    selected.add(q.id)
                }
                if (selected.size >= targetCount) break
            }
        }

        val finalCount = selected.size
        val durationMinutes = max(10, (finalCount * 1.2).roundToInt())
        return MockExamSeedDto(
            id = "synthetic_mini_mock_$todayEpochDay",
            title = "Mini-Mock Hỗn hợp ($finalCount câu)",
            phase = targetPhase,
            durationMinutes = durationMinutes,
            questionIds = selected.toList(),
            description = "Đề tổng hợp tự động ưu tiên câu chưa giải quyết trong Sổ lỗi 1–3–7."
        )
    }

    suspend fun submitMockAttempt(
        examId: String,
        phase: ExamPhase,
        responses: List<MockQuestionResponse>,
        selectedIndicesByQuestionId: Map<String, Int>,
        durationSeconds: Int,
        autoLogStudyMinutes: Boolean = true,
        todayEpochDay: Long = todayEpochDayProvider()
    ): MockSubmissionResult {
        val result = store.runInTransaction {
            val now = clockEpochMs()
            val report = ExamScoringEngine.scoreMock(phase = phase, responses = responses)

            val storedResponses = responses.map { resp ->
                StoredMockResponse(
                    questionId = resp.questionId,
                    type = resp.type.name,
                    selectedOptionIndex = selectedIndicesByQuestionId[resp.questionId] ?: -1,
                    isCorrect = resp.isCorrect,
                    elapsedSeconds = resp.elapsedSeconds
                )
            }
            val sectionAccuracyJson = json.encodeToString(
                report.sectionAccuracy.mapKeys { it.key.name }
            )
            val avgSecondsJson = json.encodeToString(
                report.avgSecondsByType.mapKeys { it.key.name }
            )

            val attempt = MockAttemptEntity(
                id = "attempt_${examId}_$now",
                examId = examId,
                phase = phase.name,
                rawCorrect = report.rawCorrect,
                totalQuestions = report.totalQuestions,
                scaledScore = report.scaledScore,
                maxScaledScore = report.maxScaledScore,
                sectionAccuracyJson = sectionAccuracyJson,
                avgSecondsByTypeJson = avgSecondsJson,
                responsesJson = json.encodeToString(storedResponses),
                durationSeconds = durationSeconds.coerceAtLeast(0),
                completedAtEpochMs = now
            )
            store.upsertMockAttempts(listOf(attempt))

            if (autoLogStudyMinutes && durationSeconds >= 30) {
                val minutesEarned = ((durationSeconds + 30) / 60).coerceIn(1, 60)
                val existingLog = store.getDailyLog(todayEpochDay) ?: DailyStudyLogEntity(epochDay = todayEpochDay)
                store.upsertDailyLogs(
                    listOf(existingLog.copy(studyMinutes = existingLog.studyMinutes + minutesEarned))
                )
                val profile = store.getProfile() ?: UserProfileEntity(id = 1)
                val updatedProfile = applyStreakUpdate(profile, todayEpochDay)
                if (updatedProfile != profile) {
                    store.upsertProfile(updatedProfile)
                }
            }

            val wrongIds = responses.filter { !it.isCorrect }.map { it.questionId }.distinct()
            val questionsById = store.getQuestionsByIds(wrongIds).associateBy { it.id }
            val errorsToUpsert = mutableListOf<ErrorLogEntity>()
            for (qId in wrongIds) {
                val question = questionsById[qId] ?: continue
                val prevError = store.getErrorByQuestionId(qId)
                val mistake = ErrorLogScheduler.recordMistake(
                    questionId = qId,
                    trapTag = question.trapTag,
                    todayEpochDay = todayEpochDay
                )
                errorsToUpsert += mistake.toEntity(
                    selectedOptionIndex = selectedIndicesByQuestionId[qId] ?: -1,
                    wrongCount = (prevError?.wrongCount ?: 0) + 1,
                    lastAttemptEpochDay = todayEpochDay
                )
            }
            store.upsertErrors(errorsToUpsert)

            MockSubmissionResult(
                attempt = attempt,
                report = report,
                loggedErrorsCount = errorsToUpsert.size
            )
        }
        onProgressMutated?.invoke()
        return result
    }

    // ---- Imports, AI Persistence & Backups ----

    suspend fun importPackJson(
        rawJson: String,
        source: String = ContentSources.CUSTOM
    ): Result<PackImportSummary> {
        val pack = PackValidator.parseAndValidate(rawJson).getOrElse { return Result.failure(it) }
        return Result.success(persistPack(pack, source))
    }

    suspend fun saveAiGeneratedPack(pack: LexiVactPackV1): PackImportSummary {
        val existingVocabIds = store.getAllVocab().mapTo(HashSet()) { it.id }
        val existingGrammarIds = store.getAllGrammarModules().mapTo(HashSet()) { it.id }
        val existingPassageIds = store.getAllReadingPassages().mapTo(HashSet()) { it.id }
        val existingQuestionIds = store.getAllQuestions().mapTo(HashSet()) { it.id }
        val existingMockIds = store.getAllMockExams().mapTo(HashSet()) { it.id }
        val namespacedPack = namespaceAiPack(
            pack = pack,
            existingVocabIds = existingVocabIds,
            existingGrammarIds = existingGrammarIds,
            existingPassageIds = existingPassageIds,
            existingQuestionIds = existingQuestionIds,
            existingMockIds = existingMockIds
        )
        return persistPack(namespacedPack, ContentSources.AI)
    }

    suspend fun saveAiExtractedVocab(items: List<VocabSeedDto>): List<VocabItemEntity> =
        store.runInTransaction {
            if (items.isEmpty()) return@runInTransaction emptyList()
            val allVocab = store.getAllVocab()
            val byWordPos = allVocab.associateBy { normalizedWordPosKey(it.word, it.pos) }.toMutableMap()
            val usedIds = allVocab.mapTo(HashSet()) { it.id }
            val toInsert = mutableListOf<VocabItemEntity>()
            val result = mutableListOf<VocabItemEntity>()
            val now = clockEpochMs()

            for (dto in items) {
                val key = normalizedWordPosKey(dto.word, dto.pos)
                val existing = byWordPos[key]
                if (existing != null) {
                    result += existing
                    continue
                }
                val resolvedId = mintUniqueVocabId(
                    source = ContentSources.AI,
                    word = dto.word,
                    pos = dto.pos,
                    usedIds = usedIds
                )
                usedIds.add(resolvedId)
                val entity = dto.copy(id = resolvedId).toEntity(
                    source = ContentSources.AI,
                    createdAtEpochMs = now
                )
                byWordPos[key] = entity
                toInsert += entity
                result += entity
            }

            store.upsertVocab(toInsert)
            result
        }

    suspend fun importVocabCsv(
        rawCsv: String,
        source: String = ContentSources.CUSTOM
    ): CsvImportSummary = store.runInTransaction {
        val parsed = CsvVocabParser.parse(rawCsv)
        if (parsed.items.isEmpty()) {
            return@runInTransaction CsvImportSummary(
                importedCount = 0,
                updatedCount = 0,
                skippedRows = parsed.skippedRows
            )
        }

        val existingAll = store.getAllVocab()
        val existingByKey = existingAll.associateBy { normalizedWordPosKey(it.word, it.pos) }.toMutableMap()
        val existingById = existingAll.associateBy { it.id }.toMutableMap()
        val toUpsert = mutableListOf<VocabItemEntity>()
        var importedCount = 0
        var updatedCount = 0
        val skipped = parsed.skippedRows.toMutableList()
        val now = clockEpochMs()

        for (dto in parsed.items) {
            val key = normalizedWordPosKey(dto.word, dto.pos)
            val match = existingByKey[key] ?: existingById[dto.id]
            if (match != null) {
                if (match.source == ContentSources.SEED) {
                    skipped.add(-1 to "Bỏ qua '${dto.word}' (${dto.pos}) để bảo vệ dữ liệu gốc SEED.")
                    continue
                }
                val updated = dto.toEntity(source = match.source, createdAtEpochMs = match.createdAtEpochMs)
                    .copy(id = match.id)
                toUpsert += updated
                existingByKey[key] = updated
                existingById[updated.id] = updated
                updatedCount++
            } else {
                val created = dto.toEntity(source = source, createdAtEpochMs = now)
                toUpsert += created
                existingByKey[key] = created
                existingById[created.id] = created
                importedCount++
            }
        }
        store.upsertVocab(toUpsert)

        CsvImportSummary(
            importedCount = importedCount,
            updatedCount = updatedCount,
            skippedRows = skipped
        )
    }

    suspend fun exportVocabCsv(): String {
        val items = store.getAllVocab().map { entity ->
            VocabSeedDto(
                id = entity.id,
                word = entity.word,
                pos = entity.pos,
                ipa = entity.ipa,
                meaningVi = entity.meaningVi,
                theme = entity.theme,
                cefrLevel = entity.cefrLevel,
                wordFamily = decodeStringList(entity.wordFamilyJson),
                collocations = decodeStringList(entity.collocationsJson),
                synonyms = decodeStringList(entity.synonymsJson),
                antonyms = decodeStringList(entity.antonymsJson),
                clozeSentence = entity.clozeSentence,
                clozeAnswer = entity.clozeAnswer,
                exampleVi = entity.exampleVi,
                spellingTrapNote = entity.spellingTrapNote
            )
        }
        return CsvVocabParser.export(items)
    }

    fun observePassageHighlights(passageId: String): Flow<Set<String>> =
        store.observeReadingHighlight(passageId).map { entity ->
            decodeHighlightKeys(entity?.tokenKeysJson)
        }

    suspend fun togglePassageHighlight(passageId: String, tokenKey: String): Set<String> {
        val cleanPassageId = passageId.trim()
        val cleanKey = tokenKey.trim()
        if (cleanPassageId.isEmpty() || cleanKey.isEmpty()) return emptySet()
        return store.runInTransaction {
            val current = decodeHighlightKeys(store.getReadingHighlight(cleanPassageId)?.tokenKeysJson)
                .toMutableSet()
            if (!current.add(cleanKey)) {
                current.remove(cleanKey)
            }
            if (current.isEmpty()) {
                store.deleteReadingHighlightByPassageId(cleanPassageId)
            } else {
                store.upsertReadingHighlights(
                    listOf(
                        ReadingHighlightEntity(
                            passageId = cleanPassageId,
                            tokenKeysJson = json.encodeToString(current.sorted()),
                            updatedAtEpochMs = clockEpochMs()
                        )
                    )
                )
            }
            current.toSet()
        }
    }

    suspend fun clearPassageHighlights(passageId: String) {
        val cleanPassageId = passageId.trim()
        if (cleanPassageId.isEmpty()) return
        store.runInTransaction {
            store.deleteReadingHighlightByPassageId(cleanPassageId)
        }
    }

    suspend fun recordBackupExported(): UserProfileEntity = updateProfile { profile ->
        profile.copy(
            lastBackupEpochMs = clockEpochMs(),
            backupReminderDismissedUntilEpochDay = 0L
        )
    }

    suspend fun dismissBackupReminderForDays(
        days: Int = WEEKLY_BACKUP_REMINDER_DAYS,
        todayEpochDay: Long = todayEpochDayProvider()
    ): UserProfileEntity = updateProfile { profile ->
        profile.copy(
            backupReminderDismissedUntilEpochDay = todayEpochDay + days.coerceAtLeast(1)
        )
    }

    suspend fun exportBackupJson(appVersionName: String = "1.1.0"): String {
        val profile = store.getProfile()
        val nonSeedVocab = store.getAllVocab().filter { it.source != ContentSources.SEED }
        val srsStates = store.getAllSrsStates()
        val grammar = store.getAllGrammarModules()
        val passages = store.getAllReadingPassages()
        val nonSeedQuestions = store.getAllQuestions().filter { it.source != ContentSources.SEED }
        val errorLogs = store.getAllErrors()
        val nonSeedExams = store.getAllMockExams().filter { it.source != ContentSources.SEED }
        val attempts = store.getAllMockAttempts()
        val dailyLogs = store.getAllDailyLogs()
        val diagnosticSnapshots = store.getAllDiagnosticSnapshots()
        val readingHighlights = store.getAllReadingHighlights()

        val backup = FullBackupV1(
            appVersionName = appVersionName,
            exportedAtEpochMs = clockEpochMs(),
            userProfile = profile,
            customVocab = nonSeedVocab,
            vocabSrsStates = srsStates,
            grammarProgress = grammar,
            readingPassages = passages,
            customQuestions = nonSeedQuestions,
            errorLogs = errorLogs,
            customMockExams = nonSeedExams,
            mockAttempts = attempts,
            dailyStudyLogs = dailyLogs,
            diagnosticSnapshots = diagnosticSnapshots,
            readingHighlights = readingHighlights
        )
        return backupManager.serialize(backup)
    }

    suspend fun restoreBackupJson(rawBackupJson: String): Result<BackupRestoreSummary> {
        val backup = backupManager.deserialize(rawBackupJson).getOrElse {
            return Result.failure(it)
        }

        return Result.success(
            store.runInTransaction {
                val existingProfile = store.getProfile()
                val existingSeedVersion = existingProfile?.appliedSeedVersion ?: 0
                val backupSeedVersion = backup.userProfile?.appliedSeedVersion ?: 0
                val preservedSeedVersion = maxOf(existingSeedVersion, backupSeedVersion)
                val needsSeedResync = backupSeedVersion > existingSeedVersion

                val mergedProfile = (backup.userProfile ?: existingProfile ?: UserProfileEntity(id = 1)).copy(
                    id = 1,
                    appliedSeedVersion = preservedSeedVersion,
                    glossaryLicense = backup.userProfile?.glossaryLicense?.takeIf { it.isNotBlank() }
                        ?: existingProfile?.glossaryLicense.orEmpty(),
                    glossaryAttribution = backup.userProfile?.glossaryAttribution?.takeIf { it.isNotBlank() }
                        ?: existingProfile?.glossaryAttribution.orEmpty(),
                    updatedAtEpochMs = clockEpochMs()
                )
                store.upsertProfile(mergedProfile)

                // Restore non-SEED vocab only; never overwrite or delete SEED rows.
                val existingVocabById = store.getAllVocab().associateBy { it.id }
                val vocabToUpsert = backup.customVocab.filter { incoming ->
                    val existing = existingVocabById[incoming.id]
                    existing == null || existing.source != ContentSources.SEED
                }
                store.upsertVocab(vocabToUpsert)

                store.upsertSrsStates(backup.vocabSrsStates)

                // For existing SEED grammar modules, restore progress fields only.
                val existingGrammarById = store.getAllGrammarModules().associateBy { it.id }
                val nonSeedGrammarToUpsert = mutableListOf<GrammarModuleEntity>()
                for (incoming in backup.grammarProgress) {
                    val existing = existingGrammarById[incoming.id]
                    if (existing != null && existing.source == ContentSources.SEED) {
                        store.updateGrammarProgress(
                            id = existing.id,
                            masteryTier = incoming.masteryTier,
                            practiceCorrect = incoming.practiceCorrect,
                            practiceTotal = incoming.practiceTotal,
                            mastered = incoming.mastered
                        )
                    } else {
                        nonSeedGrammarToUpsert += incoming
                    }
                }
                store.upsertGrammarModules(nonSeedGrammarToUpsert)

                // For existing SEED reading passages, restore read progress only.
                val existingPassagesById = store.getAllReadingPassages().associateBy { it.id }
                val nonSeedPassagesToUpsert = mutableListOf<ReadingPassageEntity>()
                for (incoming in backup.readingPassages) {
                    val existing = existingPassagesById[incoming.id]
                    if (existing != null && existing.source == ContentSources.SEED) {
                        store.updateReadingState(
                            id = existing.id,
                            completed = incoming.completed,
                            lastReadEpochDay = incoming.lastReadEpochDay
                        )
                    } else {
                        nonSeedPassagesToUpsert += incoming
                    }
                }
                store.upsertReadingPassages(nonSeedPassagesToUpsert)

                // Never overwrite existing SEED questions or mock exams.
                val existingQuestionsById = store.getAllQuestions().associateBy { it.id }
                val questionsToUpsert = backup.customQuestions.filter { incoming ->
                    val existing = existingQuestionsById[incoming.id]
                    existing == null || existing.source != ContentSources.SEED
                }
                store.upsertQuestions(questionsToUpsert)

                store.upsertErrors(backup.errorLogs)

                val existingExamsById = store.getAllMockExams().associateBy { it.id }
                val examsToUpsert = backup.customMockExams.filter { incoming ->
                    val existing = existingExamsById[incoming.id]
                    existing == null || existing.source != ContentSources.SEED
                }
                store.upsertMockExams(examsToUpsert)

                store.upsertMockAttempts(backup.mockAttempts)
                store.upsertDailyLogs(backup.dailyStudyLogs)
                store.upsertDiagnosticSnapshots(backup.diagnosticSnapshots)
                store.upsertReadingHighlights(backup.readingHighlights)

                BackupRestoreSummary(
                    restoredVocabCount = vocabToUpsert.size,
                    restoredSrsCount = backup.vocabSrsStates.size,
                    restoredErrorCount = backup.errorLogs.size,
                    restoredAttemptsCount = backup.mockAttempts.size,
                    restoredStudyLogCount = backup.dailyStudyLogs.size,
                    appliedSeedVersionPreserved = preservedSeedVersion,
                    needsSeedResync = needsSeedResync
                )
            }
        ).also { onProgressMutated?.invoke() }
    }

    // ---- Helpers ----

    private suspend fun persistPack(pack: LexiVactPackV1, source: String): PackImportSummary =
        store.runInTransaction {
            val now = clockEpochMs()
            var skippedCollisions = 0

            val existingVocab = store.getAllVocab().associateBy { it.id }
            val vocabToUpsert = mutableListOf<VocabItemEntity>()
            for (dto in pack.vocab) {
                if (existingVocab[dto.id]?.source == ContentSources.SEED) {
                    skippedCollisions++
                    continue
                }
                vocabToUpsert += dto.toEntity(source = source, createdAtEpochMs = now)
            }
            store.upsertVocab(vocabToUpsert)

            val existingGrammar = store.getAllGrammarModules().associateBy { it.id }
            val grammarToUpsert = mutableListOf<GrammarModuleEntity>()
            for (dto in pack.grammarModules) {
                if (existingGrammar[dto.id]?.source == ContentSources.SEED) {
                    skippedCollisions++
                    continue
                }
                val prev = existingGrammar[dto.id]
                grammarToUpsert += GrammarModuleEntity(
                    id = dto.id,
                    orderIndex = dto.orderIndex,
                    title = dto.title,
                    coreIdeaVi = dto.coreIdeaVi,
                    formulaAndSignalsJson = json.encodeToString(dto.formulaAndSignals),
                    trapMatrixJson = json.encodeToString(dto.trapMatrix),
                    starterQuestionCount = dto.starterQuestionCount,
                    advancedQuestionCount = dto.advancedQuestionCount,
                    phase = dto.phase.name,
                    masteryTier = prev?.masteryTier ?: MasteryTier.RUSTY.name,
                    practiceCorrect = prev?.practiceCorrect ?: 0,
                    practiceTotal = prev?.practiceTotal ?: 0,
                    mastered = prev?.mastered ?: false,
                    source = source
                )
            }
            store.upsertGrammarModules(grammarToUpsert)

            val existingPassages = store.getAllReadingPassages().associateBy { it.id }
            val passagesToUpsert = mutableListOf<ReadingPassageEntity>()
            for (dto in pack.passages) {
                if (existingPassages[dto.id]?.source == ContentSources.SEED) {
                    skippedCollisions++
                    continue
                }
                val prev = existingPassages[dto.id]
                passagesToUpsert += ReadingPassageEntity(
                    id = dto.id,
                    title = dto.title,
                    phase = dto.phase.name,
                    cefrLevel = dto.cefrLevel,
                    textType = dto.textType,
                    paragraphsJson = json.encodeToString(dto.paragraphs),
                    sentencesJson = json.encodeToString(dto.resolvedSentences()),
                    wordCount = dto.wordCount,
                    completed = prev?.completed ?: false,
                    lastReadEpochDay = prev?.lastReadEpochDay,
                    source = source
                )
            }
            store.upsertReadingPassages(passagesToUpsert)

            val existingQuestions = store.getAllQuestions().associateBy { it.id }
            val questionsToUpsert = mutableListOf<QuestionEntity>()
            for (dto in pack.questions) {
                if (existingQuestions[dto.id]?.source == ContentSources.SEED) {
                    skippedCollisions++
                    continue
                }
                questionsToUpsert += QuestionEntity(
                    id = dto.id,
                    type = dto.type.name,
                    phase = dto.phase.name,
                    moduleId = dto.moduleId,
                    passageId = dto.passageId,
                    difficulty = dto.difficulty,
                    prompt = dto.prompt,
                    segmentsJson = json.encodeToString(dto.segments),
                    optionsJson = json.encodeToString(dto.options),
                    correctIndex = dto.correctIndex,
                    optionExplanationsJson = json.encodeToString(dto.optionExplanations),
                    trapTag = dto.trapTag,
                    evidenceSentenceIdx = dto.evidenceSentenceIdx,
                    sourceLabel = dto.sourceLabel,
                    source = source
                )
            }
            store.upsertQuestions(questionsToUpsert)

            val existingMocks = store.getAllMockExams().associateBy { it.id }
            val mocksToUpsert = mutableListOf<MockExamEntity>()
            for (dto in pack.mockExams) {
                if (existingMocks[dto.id]?.source == ContentSources.SEED) {
                    skippedCollisions++
                    continue
                }
                mocksToUpsert += MockExamEntity(
                    id = dto.id,
                    title = dto.title,
                    phase = dto.phase.name,
                    durationMinutes = dto.durationMinutes,
                    questionIdsJson = json.encodeToString(dto.questionIds),
                    description = dto.description,
                    source = source
                )
            }
            store.upsertMockExams(mocksToUpsert)

            PackImportSummary(
                packId = pack.packId,
                title = pack.title,
                vocabImported = vocabToUpsert.size,
                grammarImported = grammarToUpsert.size,
                passagesImported = passagesToUpsert.size,
                questionsImported = questionsToUpsert.size,
                mockExamsImported = mocksToUpsert.size,
                skippedSeedCollisions = skippedCollisions,
                savedQuestionIds = questionsToUpsert.map { it.id }
            )
        }

    private fun applyStreakUpdate(profile: UserProfileEntity, todayEpochDay: Long): UserProfileEntity {
        val last = profile.lastActiveEpochDay
        return when {
            last != null && last >= todayEpochDay -> profile
            last == todayEpochDay - 1L -> {
                val nextStreak = profile.currentStreak + 1
                profile.copy(
                    currentStreak = nextStreak,
                    longestStreak = maxOf(profile.longestStreak, nextStreak),
                    lastActiveEpochDay = todayEpochDay,
                    updatedAtEpochMs = clockEpochMs()
                )
            }
            else -> {
                val nextStreak = 1
                profile.copy(
                    currentStreak = nextStreak,
                    longestStreak = maxOf(profile.longestStreak, nextStreak),
                    lastActiveEpochDay = todayEpochDay,
                    updatedAtEpochMs = clockEpochMs()
                )
            }
        }
    }

    private fun VocabSeedDto.toEntity(source: String, createdAtEpochMs: Long): VocabItemEntity =
        VocabItemEntity(
            id = id,
            word = word.trim(),
            pos = pos.trim(),
            ipa = ipa.trim(),
            meaningVi = meaningVi.trim(),
            theme = theme.trim(),
            cefrLevel = cefrLevel.trim(),
            wordFamilyJson = json.encodeToString(wordFamily),
            collocationsJson = json.encodeToString(collocations),
            synonymsJson = json.encodeToString(synonyms),
            antonymsJson = json.encodeToString(antonyms),
            clozeSentence = clozeSentence,
            clozeAnswer = clozeAnswer.trim(),
            exampleVi = exampleVi,
            spellingTrapNote = spellingTrapNote,
            source = source,
            createdAtEpochMs = createdAtEpochMs
        )

    private fun DailyStudyLogEntity?.toChecklistState(epochDay: Long): DailyChecklistState {
        val log = this ?: return DailyChecklistState(epochDay = epochDay)
        return DailyChecklistState(
            epochDay = log.epochDay,
            studyMinutes = log.studyMinutes,
            vocabBlockDone = log.vocabBlockDone,
            grammarBlockDone = log.grammarBlockDone,
            readingBlockDone = log.readingBlockDone,
            vocabTypedCount = log.vocabTypedCount,
            drillAnsweredCount = log.drillAnsweredCount,
            drillCorrectCount = log.drillCorrectCount,
            errorReviewedCount = log.errorReviewedCount
        )
    }

    private fun decodeStringList(rawJson: String): List<String> = try {
        json.decodeFromString<List<String>>(rawJson)
    } catch (_: Exception) {
        emptyList()
    }

    private fun decodeModuleTiers(rawJson: String): Map<String, MasteryTier> = try {
        json.decodeFromString<Map<String, String>>(rawJson)
            .mapValues { parseMasteryTier(it.value) }
    } catch (_: Exception) {
        emptyMap()
    }

    private fun parseMasteryTier(raw: String): MasteryTier =
        MasteryTier.entries.firstOrNull { it.name == raw } ?: MasteryTier.RUSTY

    private fun normalizedWordPosKey(word: String, pos: String): Pair<String, String> =
        word.trim().lowercase(Locale.ROOT) to pos.trim().lowercase(Locale.ROOT)

    private fun cefrPriorityOrder(startBand: String): Map<String, Int> = when (startBand) {
        CefrStartBand.B2_C1_FASTTRACK.name -> mapOf("B2" to 1, "B2+" to 2, "C1" to 3, "B1+" to 4, "B1" to 5)
        CefrStartBand.B1_PLUS_MIXED.name -> mapOf("B1+" to 1, "B2" to 2, "B2+" to 3, "B1" to 4, "C1" to 5)
        else -> mapOf("B1" to 1, "B1+" to 2, "B2" to 3, "B2+" to 4, "C1" to 5)
    }

    internal fun extractMockQuestionIds(mockExams: List<MockExamEntity>): Set<String> {
        val ids = HashSet<String>()
        for (exam in mockExams) {
            decodeStringList(exam.questionIdsJson).forEach { ids.add(it) }
        }
        return ids
    }

    private fun isNonPracticeDifficulty(difficulty: String): Boolean {
        val upper = difficulty.trim().uppercase(Locale.ROOT)
        return upper == DIFFICULTY_MOCK || upper == DIFFICULTY_DIAGNOSTIC
    }

    internal fun filterStandaloneReadingPassages(
        passages: List<ReadingPassageEntity>,
        questions: List<QuestionEntity>,
        mockExams: List<MockExamEntity>
    ): List<ReadingPassageEntity> {
        val mockQuestionIds = extractMockQuestionIds(mockExams)
        val questionsByPassage = questions
            .filter { !it.passageId.isNullOrBlank() }
            .groupBy { it.passageId!! }

        return passages.filter { passage ->
            val linked = questionsByPassage[passage.id].orEmpty()
            val hasExcludedQuestion = linked.any { q ->
                q.id in mockQuestionIds || isNonPracticeDifficulty(q.difficulty)
            }
            if (hasExcludedQuestion) return@filter false

            if (linked.isNotEmpty()) {
                linked.any { isReadingType(it.type) }
            } else {
                passage.textType.trim().uppercase(Locale.ROOT) !in NON_READING_TEXT_TYPES
            }
        }
    }

    private fun phasePriority(questionPhase: String, targetPhase: ExamPhase): Int = when (questionPhase) {
        targetPhase.name -> 0
        ExamPhase.SHARED.name -> 1
        else -> 2
    }

    private fun isReadingType(typeName: String): Boolean =
        typeName == QuestionType.VACT_READING.name || typeName == QuestionType.THPT_READING.name

    private fun buildClozeFromContext(contextSentence: String, word: String, meaningVi: String): String {
        val trimmed = contextSentence.trim()
        if (trimmed.isEmpty()) {
            return "Type the word for '$meaningVi': ${PackValidator.CLOZE_PLACEHOLDER}"
        }
        if (PackValidator.CLOZE_PLACEHOLDER in trimmed) return trimmed
        val pattern = Regex("(?i)(?<![A-Za-z0-9])${Regex.escape(word)}(?![A-Za-z0-9])")
        return if (pattern.containsMatchIn(trimmed)) {
            pattern.replaceFirst(trimmed, PackValidator.CLOZE_PLACEHOLDER)
        } else {
            "$trimmed (${PackValidator.CLOZE_PLACEHOLDER})"
        }
    }

    private data class CoreSnapshot(
        val profile: UserProfileEntity,
        val vocab: List<VocabItemEntity>,
        val srs: List<VocabSrsStateEntity>,
        val grammar: List<GrammarModuleEntity>
    )

    private data class ActivitySnapshot(
        val passages: List<ReadingPassageEntity>,
        val errors: List<ErrorLogEntity>,
        val attempts: List<MockAttemptEntity>,
        val logs: List<DailyStudyLogEntity>
    )

    private fun namespaceAiPack(
        pack: LexiVactPackV1,
        existingVocabIds: MutableSet<String>,
        existingGrammarIds: MutableSet<String>,
        existingPassageIds: MutableSet<String>,
        existingQuestionIds: MutableSet<String>,
        existingMockIds: MutableSet<String>
    ): LexiVactPackV1 {
        val prefix = "ai_${clockEpochMs()}_${aiPackSequence.incrementAndGet()}"
        val packId = "${prefix}_${slugify(pack.packId)}"

        val vocabIdMap = linkedMapOf<String, String>()
        val remintedVocab = pack.vocab.mapIndexed { idx, dto ->
            val nextId = ensureUniqueId("${prefix}_v_${idx + 1}_${slugify(dto.id)}", existingVocabIds)
            vocabIdMap[dto.id] = nextId
            dto.copy(id = nextId)
        }

        val grammarIdMap = linkedMapOf<String, String>()
        val remintedGrammar = pack.grammarModules.mapIndexed { idx, dto ->
            val nextId = ensureUniqueId("${prefix}_g_${idx + 1}_${slugify(dto.id)}", existingGrammarIds)
            grammarIdMap[dto.id] = nextId
            dto.copy(id = nextId)
        }

        val passageIdMap = linkedMapOf<String, String>()
        val remintedPassages = pack.passages.mapIndexed { idx, dto ->
            val nextId = ensureUniqueId("${prefix}_p_${idx + 1}_${slugify(dto.id)}", existingPassageIds)
            passageIdMap[dto.id] = nextId
            dto.copy(id = nextId)
        }

        val questionIdMap = linkedMapOf<String, String>()
        val remintedQuestions = pack.questions.mapIndexed { idx, dto ->
            val nextId = ensureUniqueId("${prefix}_q_${idx + 1}_${slugify(dto.id)}", existingQuestionIds)
            questionIdMap[dto.id] = nextId
            dto.copy(
                id = nextId,
                // Remap moduleId ONLY if that module was defined inside this AI pack;
                // preserve references to existing SEED grammar_modules.
                moduleId = dto.moduleId?.let { grammarIdMap[it] ?: it },
                passageId = dto.passageId?.let { passageIdMap[it] ?: it }
            )
        }

        val remintedMocks = pack.mockExams.mapIndexed { idx, dto ->
            val nextId = ensureUniqueId("${prefix}_m_${idx + 1}_${slugify(dto.id)}", existingMockIds)
            dto.copy(
                id = nextId,
                questionIds = dto.questionIds.map { qId -> questionIdMap[qId] ?: qId }
            )
        }

        return pack.copy(
            packId = packId,
            vocab = remintedVocab,
            grammarModules = remintedGrammar,
            passages = remintedPassages,
            questions = remintedQuestions,
            mockExams = remintedMocks
        )
    }

    private fun mintUniqueVocabId(
        source: String,
        word: String,
        pos: String,
        usedIds: Set<String>
    ): String {
        val prefix = if (source == ContentSources.AI) "ai_vocab" else slugify(source)
        val base = "${prefix}_${slugify(word)}_${slugify(pos)}"
        if (base !in usedIds) return base
        var suffix = 2
        while ("${base}_$suffix" in usedIds) {
            suffix++
        }
        return "${base}_$suffix"
    }

    private fun ensureUniqueId(base: String, usedIds: MutableSet<String>): String {
        if (usedIds.add(base)) return base
        var suffix = 2
        while (!usedIds.add("${base}_$suffix")) {
            suffix++
        }
        return "${base}_$suffix"
    }

    private fun slugify(value: String): String =
        value.trim()
            .lowercase(Locale.ROOT)
            .replace(NON_ALNUM_REGEX, "_")
            .trim('_')
            .ifEmpty { "item" }

    private fun decodeHighlightKeys(rawJson: String?): Set<String> {
        if (rawJson.isNullOrBlank()) return emptySet()
        return try {
            json.decodeFromString<List<String>>(rawJson)
                .asSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private companion object {
        const val MASTERED_VOCAB_INTERVAL_DAYS = 6
        const val WEEKLY_BACKUP_REMINDER_DAYS = 7
        const val DIFFICULTY_MOCK = "MOCK"
        const val DIFFICULTY_DIAGNOSTIC = "DIAGNOSTIC"
        const val SYNTHETIC_MINI_PREFIX = "synthetic_mini_mock"
        val NON_READING_TEXT_TYPES = setOf("AD", "LEAFLET", "CLOZE")
        val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
        val aiPackSequence = AtomicLong(0L)
    }
}
