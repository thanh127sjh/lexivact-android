package com.lexivact.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.lexivact.app.domain.diagnostic.CefrStartBand
import com.lexivact.app.domain.diagnostic.MasteryTier
import com.lexivact.app.domain.diagnostic.ReadingStartTier
import com.lexivact.app.domain.errorlog.ErrorLogState
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.srs.SrsCardState
import kotlinx.serialization.Serializable

object ContentSources {
    const val SEED = "SEED"
    const val CUSTOM = "CUSTOM"
    const val READING = "READING"
    const val AI = "AI"
}

@Serializable
@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val onboardingCompleted: Boolean = false,
    val currentPhase: String = ExamPhase.VACT.name,
    val vactExamEpochDay: Long? = null,
    val thptExamEpochDay: Long? = null,
    val dailyNewVocabTarget: Int = 17,
    val dailyReviewCap: Int = 40,
    val dailyStudyMinutesTarget: Int = 90,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val fontScale: Float = 1.0f,
    val darkMode: Boolean = false,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastActiveEpochDay: Long? = null,
    val diagnosticBaselineOutOf30: Int? = null,
    val vocabStartBand: String = CefrStartBand.B1_CORE.name,
    val readingStartTier: String = ReadingStartTier.WARMUP_B1.name,
    val appliedSeedVersion: Int = 0,
    val glossaryLicense: String = "",
    val glossaryAttribution: String = "",
    @ColumnInfo(defaultValue = "0")
    val lastBackupEpochMs: Long = 0L,
    @ColumnInfo(defaultValue = "0")
    val backupReminderDismissedUntilEpochDay: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

@Serializable
@Entity(
    tableName = "vocab_items",
    indices = [
        Index(value = ["word", "pos"]),
        Index(value = ["source"]),
        Index(value = ["theme", "cefrLevel"])
    ]
)
data class VocabItemEntity(
    @PrimaryKey val id: String,
    val word: String,
    val pos: String,
    val ipa: String = "",
    val meaningVi: String,
    val theme: String = "General",
    val cefrLevel: String = "B1",
    val wordFamilyJson: String = "[]",
    val collocationsJson: String = "[]",
    val synonymsJson: String = "[]",
    val antonymsJson: String = "[]",
    val clozeSentence: String,
    val clozeAnswer: String,
    val exampleVi: String = "",
    val spellingTrapNote: String = "",
    val source: String = ContentSources.SEED,
    val createdAtEpochMs: Long = 0L
)

@Serializable
@Entity(
    tableName = "vocab_srs_state",
    indices = [
        Index(value = ["dueEpochDay"])
    ]
)
data class VocabSrsStateEntity(
    @PrimaryKey val vocabId: String,
    val easeFactor: Double = 2.5,
    val intervalDays: Int = 0,
    val repetitions: Int = 0,
    val lapses: Int = 0,
    val dueEpochDay: Long = 0L,
    val lastTypingAccuracy: Float = 0f,
    val lastReviewedEpochDay: Long? = null
) {
    fun toDomain(): SrsCardState = SrsCardState(
        vocabId = vocabId,
        easeFactor = easeFactor,
        intervalDays = intervalDays,
        repetitions = repetitions,
        lapses = lapses,
        dueEpochDay = dueEpochDay
    )
}

fun SrsCardState.toEntity(
    lastTypingAccuracy: Float = 0f,
    lastReviewedEpochDay: Long? = null
): VocabSrsStateEntity = VocabSrsStateEntity(
    vocabId = vocabId,
    easeFactor = easeFactor,
    intervalDays = intervalDays,
    repetitions = repetitions,
    lapses = lapses,
    dueEpochDay = dueEpochDay,
    lastTypingAccuracy = lastTypingAccuracy,
    lastReviewedEpochDay = lastReviewedEpochDay
)

@Serializable
@Entity(
    tableName = "offline_glossary",
    primaryKeys = ["lemma", "pos"],
    indices = [
        Index(value = ["lemma"])
    ]
)
data class OfflineGlossaryEntity(
    val lemma: String,
    val pos: String,
    val ipa: String,
    val meaningVi: String,
    val cefrLevel: String = ""
)

@Serializable
@Entity(
    tableName = "grammar_modules",
    indices = [
        Index(value = ["orderIndex"]),
        Index(value = ["phase"])
    ]
)
data class GrammarModuleEntity(
    @PrimaryKey val id: String,
    val orderIndex: Int,
    val title: String,
    val coreIdeaVi: String,
    val formulaAndSignalsJson: String = "[]",
    val trapMatrixJson: String = "[]",
    val starterQuestionCount: Int = 12,
    val advancedQuestionCount: Int = 8,
    val phase: String = ExamPhase.VACT.name,
    val masteryTier: String = MasteryTier.RUSTY.name,
    val practiceCorrect: Int = 0,
    val practiceTotal: Int = 0,
    val mastered: Boolean = false,
    val source: String = ContentSources.SEED
)

