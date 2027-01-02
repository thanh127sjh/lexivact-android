package com.lexivact.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class IdSourceRow(
    val id: String,
    val source: String
)

data class IdCreatedAtRow(
    val id: String,
    val createdAtEpochMs: Long
)

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1")
    suspend fun getProfile(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)

    @Query(
        """
        UPDATE user_profile
        SET appliedSeedVersion = :version,
            glossaryLicense = :license,
            glossaryAttribution = :attribution,
            updatedAtEpochMs = :updatedAtEpochMs
        WHERE id = 1
        """
    )
    suspend fun updateSeedMetadata(
        version: Int,
        license: String,
        attribution: String,
        updatedAtEpochMs: Long
    ): Int
}

@Dao
interface VocabDao {
    @Query("SELECT * FROM vocab_items ORDER BY cefrLevel ASC, word ASC")
    fun observeAll(): Flow<List<VocabItemEntity>>

    @Query("SELECT * FROM vocab_items ORDER BY cefrLevel ASC, word ASC")
    suspend fun getAll(): List<VocabItemEntity>

    @Query("SELECT * FROM vocab_items WHERE id = :id")
    suspend fun getById(id: String): VocabItemEntity?

    @Query("SELECT * FROM vocab_items WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<VocabItemEntity>

    @Query("SELECT id, source FROM vocab_items")
    suspend fun getAllIdSources(): List<IdSourceRow>

    @Query("SELECT id, createdAtEpochMs FROM vocab_items")
    suspend fun getAllCreatedAt(): List<IdCreatedAtRow>

    @Query(
        """
        SELECT * FROM vocab_items
        WHERE LOWER(TRIM(word)) = LOWER(TRIM(:word))
          AND LOWER(TRIM(pos)) = LOWER(TRIM(:pos))
        """
    )
    suspend fun findByWordAndPos(word: String, pos: String): List<VocabItemEntity>

    @Query(
        """
        SELECT * FROM vocab_items
        WHERE word LIKE '%' || :query || '%'
           OR meaningVi LIKE '%' || :query || '%'
           OR theme LIKE '%' || :query || '%'
        ORDER BY word ASC
        """
    )
    fun search(query: String): Flow<List<VocabItemEntity>>

    @Query("SELECT * FROM vocab_items WHERE source = :source ORDER BY word ASC")
    suspend fun getBySource(source: String): List<VocabItemEntity>

    @Query("SELECT * FROM vocab_items WHERE source != 'SEED' ORDER BY createdAtEpochMs DESC")
    suspend fun getNonSeedItems(): List<VocabItemEntity>

    @Query(
        """
        SELECT v.id FROM vocab_items v
        LEFT JOIN vocab_srs_state s ON v.id = s.vocabId
        WHERE s.vocabId IS NULL
        ORDER BY CASE v.cefrLevel
            WHEN 'B1' THEN 1
            WHEN 'B1+' THEN 2
            WHEN 'B2' THEN 3
            WHEN 'B2+' THEN 4
            WHEN 'C1' THEN 5
            ELSE 6
        END, v.id ASC
        """
    )
    suspend fun getUnseenVocabIds(): List<String>

    @Query(
        """
        SELECT v.id FROM vocab_items v
        LEFT JOIN vocab_srs_state s ON v.id = s.vocabId
        WHERE s.vocabId IS NULL AND v.cefrLevel IN (:cefrLevels)
        ORDER BY v.id ASC
        """
    )
    suspend fun getUnseenVocabIdsByCefr(cefrLevels: List<String>): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: VocabItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<VocabItemEntity>)

    @Query("DELETE FROM vocab_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM vocab_items")
    suspend fun countAll(): Int
}

@Dao
interface VocabSrsDao {
    @Query("SELECT * FROM vocab_srs_state")
    fun observeAll(): Flow<List<VocabSrsStateEntity>>

