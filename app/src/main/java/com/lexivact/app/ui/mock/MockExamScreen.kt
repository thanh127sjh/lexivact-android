package com.lexivact.app.ui.mock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lexivact.app.AppContainer
import com.lexivact.app.data.local.ContentSources
import com.lexivact.app.data.local.MockAttemptEntity
import com.lexivact.app.data.local.MockExamEntity
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.domain.exam.MockQuestionResponse
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.QuestionType
import com.lexivact.app.ui.grammar.QuestionCardView
import com.lexivact.app.ui.theme.extendedColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val AttemptDateFormatter = DateTimeFormatter.ofPattern("dd/MM HH:mm")
private val SentenceSplitRegex = Regex("(?<=[.!?])\\s+")

// =====================================================================
// Pure JVM-testable Mock Exam helpers
// =====================================================================

internal fun formatCountdown(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val secs = safe % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, secs)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, secs)
    }
}

internal fun encodeMockIntMap(map: Map<Int, Int>): String =
    map.entries
        .sortedBy { it.key }
        .joinToString(",") { "${it.key}:${it.value}" }

internal fun decodeMockIntMap(raw: String): Map<Int, Int> {
    if (raw.isBlank()) return emptyMap()
    val result = linkedMapOf<Int, Int>()
    for (entry in raw.split(",")) {
        val parts = entry.split(":")
        if (parts.size != 2) continue
        val key = parts[0].trim().toIntOrNull() ?: continue
        val value = parts[1].trim().toIntOrNull() ?: continue
        result[key] = value
    }
    return result
}

internal fun encodeMockIntSet(values: Set<Int>): String =
    values.sorted().joinToString(",")

internal fun decodeMockIntSet(raw: String): Set<Int> {
    if (raw.isBlank()) return emptySet()
    return raw.split(",")
        .mapNotNull { it.trim().toIntOrNull() }
        .toSet()
}

internal fun encodeMockStringList(values: List<String>): String =
    values.filter { it.isNotEmpty() }.joinToString("\u001F")

internal fun decodeMockStringList(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    return raw.split("\u001F").filter { it.isNotEmpty() }
}

internal fun buildMockResponses(
    questions: List<QuestionEntity>,
    answersByIndex: Map<Int, Int>,
    elapsedByIndex: Map<Int, Int>
): Pair<List<MockQuestionResponse>, Map<String, Int>> {
    val selectedByQuestionId = linkedMapOf<String, Int>()
    val responses = questions.mapIndexed { index, question ->
        val selected = answersByIndex[index] ?: -1
        val type = QuestionType.entries.firstOrNull { it.name == question.type }
            ?: QuestionType.VACT_WORD_CHOICE
        val elapsed = (elapsedByIndex[index] ?: 0).coerceAtLeast(0)
        selectedByQuestionId[question.id] = selected
        MockQuestionResponse(
            questionId = question.id,
            type = type,
            isCorrect = selected == question.correctIndex,
            elapsedSeconds = elapsed
        )
    }
    return responses to selectedByQuestionId
}

internal fun formatScaledScore(score: Double, maxScaledScore: Double): String {
    val maxLabel = if (maxScaledScore % 1.0 == 0.0) {
        maxScaledScore.toInt().toString()
    } else {
        String.format(Locale.ROOT, "%.1f", maxScaledScore)
    }
    val scoreLabel = when {
        score % 1.0 == 0.0 -> score.toInt().toString()
        (score * 10.0) % 1.0 == 0.0 -> String.format(Locale.ROOT, "%.1f", score)
        else -> String.format(Locale.ROOT, "%.2f", score)
    }
    return "$scoreLabel/$maxLabel"
}

internal fun parseSectionAccuracyJson(raw: String): Map<QuestionType, Pair<Int, Int>> {
    if (raw.isBlank()) return emptyMap()
    return try {
        val rawMap = PackValidator.json.decodeFromString<Map<String, Pair<Int, Int>>>(raw)
        val result = linkedMapOf<QuestionType, Pair<Int, Int>>()
        for ((key, value) in rawMap) {
            val type = QuestionType.entries.firstOrNull { it.name == key } ?: continue
            result[type] = value
        }
        result
    } catch (_: Exception) {
        emptyMap()
    }
}

internal fun parseAvgSecondsJson(raw: String): Map<QuestionType, Int> {
    if (raw.isBlank()) return emptyMap()
    return try {
        val rawMap = PackValidator.json.decodeFromString<Map<String, Int>>(raw)
        val result = linkedMapOf<QuestionType, Int>()
        for ((key, value) in rawMap) {
            val type = QuestionType.entries.firstOrNull { it.name == key } ?: continue
            result[type] = value
        }
        result
    } catch (_: Exception) {
        emptyMap()
    }
}

internal fun resolveEvidenceSentenceText(
    passage: ReadingPassageEntity?,
    evidenceSentenceIdx: Int?
): String? {
    if (passage == null || evidenceSentenceIdx == null || evidenceSentenceIdx < 0) return null
    val explicit = decodeJsonStringList(passage.sentencesJson)
    val sentences = if (explicit.isNotEmpty()) {
        explicit
    } else {
        decodeJsonStringList(passage.paragraphsJson).flatMap { paragraph ->
            paragraph.trim()
                .split(SentenceSplitRegex)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }
    }
    return sentences.getOrNull(evidenceSentenceIdx)?.takeIf { it.isNotBlank() }
}

internal fun isVactSelectableDuration(exam: MockExamEntity): Boolean =
    exam.phase == ExamPhase.VACT.name

