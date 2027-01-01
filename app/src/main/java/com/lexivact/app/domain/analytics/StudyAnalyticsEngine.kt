package com.lexivact.app.domain.analytics

import com.lexivact.app.data.local.DailyStudyLogEntity
import com.lexivact.app.data.local.DiagnosticSnapshotEntity
import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.MockAttemptEntity
import com.lexivact.app.domain.diagnostic.DiagnosticReport
import com.lexivact.app.domain.diagnostic.MasteryTier
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.QuestionType
import kotlinx.serialization.decodeFromString
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

data class HeatmapDayCell(
    val epochDay: Long,
    val studyMinutes: Int,
    val completedBlocks: Int,
    val vocabTypedCount: Int,
    val drillAnsweredCount: Int,
    val intensityLevel: Int
)

enum class PacingStatus {
    ON_PACE,
    SLIGHTLY_SLOW,
    TOO_SLOW
}

data class QuestionTypeAnalytics(
    val type: QuestionType,
    val labelVi: String,
    val avgAccuracyPercent: Int,
    val avgSecondsPerQuestion: Int,
    val targetSecondsPerQuestion: Int,
    val pacingStatus: PacingStatus,
    val sampleAttempts: Int
)

data class TopTrapStat(
    val trapTag: String,
    val activeCount: Int,
    val totalWrongCount: Int
)

data class ModuleTierChange(
    val moduleId: String,
    val moduleTitle: String,
    val fromTier: MasteryTier,
    val toTier: MasteryTier
)

data class DiagnosticRetakeDiff(
    val previousBaselineOutOf30: Int?,
    val newBaselineOutOf30: Int,
    val baselineDelta: Int?,
    val upgradedModules: List<ModuleTierChange>,
    val regressedModules: List<ModuleTierChange>,
    val preservedMasteredModuleIds: List<String>,
    val newSolidCount: Int,
    val newRustyCount: Int,
    val newGapCount: Int
)

data class RetakePromptState(
    val shouldSuggest: Boolean,
    val daysSinceLastDiagnostic: Int?,
    val milestoneLabel: String
)

object StudyAnalyticsEngine {

    const val DEFAULT_HEATMAP_DAYS = 91
    const val RETAKE_WEEK_4_DAYS = 28
    const val RETAKE_WEEK_8_DAYS = 56

    private val vactTypes = listOf(
        QuestionType.VACT_WORD_CHOICE,
        QuestionType.VACT_ERROR_ID,
        QuestionType.VACT_CLOSEST_MEANING,
        QuestionType.VACT_READING
    )

    private val thptTypes = listOf(
        QuestionType.THPT_AD_CLOZE,
        QuestionType.THPT_LEAFLET_CLOZE,
        QuestionType.THPT_ORDERING,
        QuestionType.THPT_CLAUSE_INSERT,
        QuestionType.THPT_READING
    )

    fun buildNinetyDayHeatmap(
        logs: List<DailyStudyLogEntity>,
        todayEpochDay: Long,
        days: Int = DEFAULT_HEATMAP_DAYS
    ): List<HeatmapDayCell> {
        val safeDays = days.coerceAtLeast(1)
        val byDay = logs.associateBy { it.epochDay }
        val startDay = todayEpochDay - (safeDays - 1)
        return (0 until safeDays).map { offset ->
            val day = startDay + offset
            val log = byDay[day]
            val minutes = (log?.studyMinutes ?: 0).coerceAtLeast(0)
            val blocks = if (log == null) 0 else {
                listOf(log.vocabBlockDone, log.grammarBlockDone, log.readingBlockDone).count { it }
            }
            val typed = (log?.vocabTypedCount ?: 0).coerceAtLeast(0)
            val drilled = (log?.drillAnsweredCount ?: 0).coerceAtLeast(0)
            val level = computeIntensityLevel(
                studyMinutes = minutes,
                completedBlocks = blocks,
                vocabTypedCount = typed,
                drillAnsweredCount = drilled
            )
            HeatmapDayCell(
                epochDay = day,
                studyMinutes = minutes,
                completedBlocks = blocks,
                vocabTypedCount = typed,
                drillAnsweredCount = drilled,
                intensityLevel = level
            )
        }
    }

    fun computeIntensityLevel(
        studyMinutes: Int,
        completedBlocks: Int,
        vocabTypedCount: Int,
        drillAnsweredCount: Int
    ): Int = when {
        studyMinutes >= 75 || completedBlocks >= 3 -> 4
        studyMinutes >= 50 || completedBlocks == 2 -> 3
        studyMinutes >= 25 || completedBlocks == 1 -> 2
        studyMinutes > 0 || vocabTypedCount > 0 || drillAnsweredCount > 0 -> 1
        else -> 0
    }