    @Query("SELECT * FROM vocab_srs_state")
    suspend fun getAll(): List<VocabSrsStateEntity>

    @Query("SELECT * FROM vocab_srs_state WHERE vocabId = :vocabId")
    suspend fun getByVocabId(vocabId: String): VocabSrsStateEntity?

    @Query(
        """
        SELECT * FROM vocab_srs_state
        WHERE dueEpochDay <= :todayEpochDay
        ORDER BY dueEpochDay ASC, lapses DESC, easeFactor ASC, vocabId ASC
        """
    )
    suspend fun getDueCards(todayEpochDay: Long): List<VocabSrsStateEntity>

    @Query("SELECT COUNT(*) FROM vocab_srs_state WHERE dueEpochDay <= :todayEpochDay")
    suspend fun countDueCards(todayEpochDay: Long): Int

    @Query("SELECT COUNT(*) FROM vocab_srs_state WHERE intervalDays >= :minIntervalDays")
    suspend fun countMastered(minIntervalDays: Int = 6): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: VocabSrsStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(states: List<VocabSrsStateEntity>)

    @Query("DELETE FROM vocab_srs_state WHERE vocabId = :vocabId")
    suspend fun deleteByVocabId(vocabId: String)
}

@Dao
interface GlossaryDao {
    @Query("SELECT * FROM offline_glossary WHERE lemma IN (:lemmas) ORDER BY lemma ASC, pos ASC")
    suspend fun lookupByCandidates(lemmas: List<String>): List<OfflineGlossaryEntity>

    @Query("SELECT * FROM offline_glossary WHERE lemma = LOWER(TRIM(:lemma)) ORDER BY pos ASC")
    suspend fun lookupByLemma(lemma: String): List<OfflineGlossaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<OfflineGlossaryEntity>)

    @Query("DELETE FROM offline_glossary")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM offline_glossary")
    suspend fun countAll(): Int
}

@Dao
interface GrammarModuleDao {
    @Query("SELECT * FROM grammar_modules ORDER BY orderIndex ASC")
    fun observeAll(): Flow<List<GrammarModuleEntity>>

    @Query("SELECT * FROM grammar_modules ORDER BY orderIndex ASC")
    suspend fun getAll(): List<GrammarModuleEntity>

    @Query("SELECT * FROM grammar_modules WHERE id = :id")
    suspend fun getById(id: String): GrammarModuleEntity?

    @Query("SELECT * FROM grammar_modules WHERE phase = :phase ORDER BY orderIndex ASC")
    suspend fun getByPhase(phase: String): List<GrammarModuleEntity>