internal fun mockQuestionTypeLabel(type: QuestionType): String = when (type) {
    QuestionType.VACT_WORD_CHOICE -> "Chọn từ (V-ACT)"
    QuestionType.VACT_ERROR_ID -> "Tìm lỗi sai (V-ACT)"
    QuestionType.VACT_CLOSEST_MEANING -> "Đồng nghĩa (V-ACT)"
    QuestionType.VACT_READING -> "Đọc hiểu (V-ACT)"
    QuestionType.THPT_AD_CLOZE -> "Quảng cáo (THPTQG)"
    QuestionType.THPT_LEAFLET_CLOZE -> "Tờ rơi (THPTQG)"
    QuestionType.THPT_ORDERING -> "Sắp xếp (THPTQG)"
    QuestionType.THPT_CLAUSE_INSERT -> "Chèn câu (THPTQG)"
    QuestionType.THPT_READING -> "Đọc hiểu (THPTQG)"
}

private fun decodeJsonStringList(rawJson: String): List<String> = try {
    PackValidator.json.decodeFromString<List<String>>(rawJson)
} catch (_: Exception) {
    emptyList()
}

private fun sourceBadgeLabel(source: String): String = when (source) {
    ContentSources.SEED -> "Đề gốc"
    ContentSources.AI -> "AI tạo"
    else -> "Tự nhập"
}

private fun contentColorForBackground(background: Color): Color =
    if (background.luminance() > 0.20f) Color(0xFF0F172A) else Color.White

private fun formatAttemptDate(epochMs: Long): String {
    if (epochMs <= 0L) return "Gần đây"
    return Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(AttemptDateFormatter)
}

private fun resolveAttemptTitle(
    attempt: MockAttemptEntity,
    examsById: Map<String, MockExamEntity>
): String {
    examsById[attempt.examId]?.let { return it.title }
    return if (attempt.examId.startsWith("synthetic_mini_mock")) {
        "Mini-Mock Hỗn hợp (${attempt.totalQuestions} câu)"
    } else {
        attempt.examId
    }
}