    fun targetSecondsFor(type: QuestionType): Int = when (type) {
        QuestionType.VACT_WORD_CHOICE,
        QuestionType.VACT_ERROR_ID,
        QuestionType.VACT_CLOSEST_MEANING -> 50
        QuestionType.VACT_READING -> 80
        QuestionType.THPT_AD_CLOZE,
        QuestionType.THPT_LEAFLET_CLOZE,
        QuestionType.THPT_ORDERING,
        QuestionType.THPT_CLAUSE_INSERT,
        QuestionType.THPT_READING -> 75
    }

    fun labelViFor(type: QuestionType): String = when (type) {
        QuestionType.VACT_WORD_CHOICE -> "V-ACT • Chọn từ"
        QuestionType.VACT_ERROR_ID -> "V-ACT • Tìm lỗi sai"
        QuestionType.VACT_CLOSEST_MEANING -> "V-ACT • Đồng nghĩa / Diễn đạt"
        QuestionType.VACT_READING -> "V-ACT • Đọc hiểu (7+8 câu)"
        QuestionType.THPT_AD_CLOZE -> "THPTQG • Quảng cáo"
        QuestionType.THPT_LEAFLET_CLOZE -> "THPTQG • Tờ rơi"
        QuestionType.THPT_ORDERING -> "THPTQG • Sắp xếp"
        QuestionType.THPT_CLAUSE_INSERT -> "THPTQG • Điền mệnh đề"
        QuestionType.THPT_READING -> "THPTQG • Đọc hiểu (8+10 câu)"
    }

    fun aggregateMockTypeAnalytics(
        attempts: List<MockAttemptEntity>,
        phase: ExamPhase
    ): List<QuestionTypeAnalytics> {
        val orderedTypes = if (phase == ExamPhase.THPTQG) thptTypes else vactTypes
        val phaseAttempts = attempts.filter { it.phase == phase.name }
        if (phaseAttempts.isEmpty()) return emptyList()

        val accSums = mutableMapOf<String, Double>()
        val accCounts = mutableMapOf<String, Int>()
        val secSums = mutableMapOf<String, Double>()
        val secCounts = mutableMapOf<String, Int>()

        for (attempt in phaseAttempts) {
            val accMap = decodeFloatMap(attempt.sectionAccuracyJson)
            for ((k, v) in accMap) {
                if (!v.isFinite()) continue
                accSums[k] = (accSums[k] ?: 0.0) + v.toDouble()
                accCounts[k] = (accCounts[k] ?: 0) + 1
            }
            val secMap = decodeDoubleMap(attempt.avgSecondsByTypeJson)
            for ((k, v) in secMap) {
                if (!v.isFinite() || v < 0.0) continue
                secSums[k] = (secSums[k] ?: 0.0) + v
                secCounts[k] = (secCounts[k] ?: 0) + 1
            }
        }

        return orderedTypes.mapNotNull { type ->
            val key = type.name
            val samples = accCounts[key] ?: 0
            val secSamples = secCounts[key] ?: 0
            if (samples == 0 && secSamples == 0) return@mapNotNull null

            val avgAccRaw = if (samples > 0) accSums.getValue(key) / samples else 0.0
            val avgAccPercent = normalizeAccuracyPercent(avgAccRaw)
            val avgSec = if (secSamples > 0) secSums.getValue(key) / secSamples else 0.0
            val target = targetSecondsFor(type)
            val pacing = when {
                avgSec <= 0.0 || avgSec <= target.toDouble() -> PacingStatus.ON_PACE
                avgSec <= target * 1.25 -> PacingStatus.SLIGHTLY_SLOW
                else -> PacingStatus.TOO_SLOW
            }
            QuestionTypeAnalytics(
                type = type,
                labelVi = labelViFor(type),
                avgAccuracyPercent = avgAccPercent,
                avgSecondsPerQuestion = avgSec.roundToInt(),
                targetSecondsPerQuestion = target,
                pacingStatus = pacing,
                sampleAttempts = maxOf(samples, secSamples)
            )
        }
    }

    fun computeTopTraps(
        errors: List<ErrorLogEntity>,
        limit: Int = 5
    ): List<TopTrapStat> {
        if (limit <= 0 || errors.isEmpty()) return emptyList()
        return errors
            .filter { !it.resolved && it.trapTag.isNotBlank() }
            .groupBy { it.trapTag.trim() }
            .map { (tag, items) ->
                TopTrapStat(
                    trapTag = tag,
                    activeCount = items.size,
                    totalWrongCount = items.sumOf { it.wrongCount.coerceAtLeast(1) }
                )
            }
            .sortedWith(
                compareByDescending<TopTrapStat> { it.activeCount }
                    .thenByDescending { it.totalWrongCount }
                    .thenBy { it.trapTag }
            )
            .take(limit)
    }

