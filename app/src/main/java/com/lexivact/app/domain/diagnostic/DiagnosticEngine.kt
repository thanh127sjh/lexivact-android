package com.lexivact.app.domain.diagnostic

import kotlin.math.roundToInt

enum class MasteryTier {
    SOLID,
    RUSTY,
    GAP
}

enum class Confidence {
    SURE,
    UNSURE
}

enum class DiagnosticSection {
    GRAMMAR,
    VOCAB,
    READING
}

enum class CefrStartBand {
    B1_CORE,
    B1_PLUS_MIXED,
    B2_C1_FASTTRACK
}

enum class ReadingStartTier {
    WARMUP_B1,
    STANDARD_VACT_B2
}

data class DiagnosticAnswer(
    val questionId: String,
    val moduleId: String?,
    val section: DiagnosticSection,
    val isCorrect: Boolean,
    val confidence: Confidence,
    val elapsedSeconds: Int
)

data class DiagnosticReport(
    val grammarTiers: Map<String, MasteryTier>,
    val vocabStartBand: CefrStartBand,
    val readingStartTier: ReadingStartTier,
    val orderedModuleIds: List<String>,
    val estimatedBaselineOutOf30: Int
)

data class RoadmapWeekPlan(
    val weekNumber: Int,
    val focusModuleIds: List<String>,
    val readingCount: Int,
    val hasMiniMock: Boolean,
    val hasFullMock: Boolean,
    val phaseTitle: String
)

/**
 * Pure Kotlin diagnostic evaluator and 12-week adaptive roadmap planner.
 */
object DiagnosticEngine {

    private const val SOLID_TIME_LIMIT_SECONDS = 40
    private const val MASTERY_THRESHOLD_PERCENT = 80

    fun evaluate(
        answers: List<DiagnosticAnswer>,
        allModuleIdsInDefaultOrder: List<String>
    ): DiagnosticReport {
        val grammarAnswers = answers.filter { it.section == DiagnosticSection.GRAMMAR }
        val vocabAnswers = answers.filter { it.section == DiagnosticSection.VOCAB }
        val readingAnswers = answers.filter { it.section == DiagnosticSection.READING }

        val computedTiers = mutableMapOf<String, MasteryTier>()
        for (answer in grammarAnswers) {
            val modId = answer.moduleId?.takeIf { it.isNotBlank() } ?: continue
            val tier = classifyGrammarAnswer(answer)
            val existing = computedTiers[modId]
            computedTiers[modId] = if (existing == null) tier else worstTier(existing, tier)
        }

        val grammarTiers = linkedMapOf<String, MasteryTier>()
        for (moduleId in allModuleIdsInDefaultOrder) {
            grammarTiers[moduleId] = computedTiers[moduleId] ?: MasteryTier.RUSTY
        }
        for ((moduleId, tier) in computedTiers) {
            if (moduleId !in grammarTiers) {
                grammarTiers[moduleId] = tier
            }
        }

        val gapModules = allModuleIdsInDefaultOrder.filter { grammarTiers[it] == MasteryTier.GAP }
        val rustyModules = allModuleIdsInDefaultOrder.filter { grammarTiers[it] == MasteryTier.RUSTY }
        val solidModules = allModuleIdsInDefaultOrder.filter { grammarTiers[it] == MasteryTier.SOLID }
        val orderedModuleIds = gapModules + rustyModules + solidModules

        val vocabCorrect = scaledCountOutOfSix(vocabAnswers)
        val vocabStartBand = when {
            vocabCorrect <= 2 -> CefrStartBand.B1_CORE
            vocabCorrect <= 4 -> CefrStartBand.B1_PLUS_MIXED
            else -> CefrStartBand.B2_C1_FASTTRACK
        }

        val readingCorrect = scaledCountOutOfSix(readingAnswers)
        val readingStartTier = if (readingCorrect <= 3) {
            ReadingStartTier.WARMUP_B1
        } else {
            ReadingStartTier.STANDARD_VACT_B2
        }

        val estimatedBaselineOutOf30 = estimateBaseline(answers)

        return DiagnosticReport(
            grammarTiers = grammarTiers,
            vocabStartBand = vocabStartBand,
            readingStartTier = readingStartTier,
            orderedModuleIds = orderedModuleIds,
            estimatedBaselineOutOf30 = estimatedBaselineOutOf30
        )
    }