// =====================================================================
// Mock Exam Hub Screen
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MockExamHubScreen(
    container: AppContainer,
    onStartExam: (examId: String, durationMinutes: Int?) -> Unit,
    onStartSyntheticMini: () -> Unit,
    modifier: Modifier = Modifier
) {
    val repository = container.studyRepository
    val examsFlow = remember(repository) { repository.observeMockExams() }
    val attemptsFlow = remember(repository) { repository.observeMockAttempts() }
    val activeErrorsFlow = remember(repository) { repository.observeActiveErrors() }
    val exams by examsFlow.collectAsState(initial = emptyList())
    val attempts by attemptsFlow.collectAsState(initial = emptyList())
    val activeErrors by activeErrorsFlow.collectAsState(initial = emptyList())

    var selectedVactMinutes by rememberSaveable { mutableIntStateOf(40) }
    var expandedAttemptId by rememberSaveable { mutableStateOf<String?>(null) }

    val examsById = remember(exams) { exams.associateBy { it.id } }
    val vactExams = remember(exams) { exams.filter { it.phase == ExamPhase.VACT.name } }
    val thptExams = remember(exams) { exams.filter { it.phase == ExamPhase.THPTQG.name } }
    val sharedExams = remember(exams) {
        exams.filter { it.phase != ExamPhase.VACT.name && it.phase != ExamPhase.THPTQG.name }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Thi thử bấm giờ",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Đếm ngược thực chiến & tự đẩy câu sai vào Sổ lỗi",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Prominent Synthetic Mini-Mock Launcher
            item {
                SyntheticMiniMockHeroCard(
                    activeErrorCount = activeErrors.size,
                    onStart = onStartSyntheticMini
                )
            }

            // V-ACT Phase 1 section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Chặng 1 • V-ACT (30 câu)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Thời lượng:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(35 to "35 phút (Áp lực)", 40 to "40 phút (Chuẩn)").forEach { (mins, label) ->
                            val selected = selectedVactMinutes == mins
                            FilterChip(
                                selected = selected,
                                onClick = { selectedVactMinutes = mins },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = contentColorForBackground(MaterialTheme.colorScheme.primary)
                                )
                            )
                        }
                    }
                }
            }

            if (vactExams.isNotEmpty()) {
                items(vactExams, key = { it.id }) { exam ->
                    MockExamListCard(
                        exam = exam,
                        displayDurationMinutes = selectedVactMinutes,
                        onStart = { onStartExam(exam.id, selectedVactMinutes) }
                    )
                }
            } else {
                item {
                    EmptyExamSectionCard(
                        text = "Chưa có đề V-ACT 30 câu. Bạn có thể làm Mini-Mock 15 câu ở trên hoặc nhập gói đề LexiVactPackV1 tại mục Kho & AI."
                    )
                }
            }

            // THPTQG Phase 2 section
            item {
                Text(
                    text = "Chặng 2 • THPTQG 2027 QĐ 764 (40 câu / 50 phút)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (thptExams.isNotEmpty()) {
                items(thptExams, key = { it.id }) { exam ->
                    MockExamListCard(
                        exam = exam,
                        displayDurationMinutes = exam.durationMinutes,
                        onStart = { onStartExam(exam.id, null) }
                    )
                }
            } else {
                item {
                    EmptyExamSectionCard(
                        text = "Chưa có đề THPTQG 40 câu trong kho dữ liệu hiện tại."
                    )
                }
            }

            if (sharedExams.isNotEmpty()) {
                item {
                    Text(
                        text = "Đề tổng hợp khác",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(sharedExams, key = { it.id }) { exam ->
                    MockExamListCard(
                        exam = exam,
                        displayDurationMinutes = exam.durationMinutes,
                        onStart = { onStartExam(exam.id, null) }
                    )
                }
            }

            // Recent attempt history
            item {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Lịch sử làm bài gần đây",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            if (attempts.isEmpty()) {
                item {
                    EmptyExamSectionCard(
                        text = "Chưa có lượt thi thử nào. Hoàn thành bài đầu tiên để xem biểu đồ điểm và tốc độ theo dạng câu."
                    )
                }
            } else {
                items(attempts.take(10), key = { it.id }) { attempt ->
                    MockAttemptHistoryCard(
                        title = resolveAttemptTitle(attempt, examsById),
                        attempt = attempt,
                        expanded = expandedAttemptId == attempt.id,
                        onToggleExpand = {
                            expandedAttemptId = if (expandedAttemptId == attempt.id) null else attempt.id
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SyntheticMiniMockHeroCard(
    activeErrorCount: Int,
    onStart: () -> Unit
) {
    val accentBg = MaterialTheme.colorScheme.primaryContainer
    val accentInk = MaterialTheme.colorScheme.onPrimaryContainer
    val buttonBg = MaterialTheme.colorScheme.primary
    val buttonInk = contentColorForBackground(buttonBg)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = accentBg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "TUẦN 5–8 • KHUYÊN DÙNG",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = buttonInk,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Quiz,
                    contentDescription = null,
                    tint = accentInk,
                    modifier = Modifier.size(22.dp)
                )
            }

            Text(
                text = "Mini-Mock 15 câu (Sổ lỗi & Tổng hợp)",
                style = MaterialTheme.typography.titleLarge,
                color = accentInk
            )

            Text(
                text = if (activeErrorCount > 0) {
                    "Tự động ưu tiên $activeErrorCount câu chưa khắc phục trong Sổ lỗi 1–3–7, bổ sung thêm câu mới đủ 15 câu bấm giờ."
                } else {
                    "Ghép tự động 15 câu hỗn hợp theo chặng học hiện tại để giữ nhịp làm bài dưới áp lực thời gian."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = accentInk.copy(alpha = 0.90f)
            )

            Button(
                onClick = onStart,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = buttonBg,
                    contentColor = buttonInk
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Bắt đầu Mini-Mock")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MockExamListCard(
    exam: MockExamEntity,
    displayDurationMinutes: Int,
    onStart: () -> Unit
) {
    val questionCount = remember(exam.questionIdsJson) {
        decodeJsonStringList(exam.questionIdsJson).size
    }
    val btnBg = MaterialTheme.colorScheme.primary
    val btnInk = contentColorForBackground(btnBg)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MockBadge(
                    text = if (exam.phase == ExamPhase.THPTQG.name) "THPTQG" else "V-ACT",
                    background = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer
                )
                MockBadge(
                    text = "$questionCount câu",
                    background = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MockBadge(
                    text = "$displayDurationMinutes phút",
                    background = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MockBadge(
                    text = sourceBadgeLabel(exam.source),
                    background = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = exam.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (exam.description.isNotBlank()) {
                Text(
                    text = exam.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = onStart,
                enabled = questionCount > 0,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = btnBg,
                    contentColor = btnInk
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.Timer,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Vào phòng thi ($displayDurationMinutes phút)")
            }
        }
    }
}

@Composable
private fun MockAttemptHistoryCard(
    title: String,
    attempt: MockAttemptEntity,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val ext = MaterialTheme.extendedColors
    val accuracyRatio = if (attempt.totalQuestions > 0) {
        attempt.rawCorrect.toFloat() / attempt.totalQuestions.toFloat()
    } else {
        0f
    }
    val scoreColor = when {
        accuracyRatio >= 0.80f -> ext.correctContainer
        accuracyRatio >= 0.55f -> ext.warningContainer
        else -> ext.errorContainer
    }
    val scoreInk = when {
        accuracyRatio >= 0.80f -> ext.onCorrectContainer
        accuracyRatio >= 0.55f -> ext.onWarningContainer
        else -> ext.onErrorContainer
    }

    val sectionAccuracy = remember(attempt.sectionAccuracyJson) {
        parseSectionAccuracyJson(attempt.sectionAccuracyJson)
    }
    val avgSeconds = remember(attempt.avgSecondsByTypeJson) {
        parseAvgSecondsJson(attempt.avgSecondsByTypeJson)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatAttemptDate(attempt.completedAtEpochMs)} • ${formatCountdown(attempt.durationSeconds)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = scoreColor
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = formatScaledScore(attempt.scaledScore, attempt.maxScaledScore),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = scoreInk
                        )
                        Text(
                            text = "${attempt.rawCorrect}/${attempt.totalQuestions} câu",
                            style = MaterialTheme.typography.labelSmall,
                            color = scoreInk
                        )
                    }
                }
            }

            if (expanded && sectionAccuracy.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                sectionAccuracy.forEach { (type, pair) ->
                    val secAvg = avgSeconds[type] ?: 0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = mockQuestionTypeLabel(type),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${pair.first}/${pair.second} • TB ${secAvg}s/câu",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyExamSectionCard(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun MockBadge(
    text: String,
    background: Color,
    content: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = background
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = content,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

// =====================================================================
// Timed Mock Exam Runner & Score Report / Review Screen
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MockExamRunnerScreen(
    container: AppContainer,
    examId: String?,
    durationOverrideMinutes: Int?,
    syntheticMini: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val ext = MaterialTheme.extendedColors

    // Persist active exam session across rotation & Dark Mode toggles.
    var effectiveExamId by rememberSaveable(examId, syntheticMini) { mutableStateOf(examId.orEmpty()) }
    var examTitle by rememberSaveable(examId, syntheticMini) {
        mutableStateOf(if (syntheticMini) "Mini-Mock Hỗn hợp" else "Đề thi thử")
    }
    var examPhaseName by rememberSaveable(examId, syntheticMini) { mutableStateOf(ExamPhase.VACT.name) }
    var totalDurationSeconds by rememberSaveable(examId, syntheticMini, durationOverrideMinutes) {
        mutableIntStateOf(0)
    }
    var savedQuestionIdsRaw by rememberSaveable(examId, syntheticMini) { mutableStateOf("") }

    var answersRaw by rememberSaveable(examId, syntheticMini) { mutableStateOf("") }
    var flaggedRaw by rememberSaveable(examId, syntheticMini) { mutableStateOf("") }
    var elapsedByIndexRaw by rememberSaveable(examId, syntheticMini) { mutableStateOf("") }
    var currentIndex by rememberSaveable(examId, syntheticMini) { mutableIntStateOf(0) }
    var remainingSeconds by rememberSaveable(examId, syntheticMini, durationOverrideMinutes) { mutableIntStateOf(0) }
    var timerInitialized by rememberSaveable(examId, syntheticMini, durationOverrideMinutes) { mutableStateOf(false) }

    var isSubmitted by rememberSaveable(examId, syntheticMini) { mutableStateOf(false) }
    var autoSubmitted by rememberSaveable(examId, syntheticMini) { mutableStateOf(false) }
    var autoSubmitAttempted by rememberSaveable(examId, syntheticMini) { mutableStateOf(false) }
    var isReviewMode by rememberSaveable(examId, syntheticMini) { mutableStateOf(false) }
    var reviewFilterWrongOnly by rememberSaveable(examId, syntheticMini) { mutableStateOf(false) }

    // Persisted score summary so Score Report survives rotation / Dark Mode toggle.
    var submissionRawCorrect by rememberSaveable(examId, syntheticMini) { mutableIntStateOf(0) }
    var submissionTotalQuestions by rememberSaveable(examId, syntheticMini) { mutableIntStateOf(0) }
    var submissionScaledScore by rememberSaveable(examId, syntheticMini) { mutableDoubleStateOf(0.0) }
    var submissionMaxScaledScore by rememberSaveable(examId, syntheticMini) { mutableDoubleStateOf(300.0) }
    var submissionDurationSeconds by rememberSaveable(examId, syntheticMini) { mutableIntStateOf(0) }
    var submissionLoggedErrorsCount by rememberSaveable(examId, syntheticMini) { mutableIntStateOf(0) }
    var submissionSectionAccuracyJson by rememberSaveable(examId, syntheticMini) { mutableStateOf("{}") }
    var submissionAvgSecondsJson by rememberSaveable(examId, syntheticMini) { mutableStateOf("{}") }

    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var questions by remember { mutableStateOf<List<QuestionEntity>>(emptyList()) }
    var passagesById by remember { mutableStateOf<Map<String, ReadingPassageEntity>>(emptyMap()) }

    var showPauseDialog by remember { mutableStateOf(false) }
    var showSubmitDialog by remember { mutableStateOf(false) }
    var showNavigatorSheet by remember { mutableStateOf(false) }

    val answersMap = remember(answersRaw) { decodeMockIntMap(answersRaw) }
    val flaggedSet = remember(flaggedRaw) { decodeMockIntSet(flaggedRaw) }
    val elapsedMap = remember(elapsedByIndexRaw) { decodeMockIntMap(elapsedByIndexRaw) }
    val examPhase = remember(examPhaseName) {
        ExamPhase.entries.firstOrNull { it.name == examPhaseName } ?: ExamPhase.VACT
    }

    // Load exam questions and linked reading passages (preserving synthetic mock selection on recreate).
    LaunchedEffect(examId, syntheticMini, durationOverrideMinutes) {
        isLoading = true
        loadError = null
        try {
            val allPassages = container.studyRepository.observeReadingPassages().first()
            passagesById = allPassages.associateBy { it.id }

            if (syntheticMini) {
                val restoredIds = decodeMockStringList(savedQuestionIdsRaw)
                if (restoredIds.isNotEmpty()) {
                    val fetched = container.studyRepository.getQuestionsByIds(restoredIds).associateBy { it.id }
                    val ordered = restoredIds.mapNotNull { fetched[it] }
                    questions = ordered
                    if (ordered.isEmpty()) {
                        loadError = "Không tải lại được danh sách câu hỏi Mini-Mock."
                    }
                } else {
                    val synthetic = container.studyRepository.buildSyntheticMiniMock(count = 15)
                    val fetched = container.studyRepository.getQuestionsByIds(synthetic.questionIds)
                        .associateBy { it.id }
                    val ordered = synthetic.questionIds.mapNotNull { fetched[it] }
                    if (ordered.isEmpty()) {
                        loadError = "Kho câu hỏi hiện đang trống. Hãy nhập gói nội dung tại mục Kho & AI trước khi tạo Mini-Mock."
                    } else {
                        effectiveExamId = synthetic.id
                        examTitle = synthetic.title
                        examPhaseName = synthetic.phase.name
                        savedQuestionIdsRaw = encodeMockStringList(ordered.map { it.id })
                        val durationSec = synthetic.durationMinutes * 60
                        totalDurationSeconds = durationSec
                        if (!timerInitialized) {
                            remainingSeconds = durationSec
                            timerInitialized = true
                        }
                        questions = ordered
                    }
                }
            } else {
                val targetId = examId.orEmpty()
                val detail = container.studyRepository.getMockExamDetail(targetId)
                if (detail == null) {
                    loadError = "Không tìm thấy đề thi '$targetId'."
                } else if (detail.questions.isEmpty()) {
                    loadError = "Đề thi '${detail.exam.title}' chưa có câu hỏi nào."
                } else {
                    val chosenMinutes = if (
                        durationOverrideMinutes != null &&
                        durationOverrideMinutes > 0 &&
                        isVactSelectableDuration(detail.exam)
                    ) {
                        durationOverrideMinutes
                    } else {
                        detail.exam.durationMinutes
                    }
                    val durationSec = chosenMinutes * 60

                    effectiveExamId = detail.exam.id
                    examTitle = detail.exam.title
                    examPhaseName = detail.exam.phase
                    savedQuestionIdsRaw = encodeMockStringList(detail.questions.map { it.id })
                    totalDurationSeconds = durationSec
                    if (!timerInitialized) {
                        remainingSeconds = durationSec
                        timerInitialized = true
                    }
                    questions = detail.questions
                }
            }
            if (questions.isNotEmpty()) {
                currentIndex = currentIndex.coerceIn(0, questions.lastIndex)
            }
        } catch (e: Exception) {
            loadError = "Không thể tải đề thi: ${e.message ?: "lỗi không xác định"}"
        } finally {
            isLoading = false
        }
    }

    val performSubmit: (Boolean) -> Unit = { triggeredByTimeout ->
        if (!isSubmitted && !isSubmitting && questions.isNotEmpty()) {
            isSubmitting = true
            submitError = null
            showSubmitDialog = false
            showPauseDialog = false
            showNavigatorSheet = false
            scope.launch {
                try {
                    val (responses, selectedById) = buildMockResponses(
                        questions = questions,
                        answersByIndex = answersMap,
                        elapsedByIndex = elapsedMap
                    )
                    val usedSeconds = (totalDurationSeconds - remainingSeconds).coerceAtLeast(0)
                    val result = container.studyRepository.submitMockAttempt(
                        examId = effectiveExamId.ifBlank { "mock_exam" },
                        phase = examPhase,
                        responses = responses,
                        selectedIndicesByQuestionId = selectedById,
                        durationSeconds = usedSeconds,
                        autoLogStudyMinutes = !container.pomodoroController.isFocusActive()
                    )
                    submissionRawCorrect = result.report.rawCorrect
                    submissionTotalQuestions = result.report.totalQuestions
                    submissionScaledScore = result.report.scaledScore
                    submissionMaxScaledScore = result.report.maxScaledScore
                    submissionDurationSeconds = result.attempt.durationSeconds
                    submissionLoggedErrorsCount = result.loggedErrorsCount
                    submissionSectionAccuracyJson = PackValidator.json.encodeToString(
                        result.report.sectionAccuracy.mapKeys { it.key.name }
                    )
                    submissionAvgSecondsJson = PackValidator.json.encodeToString(
                        result.report.avgSecondsByType.mapKeys { it.key.name }
                    )
                    autoSubmitted = triggeredByTimeout
                    isSubmitted = true
                    isReviewMode = false
                    currentIndex = 0
                } catch (e: Exception) {
                    submitError = "Lỗi khi lưu kết quả bài thi: ${e.message ?: "vui lòng thử lại"}"
                } finally {
                    isSubmitting = false
                }
            }
        }
    }

    val latestSubmit by rememberUpdatedState(performSubmit)
    val latestCurrentIndex by rememberUpdatedState(currentIndex)
    val latestRemaining by rememberUpdatedState(remainingSeconds)
    val latestElapsedRaw by rememberUpdatedState(elapsedByIndexRaw)
    val latestSubmitError by rememberUpdatedState(submitError)
    val latestAutoSubmitAttempted by rememberUpdatedState(autoSubmitAttempted)

    // Live countdown & per-question elapsed timer (pauses strictly when Pause dialog is open or app stopped).
    LaunchedEffect(
        isLoading,
        loadError,
        questions.isEmpty(),
        isSubmitted,
        showPauseDialog,
        isSubmitting,
        timerInitialized,
        autoSubmitAttempted,
        submitError
    ) {
        if (
            isLoading ||
            loadError != null ||
            questions.isEmpty() ||
            isSubmitted ||
            showPauseDialog ||
            isSubmitting ||
            !timerInitialized ||
            (autoSubmitAttempted && remainingSeconds <= 0) ||
            (remainingSeconds <= 0 && submitError != null)
        ) {
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (!isSubmitted && !showPauseDialog && !isSubmitting) {
                if (latestRemaining <= 0) {
                    if (!latestAutoSubmitAttempted && latestSubmitError == null) {
                        autoSubmitAttempted = true
                        latestSubmit(true)
                    }
                    break
                }
                delay(1000L)
                if (isSubmitted || showPauseDialog || isSubmitting) break

                val idx = latestCurrentIndex
                val updatedElapsed = decodeMockIntMap(latestElapsedRaw).toMutableMap()
                updatedElapsed[idx] = (updatedElapsed[idx] ?: 0) + 1
                elapsedByIndexRaw = encodeMockIntMap(updatedElapsed)

                val nextRemaining = (latestRemaining - 1).coerceAtLeast(0)
                remainingSeconds = nextRemaining
                if (nextRemaining == 0) {
                    if (!latestAutoSubmitAttempted && latestSubmitError == null) {
                        autoSubmitAttempted = true
                        latestSubmit(true)
                    }
                    break
                }
            }
        }
    }

    BackHandler(enabled = !isSubmitted && !isLoading && loadError == null && questions.isNotEmpty()) {
        showPauseDialog = true
    }

    if (showPauseDialog) {
        AlertDialog(
            onDismissRequest = { showPauseDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Pause,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Tạm dừng bài thi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Đồng hồ hiện đang tạm dừng ở ${formatCountdown(remainingSeconds)}.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Đã trả lời ${answersMap.size}/${questions.size} câu • Đã đánh dấu ${flaggedSet.size} câu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showPauseDialog = false }) {
                    Text("Tiếp tục làm bài")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPauseDialog = false
                    onBack()
                }) {
                    Text("Thoát không lưu")
                }
            }
        )
    }

    if (showSubmitDialog) {
        val unansweredCount = (questions.size - answersMap.size).coerceAtLeast(0)
        AlertDialog(
            onDismissRequest = { showSubmitDialog = false },
            title = { Text("Xác nhận nộp bài") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Bạn đã trả lời ${answersMap.size}/${questions.size} câu (còn ${formatCountdown(remainingSeconds)}).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (unansweredCount > 0) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = ext.warningContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Còn $unansweredCount câu chưa chọn đáp án. Câu bỏ trống sẽ được tính sai và đưa vào Sổ lỗi 1–3–7.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.onWarningContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    if (flaggedSet.isNotEmpty()) {
                        Text(
                            text = "Bạn đang đánh dấu ${flaggedSet.size} câu để kiểm tra lại.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { performSubmit(false) },
                    enabled = !isSubmitting
                ) {
                    Text("Nộp bài ngay")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitDialog = false }) {
                    Text("Kiểm tra lại")
                }
            }
        )
    }

    if (showNavigatorSheet && questions.isNotEmpty() && !isSubmitted) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showNavigatorSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            MockNavigatorSheetContent(
                totalQuestions = questions.size,
                currentIndex = currentIndex,
                answersMap = answersMap,
                flaggedSet = flaggedSet,
                onJumpTo = { idx ->
                    currentIndex = idx
                    showNavigatorSheet = false
                },
                onRequestSubmit = {
                    showNavigatorSheet = false
                    showSubmitDialog = true
                }
            )
        }
    }

    val timerBadgeBg = when {
        remainingSeconds <= 60 -> ext.error
        remainingSeconds <= 300 -> ext.warning
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val timerBadgeInk = when {
        remainingSeconds <= 60 -> contentColorForBackground(ext.error)
        remainingSeconds <= 300 -> contentColorForBackground(ext.warning)
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = examTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (questions.isNotEmpty() && !isSubmitted) {
                            Text(
                                text = "Câu ${currentIndex + 1}/${questions.size} • Đã làm ${answersMap.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (isSubmitted) {
                            Text(
                                text = if (isReviewMode) "Xem lại bài làm" else "Báo cáo điểm số",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (!isSubmitted && !isLoading && loadError == null && questions.isNotEmpty()) {
                                showPauseDialog = true
                            } else {
                                onBack()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Quay lại"
                        )
                    }
                },
                actions = {
                    if (!isLoading && loadError == null && questions.isNotEmpty() && !isSubmitted) {
                        val isFlagged = currentIndex in flaggedSet
                        IconButton(
                            onClick = {
                                val nextFlags = flaggedSet.toMutableSet()
                                if (!nextFlags.add(currentIndex)) {
                                    nextFlags.remove(currentIndex)
                                }
                                flaggedRaw = encodeMockIntSet(nextFlags)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Flag,
                                contentDescription = if (isFlagged) "Bỏ đánh dấu" else "Đánh dấu câu này",
                                tint = if (isFlagged) ext.warning else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = timerBadgeBg,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clickable { showPauseDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = "Thời gian còn lại",
                                    tint = timerBadgeInk,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = formatCountdown(remainingSeconds),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = timerBadgeInk
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            if (!isLoading && loadError == null && questions.isNotEmpty() && !isSubmitted) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { currentIndex = (currentIndex - 1).coerceAtLeast(0) },
                            enabled = currentIndex > 0,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Câu trước",
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        OutlinedButton(
                            onClick = { showNavigatorSheet = true },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GridView,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Bảng ${answersMap.size}/${questions.size}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val isLast = currentIndex == questions.lastIndex
                        val actionBg = MaterialTheme.colorScheme.primary
                        val actionInk = contentColorForBackground(actionBg)
                        Button(
                            onClick = {
                                if (isLast) {
                                    showSubmitDialog = true
                                } else {
                                    currentIndex = (currentIndex + 1).coerceAtMost(questions.lastIndex)
                                }
                            },
                            enabled = !isSubmitting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = actionBg,
                                contentColor = actionInk
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            if (isLast) {
                                Text("Nộp bài")
                            } else {
                                Text("Tiếp")
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            } else if (isSubmitted && isReviewMode && questions.isNotEmpty()) {
                val filteredIndices = remember(questions, answersMap, reviewFilterWrongOnly) {
                    questions.indices.filter { idx ->
                        if (!reviewFilterWrongOnly) true
                        else answersMap[idx] != questions[idx].correctIndex
                    }
                }
                val posInFilter = filteredIndices.indexOf(currentIndex).coerceAtLeast(0)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (posInFilter > 0) {
                                    currentIndex = filteredIndices[posInFilter - 1]
                                }
                            },
                            enabled = posInFilter > 0 && filteredIndices.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Câu trước",
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Button(
                            onClick = { isReviewMode = false },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Assessment,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Bảng điểm")
                        }

                        OutlinedButton(
                            onClick = {
                                if (posInFilter < filteredIndices.lastIndex) {
                                    currentIndex = filteredIndices[posInFilter + 1]
                                }
                            },
                            enabled = posInFilter < filteredIndices.lastIndex && filteredIndices.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                contentDescription = "Câu tiếp",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Đang chuẩn bị phòng thi...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            loadError != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = ext.error,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = loadError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                                Text("Quay lại danh sách đề")
                            }
                        }
                    }
                }
            }

            isSubmitted && !isReviewMode -> {
                val sectionAccuracy = remember(submissionSectionAccuracyJson) {
                    parseSectionAccuracyJson(submissionSectionAccuracyJson)
                }
                val avgSeconds = remember(submissionAvgSecondsJson) {
                    parseAvgSecondsJson(submissionAvgSecondsJson)
                }
                MockScoreReportView(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    examTitle = examTitle,
                    phase = examPhase,
                    autoSubmitted = autoSubmitted,
                    rawCorrect = submissionRawCorrect,
                    totalQuestions = submissionTotalQuestions,
                    scaledScore = submissionScaledScore,
                    maxScaledScore = submissionMaxScaledScore,
                    durationSeconds = submissionDurationSeconds,
                    loggedErrorsCount = submissionLoggedErrorsCount,
                    sectionAccuracy = sectionAccuracy,
                    avgSecondsByType = avgSeconds,
                    onEnterReview = {
                        reviewFilterWrongOnly = false
                        currentIndex = 0
                        isReviewMode = true
                    },
                    onBackToHub = onBack
                )
            }

            isSubmitted && isReviewMode -> {
                val wrongCount = remember(questions, answersMap) {
                    questions.indices.count { idx -> answersMap[idx] != questions[idx].correctIndex }
                }
                val filteredIndices = remember(questions, answersMap, reviewFilterWrongOnly) {
                    questions.indices.filter { idx ->
                        if (!reviewFilterWrongOnly) true
                        else answersMap[idx] != questions[idx].correctIndex
                    }
                }
                val safeIndex = if (filteredIndices.isNotEmpty() && currentIndex in filteredIndices) {
                    currentIndex
                } else {
                    filteredIndices.firstOrNull() ?: 0
                }
                LaunchedEffect(safeIndex) {
                    if (currentIndex != safeIndex) currentIndex = safeIndex
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !reviewFilterWrongOnly,
                            onClick = { reviewFilterWrongOnly = false },
                            label = { Text("Tất cả (${questions.size})") }
                        )
                        FilterChip(
                            selected = reviewFilterWrongOnly,
                            onClick = { reviewFilterWrongOnly = true },
                            label = { Text("Câu sai ($wrongCount)") }
                        )
                    }

                    if (filteredIndices.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredIndices) { qIdx ->
                                val isRight = answersMap[qIdx] == questions[qIdx].correctIndex
                                val isSelectedChip = qIdx == safeIndex
                                val bg = when {
                                    isSelectedChip -> MaterialTheme.colorScheme.primary
                                    isRight -> ext.correctContainer
                                    else -> ext.errorContainer
                                }
                                val fg = when {
                                    isSelectedChip -> contentColorForBackground(bg)
                                    isRight -> ext.onCorrectContainer
                                    else -> ext.onErrorContainer
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = bg,
                                    border = if (qIdx in flaggedSet) BorderStroke(1.5.dp, ext.warning) else null,
                                    modifier = Modifier.clickable { currentIndex = qIdx }
                                ) {
                                    Text(
                                        text = "${qIdx + 1}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = fg,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        val q = questions[safeIndex]
                        val linkedPassage = q.passageId?.let { passagesById[it] }
                        val evidenceText = remember(linkedPassage, q.evidenceSentenceIdx) {
                            resolveEvidenceSentenceText(linkedPassage, q.evidenceSentenceIdx)
                        }
                        val elapsedSec = elapsedMap[safeIndex] ?: 0
                        val wasCorrect = answersMap[safeIndex] == q.correctIndex
                        val selectedIdx = answersMap[safeIndex]

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (selectedIdx == null) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = ext.warningContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Bạn đã bỏ trống câu này khi nộp bài.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.onWarningContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            QuestionCardView(
                                question = q,
                                selectedIndex = selectedIdx,
                                isSubmitted = true,
                                onSelectOption = {},
                                linkedPassage = linkedPassage,
                                questionNumber = safeIndex + 1,
                                totalQuestions = questions.size,
                                showExplanations = true,
                                showSavedToErrorBadge = !wasCorrect,
                                extraFooterContent = {
                                    if (evidenceText != null && q.evidenceSentenceIdx != null) {
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            border = BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "Dẫn chứng trong bài (Câu #${q.evidenceSentenceIdx + 1})",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                                Text(
                                                    text = "\"$evidenceText\"",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Thời gian làm câu: ${elapsedSec} giây",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (safeIndex in flaggedSet) {
                                            Text(
                                                text = "Đã đánh dấu khi thi",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ext.warning
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Không có câu sai nào để xem lại — làm tốt lắm!",
                                style = MaterialTheme.typography.bodyLarge,
                                color = ext.correct
                            )
                        }
                    }
                }
            }

            else -> {
                // Active timed mock runner
                val safeIndex = currentIndex.coerceIn(0, questions.lastIndex)
                val q = questions[safeIndex]
                val linkedPassage = q.passageId?.let { passagesById[it] }
                val progress = if (questions.isNotEmpty()) {
                    answersMap.size.toFloat() / questions.size.toFloat()
                } else {
                    0f
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    if (submitError != null) {
                        Surface(
                            color = ext.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = submitError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { performSubmit(autoSubmitAttempted || remainingSeconds <= 0) },
                                    enabled = !isSubmitting
                                ) {
                                    Text(
                                        text = "Thử nộp lại",
                                        color = ext.onErrorContainer
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuestionCardView(
                            question = q,
                            selectedIndex = answersMap[safeIndex],
                            isSubmitted = false,
                            onSelectOption = { chosenIdx ->
                                val nextAnswers = answersMap.toMutableMap()
                                nextAnswers[safeIndex] = chosenIdx
                                answersRaw = encodeMockIntMap(nextAnswers)
                            },
                            linkedPassage = linkedPassage,
                            questionNumber = safeIndex + 1,
                            totalQuestions = questions.size,
                            showExplanations = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MockNavigatorSheetContent(
    totalQuestions: Int,
    currentIndex: Int,
    answersMap: Map<Int, Int>,
    flaggedSet: Set<Int>,
    onJumpTo: (Int) -> Unit,
    onRequestSubmit: () -> Unit
) {
    val ext = MaterialTheme.extendedColors
    val answeredCount = answersMap.size
    val unansweredCount = (totalQuestions - answeredCount).coerceAtLeast(0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Bảng câu hỏi ($answeredCount/$totalQuestions đã trả lời)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = MaterialTheme.colorScheme.primary, label = "Đã làm ($answeredCount)")
            LegendDot(color = MaterialTheme.colorScheme.surfaceVariant, label = "Trống ($unansweredCount)")
            LegendDot(color = ext.warning, label = "Đánh dấu (${flaggedSet.size})")
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 52.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(List(totalQuestions) { it }) { idx, _ ->
                val isAnswered = idx in answersMap
                val isFlagged = idx in flaggedSet
                val isCurrent = idx == currentIndex
                val bg = when {
                    isFlagged && !isAnswered -> ext.warningContainer
                    isAnswered -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val fg = when {
                    isFlagged && !isAnswered -> ext.onWarningContainer
                    isAnswered -> contentColorForBackground(MaterialTheme.colorScheme.primary)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bg,
                    border = when {
                        isCurrent -> BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)
                        isFlagged -> BorderStroke(2.dp, ext.warning)
                        else -> null
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { onJumpTo(idx) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = fg
                        )
                        if (isFlagged) {
                            Icon(
                                imageVector = Icons.Outlined.Flag,
                                contentDescription = null,
                                tint = if (isAnswered) fg else ext.warning,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(11.dp)
                            )
                        }
                    }
                }
            }
        }

        val submitBg = MaterialTheme.colorScheme.primary
        Button(
            onClick = onRequestSubmit,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = submitBg,
                contentColor = contentColorForBackground(submitBg)
            )
        ) {
            Text("Nộp bài ngay")
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(10.dp),
            shape = RoundedCornerShape(3.dp),
            color = color
        ) {}
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MockScoreReportView(
    examTitle: String,
    phase: ExamPhase,
    autoSubmitted: Boolean,
    rawCorrect: Int,
    totalQuestions: Int,
    scaledScore: Double,
    maxScaledScore: Double,
    durationSeconds: Int,
    loggedErrorsCount: Int,
    sectionAccuracy: Map<QuestionType, Pair<Int, Int>>,
    avgSecondsByType: Map<QuestionType, Int>,
    onEnterReview: () -> Unit,
    onBackToHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.extendedColors
    val rawLabel = if (phase == ExamPhase.VACT && totalQuestions == 30) {
        "$rawCorrect/30"
    } else {
        "$rawCorrect/$totalQuestions"
    }
    val percent = if (totalQuestions > 0) (rawCorrect * 100) / totalQuestions else 0

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (autoSubmitted) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = ext.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Đã hết giờ làm bài — hệ thống tự động thu và chấm bài tại 00:00.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.onWarningContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Hero score summary card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = examTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = formatScaledScore(scaledScore, maxScaledScore),
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Điểm thô: $rawLabel ($percent%)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Thời gian: ${formatCountdown(durationSeconds)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Error Notebook sync banner
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = if (loggedErrorsCount > 0) ext.errorContainer else ext.correctContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (loggedErrorsCount > 0) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = if (loggedErrorsCount > 0) ext.onErrorContainer else ext.onCorrectContainer
                )
                Text(
                    text = if (loggedErrorsCount > 0) {
                        "Đã tự động đẩy $loggedErrorsCount câu sai vào Sổ lỗi 1–3–7 để ôn lại."
                    } else {
                        "Tuyệt vời! Bạn không mắc câu sai nào trong lượt thi này."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (loggedErrorsCount > 0) ext.onErrorContainer else ext.onCorrectContainer
                )
            }
        }

        // Section breakdown
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Phân tích theo dạng câu & tốc độ",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (sectionAccuracy.isEmpty()) {
                    Text(
                        text = "Chưa có dữ liệu chi tiết dạng câu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    sectionAccuracy.forEach { (type, pair) ->
                        val ratio = if (pair.second > 0) pair.first.toFloat() / pair.second.toFloat() else 0f
                        val avgSec = avgSecondsByType[type] ?: 0
                        val barColor = when {
                            ratio >= 0.80f -> ext.correct
                            ratio >= 0.55f -> ext.warning
                            else -> ext.error
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = mockQuestionTypeLabel(type),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${pair.first}/${pair.second} (${(ratio * 100).toInt()}%) • ${avgSec}s/câu",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            }
        }

        val primaryBg = MaterialTheme.colorScheme.primary
        Button(
            onClick = onEnterReview,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = primaryBg,
                contentColor = contentColorForBackground(primaryBg)
            )
        ) {
            Text("Xem lại bài làm & dẫn chứng")
        }

        OutlinedButton(
            onClick = onBackToHub,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Quay về danh sách đề")
        }
    }
}