    @Query("SELECT * FROM grammar_modules WHERE source != 'SEED' ORDER BY orderIndex ASC")
    suspend fun getNonSeedModules(): List<GrammarModuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(module: GrammarModuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(modules: List<GrammarModuleEntity>)

    @Query(
        """
        UPDATE grammar_modules
        SET masteryTier = :masteryTier,
            practiceCorrect = :practiceCorrect,
            practiceTotal = :practiceTotal,
            mastered = :mastered
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: String,
        masteryTier: String,
        practiceCorrect: Int,
        practiceTotal: Int,
        mastered: Boolean
    )
}

@Dao
interface ReadingPassageDao {
    @Query("SELECT * FROM reading_passages ORDER BY cefrLevel ASC, title ASC")
    fun observeAll(): Flow<List<ReadingPassageEntity>>

    @Query("SELECT * FROM reading_passages ORDER BY cefrLevel ASC, title ASC")
    suspend fun getAll(): List<ReadingPassageEntity>

    @Query("SELECT * FROM reading_passages WHERE id = :id")
    suspend fun getById(id: String): ReadingPassageEntity?

    @Query("SELECT * FROM reading_passages WHERE phase = :phase ORDER BY cefrLevel ASC, title ASC")
    suspend fun getByPhase(phase: String): List<ReadingPassageEntity>

    @Query("SELECT * FROM reading_passages WHERE source != 'SEED' ORDER BY title ASC")
    suspend fun getNonSeedPassages(): List<ReadingPassageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(passage: ReadingPassageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(passages: List<ReadingPassageEntity>)

    @Query(
        """
        UPDATE reading_passages
        SET completed = :completed,
            lastReadEpochDay = :lastReadEpochDay
        WHERE id = :id
        """
    )
    suspend fun updateReadState(id: String, completed: Boolean, lastReadEpochDay: Long?)
}

@Dao
interface QuestionDao {
    @Query("SELECT * FROM questions")
    fun observeAll(): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions")
    suspend fun getAll(): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE id = :id")
    suspend fun getById(id: String): QuestionEntity?

    @Query("SELECT * FROM questions WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<QuestionEntity>

    @Query("SELECT id, source FROM questions")
    suspend fun getAllIdSources(): List<IdSourceRow>

    @Query("SELECT * FROM questions WHERE moduleId = :moduleId ORDER BY id ASC")
    suspend fun getByModuleId(moduleId: String): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE moduleId = :moduleId AND difficulty = :difficulty ORDER BY id ASC")
    suspend fun getByModuleAndDifficulty(moduleId: String, difficulty: String): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE moduleId = :moduleId AND type = :type ORDER BY id ASC")
    suspend fun getByModuleAndType(moduleId: String, type: String): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE passageId = :passageId ORDER BY id ASC")
    suspend fun getByPassageId(passageId: String): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE phase = :phase AND type = :type ORDER BY id ASC")
    suspend fun getByPhaseAndType(phase: String, type: String): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE source != 'SEED' ORDER BY id ASC")
    suspend fun getNonSeedQuestions(): List<QuestionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(question: QuestionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(questions: List<QuestionEntity>)

    @Query("SELECT COUNT(*) FROM questions")
    suspend fun countAll(): Int
}

@Dao
interface ErrorLogDao {
    @Query("SELECT * FROM error_logs WHERE resolved = 0 ORDER BY nextReviewEpochDay ASC")
    fun observeActive(): Flow<List<ErrorLogEntity>>

    @Query("SELECT * FROM error_logs ORDER BY resolved ASC, nextReviewEpochDay ASC")
    fun observeAll(): Flow<List<ErrorLogEntity>>

    @Query("SELECT * FROM error_logs ORDER BY resolved ASC, nextReviewEpochDay ASC")
    suspend fun getAll(): List<ErrorLogEntity>

    @Query("SELECT * FROM error_logs WHERE questionId = :questionId")
    suspend fun getByQuestionId(questionId: String): ErrorLogEntity?

    @Query(
        """
        SELECT * FROM error_logs
        WHERE resolved = 0 AND nextReviewEpochDay <= :todayEpochDay
        ORDER BY nextReviewEpochDay ASC
        """
    )
    suspend fun getDueErrors(todayEpochDay: Long): List<ErrorLogEntity>

    @Query("SELECT COUNT(*) FROM error_logs WHERE resolved = 0 AND nextReviewEpochDay <= :todayEpochDay")
    suspend fun countDueErrors(todayEpochDay: Long): Int

    @Query("SELECT COUNT(*) FROM error_logs WHERE resolved = 0")
    suspend fun countActiveErrors(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(error: ErrorLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(errors: List<ErrorLogEntity>)

    @Query("DELETE FROM error_logs WHERE questionId = :questionId")
    suspend fun deleteByQuestionId(questionId: String)
}

@Dao
interface MockExamDao {
    @Query("SELECT * FROM mock_exams ORDER BY phase ASC, title ASC")
    fun observeAll(): Flow<List<MockExamEntity>>

    @Query("SELECT * FROM mock_exams ORDER BY phase ASC, title ASC")
    suspend fun getAll(): List<MockExamEntity>

    @Query("SELECT * FROM mock_exams WHERE id = :id")
    suspend fun getById(id: String): MockExamEntity?

    @Query("SELECT * FROM mock_exams WHERE phase = :phase ORDER BY title ASC")
    suspend fun getByPhase(phase: String): List<MockExamEntity>

    @Query("SELECT id, source FROM mock_exams")
    suspend fun getAllIdSources(): List<IdSourceRow>

    @Query("SELECT * FROM mock_exams WHERE source != 'SEED' ORDER BY title ASC")
    suspend fun getNonSeedExams(): List<MockExamEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(exam: MockExamEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(exams: List<MockExamEntity>)
}

@Dao
interface MockAttemptDao {
    @Query("SELECT * FROM mock_attempts ORDER BY completedAtEpochMs DESC")
    fun observeAll(): Flow<List<MockAttemptEntity>>

    @Query("SELECT * FROM mock_attempts ORDER BY completedAtEpochMs DESC")
    suspend fun getAll(): List<MockAttemptEntity>

    @Query("SELECT * FROM mock_attempts WHERE id = :id")
    suspend fun getById(id: String): MockAttemptEntity?

    @Query("SELECT * FROM mock_attempts WHERE examId = :examId ORDER BY completedAtEpochMs DESC")
    suspend fun getByExamId(examId: String): List<MockAttemptEntity>

    @Query(
        """
        SELECT * FROM mock_attempts
        WHERE phase = :phase
        ORDER BY completedAtEpochMs DESC
        LIMIT :limit
        """
    )
    suspend fun getRecentByPhase(phase: String, limit: Int): List<MockAttemptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(attempt: MockAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(attempts: List<MockAttemptEntity>)
}

@Dao
interface DailyStudyLogDao {
    @Query("SELECT * FROM daily_study_logs ORDER BY epochDay DESC")
    fun observeAll(): Flow<List<DailyStudyLogEntity>>

    @Query("SELECT * FROM daily_study_logs ORDER BY epochDay DESC")
    suspend fun getAll(): List<DailyStudyLogEntity>

    @Query("SELECT * FROM daily_study_logs WHERE epochDay = :epochDay")
    suspend fun getByEpochDay(epochDay: Long): DailyStudyLogEntity?

    @Query("SELECT * FROM daily_study_logs ORDER BY epochDay DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<DailyStudyLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: DailyStudyLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(logs: List<DailyStudyLogEntity>)
}

@Dao
interface DiagnosticSnapshotDao {
    @Query("SELECT * FROM diagnostic_snapshots ORDER BY takenAtEpochMs DESC")
    fun observeAll(): Flow<List<DiagnosticSnapshotEntity>>

    @Query("SELECT * FROM diagnostic_snapshots ORDER BY takenAtEpochMs DESC")
    suspend fun getAll(): List<DiagnosticSnapshotEntity>

    @Query("SELECT * FROM diagnostic_snapshots ORDER BY takenAtEpochMs DESC LIMIT 1")
    suspend fun getLatest(): DiagnosticSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: DiagnosticSnapshotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(snapshots: List<DiagnosticSnapshotEntity>)
}

@Dao
interface ReadingHighlightDao {
    @Query("SELECT * FROM reading_highlights WHERE passageId = :passageId")
    fun observeByPassageId(passageId: String): Flow<ReadingHighlightEntity?>

    @Query("SELECT * FROM reading_highlights WHERE passageId = :passageId")
    suspend fun getByPassageId(passageId: String): ReadingHighlightEntity?

    @Query("SELECT * FROM reading_highlights ORDER BY passageId ASC")
    suspend fun getAll(): List<ReadingHighlightEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(highlight: ReadingHighlightEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(highlights: List<ReadingHighlightEntity>)

    @Query("DELETE FROM reading_highlights WHERE passageId = :passageId")
    suspend fun deleteByPassageId(passageId: String)
}