@Serializable
@Entity(
    tableName = "reading_passages",
    indices = [
        Index(value = ["phase", "cefrLevel"]),
        Index(value = ["source"])
    ]
)
data class ReadingPassageEntity(
    @PrimaryKey val id: String,
    val title: String,
    val phase: String = ExamPhase.VACT.name,
    val cefrLevel: String,
    val textType: String = "ARTICLE",
    val paragraphsJson: String = "[]",
    val sentencesJson: String = "[]",
    val wordCount: Int = 0,
    val completed: Boolean = false,
    val lastReadEpochDay: Long? = null,
    val source: String = ContentSources.SEED
)

@Serializable
@Entity(
    tableName = "questions",
    indices = [
        Index(value = ["moduleId", "type"]),
        Index(value = ["passageId"]),
        Index(value = ["phase", "type"]),
        Index(value = ["source"])
    ]
)
data class QuestionEntity(
    @PrimaryKey val id: String,
    val type: String,
    val phase: String = ExamPhase.VACT.name,
    val moduleId: String? = null,
    val passageId: String? = null,
    val difficulty: String = "STARTER",
    val prompt: String,
    val segmentsJson: String = "[]",
    val optionsJson: String = "[]",
    val correctIndex: Int,
    val optionExplanationsJson: String = "[]",
    val trapTag: String,
    val evidenceSentenceIdx: Int? = null,
    val sourceLabel: String = "",
    val source: String = ContentSources.SEED
)

@Serializable
@Entity(
    tableName = "error_logs",
    indices = [
        Index(value = ["resolved", "nextReviewEpochDay"]),
        Index(value = ["trapTag"])
    ]
)
data class ErrorLogEntity(
    @PrimaryKey val questionId: String,
    val selectedOptionIndex: Int = -1,
    val trapTag: String,
    val stage: Int = 0,
    val nextReviewEpochDay: Long = 0L,
    val resolved: Boolean = false,
    val wrongCount: Int = 1,
    val lastAttemptEpochDay: Long = 0L
) {
    fun toDomain(): ErrorLogState = ErrorLogState(
        questionId = questionId,
        trapTag = trapTag,
        stage = stage,
        nextReviewEpochDay = nextReviewEpochDay,
        resolved = resolved
    )
}

fun ErrorLogState.toEntity(
    selectedOptionIndex: Int = -1,
    wrongCount: Int = 1,
    lastAttemptEpochDay: Long = 0L
): ErrorLogEntity = ErrorLogEntity(
    questionId = questionId,
    selectedOptionIndex = selectedOptionIndex,
    trapTag = trapTag,
    stage = stage,
    nextReviewEpochDay = nextReviewEpochDay,
    resolved = resolved,
    wrongCount = wrongCount,
    lastAttemptEpochDay = lastAttemptEpochDay
)

@Serializable
@Entity(
    tableName = "mock_exams",
    indices = [
        Index(value = ["phase"]),
        Index(value = ["source"])
    ]
)
data class MockExamEntity(
    @PrimaryKey val id: String,
    val title: String,
    val phase: String,
    val durationMinutes: Int,
    val questionIdsJson: String = "[]",
    val description: String = "",
    val source: String = ContentSources.SEED
)

@Serializable
@Entity(
    tableName = "mock_attempts",
    indices = [
        Index(value = ["examId"]),
        Index(value = ["phase", "completedAtEpochMs"])
    ]
)
data class MockAttemptEntity(
    @PrimaryKey val id: String,
    val examId: String,
    val phase: String,
    val rawCorrect: Int,
    val totalQuestions: Int,
    val scaledScore: Double,
    val maxScaledScore: Double,
    val sectionAccuracyJson: String = "{}",
    val avgSecondsByTypeJson: String = "{}",
    val responsesJson: String = "[]",
    val durationSeconds: Int = 0,
    val completedAtEpochMs: Long = 0L
)

@Serializable
@Entity(tableName = "daily_study_logs")
data class DailyStudyLogEntity(
    @PrimaryKey val epochDay: Long,
    val studyMinutes: Int = 0,
    val vocabBlockDone: Boolean = false,
    val grammarBlockDone: Boolean = false,
    val readingBlockDone: Boolean = false,
    val vocabTypedCount: Int = 0,
    val drillAnsweredCount: Int = 0,
    val drillCorrectCount: Int = 0,
    val errorReviewedCount: Int = 0
)

@Serializable
@Entity(
    tableName = "diagnostic_snapshots",
    indices = [
        Index(value = ["takenAtEpochMs"])
    ]
)
data class DiagnosticSnapshotEntity(
    @PrimaryKey val id: String,
    val takenAtEpochMs: Long,
    val epochDay: Long,
    val estimatedBaselineOutOf30: Int,
    val vocabStartBand: String,
    val readingStartTier: String,
    val solidCount: Int,
    val rustyCount: Int,
    val gapCount: Int,
    val moduleTiersJson: String = "{}",
    val isInitial: Boolean = false
)

@Serializable
@Entity(tableName = "reading_highlights")
data class ReadingHighlightEntity(
    @PrimaryKey val passageId: String,
    val tokenKeysJson: String = "[]",
    val updatedAtEpochMs: Long = 0L
)