    fun computeDiagnosticDiff(
        previousBaselineOutOf30: Int?,
        previousTiers: Map<String, MasteryTier>,
        newReport: DiagnosticReport,
        finalTiers: Map<String, MasteryTier>,
        preservedMasteredIds: List<String>,
        moduleTitlesById: Map<String, String>
    ): DiagnosticRetakeDiff {
        val upgraded = mutableListOf<ModuleTierChange>()
        val regressed = mutableListOf<ModuleTierChange>()

        for ((moduleId, newTier) in finalTiers) {
            val prevTier = previousTiers[moduleId] ?: continue
            val delta = tierRank(newTier) - tierRank(prevTier)
            val change = ModuleTierChange(
                moduleId = moduleId,
                moduleTitle = moduleTitlesById[moduleId] ?: moduleId,
                fromTier = prevTier,
                toTier = newTier
            )
            when {
                delta > 0 -> upgraded += change
                delta < 0 -> regressed += change
            }
        }

        val newBaseline = newReport.estimatedBaselineOutOf30
        val solidCount = finalTiers.values.count { it == MasteryTier.SOLID }
        val rustyCount = finalTiers.values.count { it == MasteryTier.RUSTY }
        val gapCount = finalTiers.values.count { it == MasteryTier.GAP }

        return DiagnosticRetakeDiff(
            previousBaselineOutOf30 = previousBaselineOutOf30,
            newBaselineOutOf30 = newBaseline,
            baselineDelta = previousBaselineOutOf30?.let { newBaseline - it },
            upgradedModules = upgraded.sortedBy { it.moduleId },
            regressedModules = regressed.sortedBy { it.moduleId },
            preservedMasteredModuleIds = preservedMasteredIds.sorted(),
            newSolidCount = solidCount,
            newRustyCount = rustyCount,
            newGapCount = gapCount
        )
    }

    fun evaluateRetakePrompt(
        onboardingCompleted: Boolean,
        snapshots: List<DiagnosticSnapshotEntity>,
        logs: List<DailyStudyLogEntity>,
        profileUpdatedAtEpochMs: Long,
        todayEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): RetakePromptState {
        if (!onboardingCompleted) {
            return RetakePromptState(
                shouldSuggest = false,
                daysSinceLastDiagnostic = null,
                milestoneLabel = ""
            )
        }

        val lastDiagDay: Long? = snapshots.maxByOrNull { it.takenAtEpochMs }?.epochDay
            ?: logs.minOfOrNull { it.epochDay }
            ?: profileUpdatedAtEpochMs.takeIf { it > 0L }?.let {
                Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate().toEpochDay()
            }

        if (lastDiagDay == null) {
            return RetakePromptState(
                shouldSuggest = false,
                daysSinceLastDiagnostic = null,
                milestoneLabel = ""
            )
        }

        val elapsedDays = (todayEpochDay - lastDiagDay).toInt().coerceAtLeast(0)
        return when {
            elapsedDays >= RETAKE_WEEK_8_DAYS -> RetakePromptState(
                shouldSuggest = true,
                daysSinceLastDiagnostic = elapsedDays,
                milestoneLabel = "Mốc Tuần 8"
            )
            elapsedDays >= RETAKE_WEEK_4_DAYS -> RetakePromptState(
                shouldSuggest = true,
                daysSinceLastDiagnostic = elapsedDays,
                milestoneLabel = "Mốc Tuần 4"
            )
            else -> RetakePromptState(
                shouldSuggest = false,
                daysSinceLastDiagnostic = elapsedDays,
                milestoneLabel = ""
            )
        }
    }

    fun tierRank(tier: MasteryTier): Int = when (tier) {
        MasteryTier.GAP -> 0
        MasteryTier.RUSTY -> 1
        MasteryTier.SOLID -> 2
    }

    private fun normalizeAccuracyPercent(rawValue: Double): Int {
        val pct = if (rawValue in 0.0..1.0) rawValue * 100.0 else rawValue
        return pct.roundToInt().coerceIn(0, 100)
    }

    private fun decodeFloatMap(rawJson: String): Map<String, Float> = try {
        PackValidator.json.decodeFromString<Map<String, Float>>(rawJson)
    } catch (_: Exception) {
        emptyMap()
    }

    private fun decodeDoubleMap(rawJson: String): Map<String, Double> = try {
        PackValidator.json.decodeFromString<Map<String, Double>>(rawJson)
    } catch (_: Exception) {
        emptyMap()
    }
}