    fun isModuleMastered(drillCorrect: Int, drillTotal: Int, minSamples: Int = 1): Boolean {
        val requiredSamples = minSamples.coerceAtLeast(1)
        if (drillTotal < requiredSamples || drillCorrect < 0) return false
        return drillCorrect * 100 >= drillTotal * MASTERY_THRESHOLD_PERCENT
    }

    fun buildTwelveWeekRoadmap(
        orderedModuleIds: List<String>,
        grammarTiers: Map<String, MasteryTier>
    ): List<RoadmapWeekPlan> {
        val foundationWeeks = 4
        val perWeek = if (orderedModuleIds.isEmpty()) 0 else {
            (orderedModuleIds.size + foundationWeeks - 1) / foundationWeeks
        }
        val nonSolidModules = orderedModuleIds.filter { grammarTiers[it] != MasteryTier.SOLID }

        return (1..12).map { week ->
            when (week) {
                in 1..4 -> {
                    val start = (week - 1) * perWeek
                    val end = (start + perWeek).coerceAtMost(orderedModuleIds.size)
                    val weekModules = if (start < orderedModuleIds.size) {
                        orderedModuleIds.subList(start, end)
                    } else {
                        emptyList()
                    }
                    RoadmapWeekPlan(
                        weekNumber = week,
                        focusModuleIds = weekModules,
                        readingCount = 2,
                        hasMiniMock = false,
                        hasFullMock = (week == 4),
                        phaseTitle = "Tuần 1–4: Phục hồi nền & Nạp từ"
                    )
                }

                in 5..8 -> {
                    val chunk = if (nonSolidModules.isEmpty()) 0 else {
                        (nonSolidModules.size + 3) / 4
                    }
                    val start = (week - 5) * chunk
                    val end = (start + chunk).coerceAtMost(nonSolidModules.size)
                    val weekModules = if (start < nonSolidModules.size && chunk > 0) {
                        nonSolidModules.subList(start, end)
                    } else {
                        emptyList()
                    }
                    RoadmapWeekPlan(
                        weekNumber = week,
                        focusModuleIds = weekModules,
                        readingCount = 3,
                        hasMiniMock = true,
                        hasFullMock = (week == 6 || week == 8),
                        phaseTitle = "Tuần 5–8: Chính xác V-ACT & Đọc hiểu B2"
                    )
                }

                else -> {
                    RoadmapWeekPlan(
                        weekNumber = week,
                        focusModuleIds = emptyList(),
                        readingCount = if (week <= 10) 3 else 2,
                        hasMiniMock = false,
                        hasFullMock = true,
                        phaseTitle = "Tuần 9–12: Nước rút Luyện đề & Khóa mốc 25+/30"
                    )
                }
            }
        }
    }

    private fun classifyGrammarAnswer(answer: DiagnosticAnswer): MasteryTier {
        if (!answer.isCorrect) return MasteryTier.GAP
        return if (answer.confidence == Confidence.SURE && answer.elapsedSeconds <= SOLID_TIME_LIMIT_SECONDS) {
            MasteryTier.SOLID
        } else {
            MasteryTier.RUSTY
        }
    }

    private fun worstTier(a: MasteryTier, b: MasteryTier): MasteryTier {
        return if (tierSeverity(a) >= tierSeverity(b)) a else b
    }

    private fun tierSeverity(tier: MasteryTier): Int = when (tier) {
        MasteryTier.SOLID -> 0
        MasteryTier.RUSTY -> 1
        MasteryTier.GAP -> 2
    }

    private fun scaledCountOutOfSix(sectionAnswers: List<DiagnosticAnswer>): Int {
        if (sectionAnswers.isEmpty()) return 0
        val correct = sectionAnswers.count { it.isCorrect }
        return if (sectionAnswers.size <= 6) {
            correct
        } else {
            (correct * 6.0 / sectionAnswers.size).roundToInt()
        }
    }

    private fun estimateBaseline(answers: List<DiagnosticAnswer>): Int {
        if (answers.isEmpty()) return 0
        val totalWeighted = answers.sumOf { answer ->
            when {
                !answer.isCorrect -> 0.0
                answer.section == DiagnosticSection.GRAMMAR &&
                    classifyGrammarAnswer(answer) == MasteryTier.RUSTY -> 0.75
                else -> 1.0
            }
        }
        return ((totalWeighted / answers.size) * 30.0).roundToInt().coerceIn(0, 30)
    }
}
