package com.lexivact.app.ui.home

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.AvTimer
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lexivact.app.data.local.GrammarModuleEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.data.repository.DashboardState
import com.lexivact.app.data.repository.StudyRepository
import com.lexivact.app.domain.analytics.StudyAnalyticsEngine
import com.lexivact.app.domain.diagnostic.MasteryTier
import com.lexivact.app.domain.diagnostic.ReadingStartTier
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.ui.theme.extendedColors
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val ShortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

private data class SparklinePoint(
    val label: String,
    val scoreOutOf30: Int
)

internal fun formatEpochDayShort(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(ShortDateFormatter)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeDashboardScreen(
    repository: StudyRepository,
    onToggleDarkMode: (Boolean) -> Unit,
    onOpenVocabTyping: () -> Unit,
    onOpenRoadmap: () -> Unit,
    onOpenGrammarLesson: (moduleId: String) -> Unit,
    onOpenReadingStudio: (passageId: String) -> Unit,
    onOpenErrorNotebook: () -> Unit,
    onOpenMocks: () -> Unit,
    onOpenAnalytics: () -> Unit = {},
    onOpenPomodoro: () -> Unit = {},
    onOpenDiagnosticRetake: () -> Unit = {},
    onOpenCustomMixer: () -> Unit = {},
    onOpenBackupTab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val dashboardFlow = remember(repository) { repository.observeDashboard() }
    val grammarModulesFlow = remember(repository) { repository.observeGrammarModules() }
    val readingPassagesFlow = remember(repository) { repository.observeStandaloneReadingPassages() }
    val snapshotsFlow = remember(repository) { repository.observeDiagnosticSnapshots() }
    val dailyLogsFlow = remember(repository) { repository.observeAllDailyLogs() }
    val dashboard by dashboardFlow.collectAsState(initial = null)
    val grammarModules by grammarModulesFlow.collectAsState(initial = emptyList())
    val readingPassages by readingPassagesFlow.collectAsState(initial = emptyList())
    val snapshots by snapshotsFlow.collectAsState(initial = emptyList())
    val dailyLogs by dailyLogsFlow.collectAsState(initial = emptyList())

    var showPhaseMenu by remember { mutableStateOf(false) }
    var editingVactDate by remember { mutableStateOf(false) }
    var editingThptDate by remember { mutableStateOf(false) }

    val state = dashboard
    if (state == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Đang tải bảng điều khiển...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val currentPhase = if (state.profile.currentPhase == ExamPhase.THPTQG.name) {
        ExamPhase.THPTQG
    } else {
        ExamPhase.VACT
    }

    val priorityGrammar = remember(grammarModules) { pickPriorityGrammarModule(grammarModules) }
    val nextReading = remember(readingPassages, currentPhase, state.profile.readingStartTier) {
        pickNextReadingPassage(readingPassages, currentPhase, state.profile.readingStartTier)
    }
    val sparklinePoints = remember(state) { buildSparklinePoints(state) }
    val retakePrompt = remember(state.profile, snapshots, dailyLogs, state.todayEpochDay) {
        StudyAnalyticsEngine.evaluateRetakePrompt(
            onboardingCompleted = state.profile.onboardingCompleted,
            snapshots = snapshots,
            logs = dailyLogs,
            profileUpdatedAtEpochMs = state.profile.updatedAtEpochMs,
            todayEpochDay = state.todayEpochDay
        )
    }

    if (editingVactDate) {
        ExamDateEditorDialog(
            title = "Cập nhật ngày thi V-ACT Đợt 1",
            initialEpochDay = state.profile.vactExamEpochDay ?: (state.todayEpochDay + 90L),
            todayEpochDay = state.todayEpochDay,
            onDismiss = { editingVactDate = false },
            onSave = { pickedDay ->
                editingVactDate = false
                scope.launch {
                    repository.updateProfile { it.copy(vactExamEpochDay = pickedDay) }
                }
            }
        )
    }

    if (editingThptDate) {
        ExamDateEditorDialog(
            title = "Cập nhật ngày thi THPTQG",
            initialEpochDay = state.profile.thptExamEpochDay ?: (state.todayEpochDay + 180L),
            todayEpochDay = state.todayEpochDay,
            onDismiss = { editingThptDate = false },
            onSave = { pickedDay ->
                editingThptDate = false
                scope.launch {
                    repository.updateProfile { it.copy(thptExamEpochDay = pickedDay) }
                }
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "LexiVACT",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                actions = {
                    Box {
                        Surface(
                            onClick = { showPhaseMenu = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (currentPhase == ExamPhase.VACT) "Pha 1: V-ACT" else "Pha 2: THPTQG",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ArrowDropDown,
                                    contentDescription = "Chọn giai đoạn",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showPhaseMenu,
                            onDismissRequest = { showPhaseMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Pha 1: V-ACT (25+/30)") },
                                onClick = {
                                    showPhaseMenu = false
                                    scope.launch {
                                        repository.updateProfile { it.copy(currentPhase = ExamPhase.VACT.name) }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Pha 2: THPTQG (QĐ 764)") },
                                onClick = {
                                    showPhaseMenu = false
                                    scope.launch {
                                        repository.updateProfile { it.copy(currentPhase = ExamPhase.THPTQG.name) }
                                    }
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(onClick = onOpenPomodoro) {
                        Icon(
                            imageVector = Icons.Outlined.AvTimer,
                            contentDescription = "Đồng hồ Pomodoro",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    IconButton(onClick = onOpenAnalytics) {
                        Icon(
                            imageVector = Icons.Outlined.BarChart,
                            contentDescription = "Thống kê & Heatmap",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    IconButton(onClick = { onToggleDarkMode(!state.profile.darkMode) }) {
                        Icon(
                            imageVector = if (state.profile.darkMode) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = if (state.profile.darkMode) "Chế độ sáng" else "Chế độ tối",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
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
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CountdownChip(
                        label = "V-ACT Đợt 1",
                        daysRemaining = state.daysUntilVact,
                        dateLabel = state.profile.vactExamEpochDay?.let(::formatEpochDayShort),
                        onClick = { editingVactDate = true },
                        modifier = Modifier.weight(1f)
                    )
                    CountdownChip(
                        label = "THPTQG",
                        daysRemaining = state.daysUntilThpt,
                        dateLabel = state.profile.thptExamEpochDay?.let(::formatEpochDayShort),
                        onClick = { editingThptDate = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                PredictedScoreCard(
                    streakDays = state.profile.currentStreak,
                    longestStreak = state.profile.longestStreak,
                    predictedOutOf30 = state.predictedVactScore,
                    points = sparklinePoints,
                    currentPhase = currentPhase,
                    onClickMocks = onOpenMocks,
                    onClickAnalytics = onOpenAnalytics
                )
            }

            if (retakePrompt.shouldSuggest) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${retakePrompt.milestoneLabel} — Đã qua ${retakePrompt.daysSinceLastDiagnostic} ngày",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Làm lại bài Chẩn đoán 28 câu để đo tiến bộ từ GAP/RUSTY → SOLID.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = onOpenDiagnosticRetake) {
                                Text("Thi lại")
                            }
                        }
                    }
                }
            }

            if (state.showWeeklyBackupReminder) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.extendedColors.warningContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (state.daysSinceLastBackup != null) {
                                    "Nhắc sao lưu định kỳ — Đã ${state.daysSinceLastBackup} ngày chưa xuất bản sao lưu"
                                } else {
                                    "Nhắc sao lưu định kỳ — Bạn chưa từng xuất bản sao lưu tiến độ"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.extendedColors.onWarningContainer
                            )
                            Text(
                                text = "Xuất tệp FullBackupV1 JSON ra Download để bảo vệ toàn bộ lịch SRS và Sổ lỗi nếu đổi máy hoặc gỡ nhầm app.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.extendedColors.onWarningContainer
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(onClick = onOpenBackupTab) {
                                    Text("Sao lưu ngay")
                                }
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            repository.dismissBackupReminderForDays(7)
                                        }
                                    }
                                ) {
                                    Text("Nhắc sau 7 ngày")
                                }
                            }
                        }
                    }
                }
            }

            item {
                DailyChecklistHeader(
                    completedBlocks = state.checklist.completedBlocks,
                    studyMinutes = state.checklist.studyMinutes,
                    targetMinutes = state.profile.dailyStudyMinutesTarget,
                    onOpenPomodoro = onOpenPomodoro
                )
            }

            item {
                ChecklistBlockCard(
                    blockNumber = 1,
                    title = "Từ vựng gõ sâu SRS",
                    subtitle = "${state.checklist.vocabTypedCount}/${state.profile.dailyNewVocabTarget} mới • ${state.dueVocabCount} thẻ đến hạn • ~25p",
                    done = state.checklist.vocabBlockDone,
                    icon = Icons.Outlined.Keyboard,
                    primaryActionLabel = if (state.checklist.vocabBlockDone) "Ôn thêm" else "Học ngay",
                    onPrimaryClick = onOpenVocabTyping
                )
            }

            item {
                val grammarSubtitle = if (priorityGrammar != null) {
                    "${priorityGrammar.title} • ${tierShortLabel(priorityGrammar.masteryTier)} • ~25p"
                } else {
                    "${state.masteredGrammarCount}/${state.totalGrammarCount} chuyên đề thành thạo • ~25p"
                }
                ChecklistBlockCard(
                    blockNumber = 2,
                    title = "Ngữ pháp: 5 phút + luyện câu",
                    subtitle = grammarSubtitle,
                    done = state.checklist.grammarBlockDone,
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    primaryActionLabel = if (priorityGrammar != null) "Bắt đầu" else "Mở lộ trình",
                    onPrimaryClick = {
                        if (priorityGrammar != null) {
                            onOpenGrammarLesson(priorityGrammar.id)
                        } else {
                            onOpenRoadmap()
                        }
                    },
                    secondaryActionLabel = if (priorityGrammar != null) "Lộ trình" else null,
                    onSecondaryClick = if (priorityGrammar != null) onOpenRoadmap else null
                )
            }

            item {
                val readingSubtitle = if (nextReading != null) {
                    "${nextReading.title} (${nextReading.cefrLevel}) • ${state.dueErrorCount} lỗi đến hạn • ~30p"
                } else {
                    "Đã hoàn tất ${state.completedReadingCount}/${state.totalReadingCount} bài • ${state.dueErrorCount} lỗi đến hạn"
                }
                ChecklistBlockCard(
                    blockNumber = 3,
                    title = "Đọc hiểu & Sổ lỗi 1–3–7",
                    subtitle = readingSubtitle,
                    done = state.checklist.readingBlockDone,
                    icon = Icons.Outlined.AutoStories,
                    primaryActionLabel = if (nextReading != null) "Đọc bài" else "Sổ lỗi",
                    onPrimaryClick = {
                        if (nextReading != null) {
                            onOpenReadingStudio(nextReading.id)
                        } else {
                            onOpenErrorNotebook()
                        }
                    },
                    secondaryActionLabel = if (nextReading != null) "Sổ lỗi (${state.dueErrorCount})" else null,
                    onSecondaryClick = if (nextReading != null) onOpenErrorNotebook else null
                )
            }

            item {
                Card(
                    onClick = onOpenCustomMixer,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Luyện trộn theo dạng câu hỏi (Custom Mixer)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Bấm nhanh 10 câu Error ID, Closest Meaning hoặc trộn nhiều dạng V-ACT & THPTQG.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = onOpenCustomMixer) {
                            Text("Mở")
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MiniStatTile(
                        label = "Từ đã nhớ",
                        value = "${state.masteredVocabCount}/${state.totalVocabCount}",
                        onClick = onOpenVocabTyping,
                        modifier = Modifier.weight(1f)
                    )
                    MiniStatTile(
                        label = "Ngữ pháp",
                        value = "${state.masteredGrammarCount}/${state.totalGrammarCount}",
                        onClick = onOpenRoadmap,
                        modifier = Modifier.weight(1f)
                    )
                    MiniStatTile(
                        label = "Sổ lỗi mở",
                        value = "${state.activeErrorCount}",
                        onClick = onOpenErrorNotebook,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CountdownChip(
    label: String,
    daysRemaining: Long?,
    dateLabel: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.CalendarMonth,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = daysRemaining?.let { "$it ngày" } ?: "Chưa đặt",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                if (dateLabel != null) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PredictedScoreCard(
    streakDays: Int,
    longestStreak: Int,
    predictedOutOf30: Int,
    points: List<SparklinePoint>,
    currentPhase: ExamPhase,
    onClickMocks: () -> Unit,
    onClickAnalytics: () -> Unit
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val targetLineColor = MaterialTheme.extendedColors.correct
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val dotBgColor = MaterialTheme.colorScheme.surface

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.extendedColors.warningContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.extendedColors.warning,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Chuỗi: $streakDays ngày",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.extendedColors.onWarningContainer
                        )
                    }
                }

                Surface(
                    onClick = onClickMocks,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TrackChanges,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Dự đoán: $predictedOutOf30/30",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (currentPhase == ExamPhase.VACT) {
                        "Biểu đồ xu hướng V-ACT (mốc 25+/30)"
                    } else {
                        "Nền V-ACT tham chiếu (Pha 2 THPTQG đang bật)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Kỷ lục: $longestStreak",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            ScoreSparklineCanvas(
                points = points,
                lineColor = lineColor,
                targetLineColor = targetLineColor,
                gridColor = gridColor,
                dotCenterColor = dotBgColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val displayPoints = if (points.size <= 5) {
                    points
                } else {
                    listOf(points.first(), points[points.size / 2], points.last())
                }
                displayPoints.forEach { pt ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${pt.scoreOutOf30}/30",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = pt.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            TextButton(
                onClick = onClickAnalytics,
                modifier = Modifier.align(Alignment.End)
            ) {
                Icon(
                    imageVector = Icons.Outlined.BarChart,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Xem thống kê & Heatmap 90 ngày →")
            }
        }
    }
}

@Composable
private fun ScoreSparklineCanvas(
    points: List<SparklinePoint>,
    lineColor: Color,
    targetLineColor: Color,
    gridColor: Color,
    dotCenterColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val padH = 12.dp.toPx()
        val padV = 10.dp.toPx()
        val chartW = (size.width - padH * 2f).coerceAtLeast(1f)
        val chartH = (size.height - padV * 2f).coerceAtLeast(1f)

        fun yForScore(score: Int): Float {
            val fraction = score.coerceIn(0, 30) / 30f
            return padV + (1f - fraction) * chartH
        }

        // Reference baseline grid lines (10, 20, 30)
        listOf(10, 20, 30).forEach { ref ->
            val y = yForScore(ref)
            drawLine(
                color = gridColor.copy(alpha = 0.55f),
                start = Offset(padH, y),
                end = Offset(size.width - padH, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        // Dashed target line at 25/30
        val targetY = yForScore(25)
        drawLine(
            color = targetLineColor.copy(alpha = 0.75f),
            start = Offset(padH, targetY),
            end = Offset(size.width - padH, targetY),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        )

        if (points.isEmpty()) return@Canvas

        val coords = if (points.size == 1) {
            listOf(Offset(padH + chartW / 2f, yForScore(points[0].scoreOutOf30)))
        } else {
            points.mapIndexed { idx, pt ->
                val x = padH + (idx.toFloat() / (points.size - 1).toFloat()) * chartW
                Offset(x, yForScore(pt.scoreOutOf30))
            }
        }

        if (coords.size >= 2) {
            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    lineTo(coords[i].x, coords[i].y)
                }
            }
            val fillPath = Path().apply {
                moveTo(coords.first().x, padV + chartH)
                coords.forEach { lineTo(it.x, it.y) }
                lineTo(coords.last().x, padV + chartH)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.22f), lineColor.copy(alpha = 0.0f)),
                    startY = padV,
                    endY = padV + chartH
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        coords.forEachIndexed { idx, offset ->
            val isLast = idx == coords.lastIndex
            val outerRadius = if (isLast) 5.5.dp.toPx() else 4.dp.toPx()
            drawCircle(color = lineColor, radius = outerRadius, center = offset)
            drawCircle(color = dotCenterColor, radius = outerRadius * 0.45f, center = offset)
        }
    }
}

@Composable
private fun DailyChecklistHeader(
    completedBlocks: Int,
    studyMinutes: Int,
    targetMinutes: Int,
    onOpenPomodoro: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "NHIỆM VỤ HÔM NAY (~75–90 phút)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onOpenPomodoro,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AvTimer,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("${studyMinutes}/${targetMinutes}p • Pomodoro")
            }
        }
        LinearProgressIndicator(
            progress = { completedBlocks / 3f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            color = if (completedBlocks == 3) {
                MaterialTheme.extendedColors.correct
            } else {
                MaterialTheme.colorScheme.primary
            },
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        LinearProgressIndicator(
            progress = {
                (studyMinutes.toFloat() / targetMinutes.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
            color = if (studyMinutes >= targetMinutes) {
                MaterialTheme.extendedColors.correct
            } else {
                MaterialTheme.colorScheme.secondary
            },
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
private fun ChecklistBlockCard(
    blockNumber: Int,
    title: String,
    subtitle: String,
    done: Boolean,
    icon: ImageVector,
    primaryActionLabel: String,
    onPrimaryClick: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null
) {
    val badgeBg = if (done) {
        MaterialTheme.extendedColors.correctContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val badgeFg = if (done) {
        MaterialTheme.extendedColors.correct
    } else {
        MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (done) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Hoàn thành",
                                tint = badgeFg,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Text(
                                text = "$blockNumber",
                                style = MaterialTheme.typography.titleMedium,
                                color = badgeFg
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPrimaryClick,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(primaryActionLabel, style = MaterialTheme.typography.labelLarge)
                }
                if (secondaryActionLabel != null && onSecondaryClick != null) {
                    OutlinedButton(
                        onClick = onSecondaryClick,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(secondaryActionLabel, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStatTile(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun ExamDateEditorDialog(
    title: String,
    initialEpochDay: Long,
    todayEpochDay: Long,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    val context = LocalContext.current
    var selectedEpochDay by remember { mutableLongStateOf(initialEpochDay) }
    val daysFromToday = (selectedEpochDay - todayEpochDay).coerceAtLeast(0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${formatEpochDayShort(selectedEpochDay)} (còn $daysFromToday ngày)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(-7L to "-7n", 7L to "+7n", 30L to "+30n").forEach { (delta, lbl) ->
                        OutlinedButton(
                            onClick = {
                                selectedEpochDay = (selectedEpochDay + delta).coerceAtLeast(todayEpochDay)
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                        ) {
                            Text(lbl, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(90L to "90 ngày", 180L to "180 ngày").forEach { (offset, lbl) ->
                        OutlinedButton(
                            onClick = { selectedEpochDay = todayEpochDay + offset },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                        ) {
                            Text(lbl, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                TextButton(
                    onClick = {
                        val date = LocalDate.ofEpochDay(selectedEpochDay)
                        DatePickerDialog(
                            context,
                            { _, year, monthZeroBased, dayOfMonth ->
                                selectedEpochDay = LocalDate.of(year, monthZeroBased + 1, dayOfMonth).toEpochDay()
                            },
                            date.year,
                            date.monthValue - 1,
                            date.dayOfMonth
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chọn từ lịch hệ thống")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(selectedEpochDay) }) {
                Text("Lưu ngày thi")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

private fun pickPriorityGrammarModule(modules: List<GrammarModuleEntity>): GrammarModuleEntity? {
    if (modules.isEmpty()) return null
    val sorted = modules.sortedBy { it.orderIndex }
    return sorted.firstOrNull { !it.mastered && it.masteryTier == MasteryTier.GAP.name }
        ?: sorted.firstOrNull { !it.mastered && it.masteryTier == MasteryTier.RUSTY.name }
        ?: sorted.firstOrNull { !it.mastered }
        ?: sorted.firstOrNull()
}

internal fun pickNextReadingPassage(
    passages: List<ReadingPassageEntity>,
    phase: ExamPhase,
    readingStartTier: String = ReadingStartTier.STANDARD_VACT_B2.name
): ReadingPassageEntity? {
    if (passages.isEmpty()) return null
    val phasePassages = passages.filter {
        it.phase == phase.name || it.phase == ExamPhase.SHARED.name
    }
    val candidates = if (phasePassages.isNotEmpty()) {
        phasePassages.filter { !it.completed }
    } else {
        passages.filter { !it.completed }
    }
    if (candidates.isEmpty()) return null

    val isWarmup = readingStartTier == ReadingStartTier.WARMUP_B1.name
    fun cefrRank(cefr: String): Int = when (cefr.trim().uppercase(Locale.ROOT)) {
        "B1" -> if (isWarmup) 1 else 4
        "B1+" -> if (isWarmup) 2 else 5
        "B2" -> if (isWarmup) 3 else 1
        "B2+" -> if (isWarmup) 4 else 2
        "C1" -> if (isWarmup) 5 else 3
        else -> 6
    }

    return candidates.minWithOrNull(
        compareBy<ReadingPassageEntity> { cefrRank(it.cefrLevel) }
            .thenBy { it.title }
            .thenBy { it.id }
    )
}

private fun buildSparklinePoints(state: DashboardState): List<SparklinePoint> {
    val points = mutableListOf<SparklinePoint>()
    state.profile.diagnosticBaselineOutOf30?.let { baseline ->
        points += SparklinePoint(label = "Đầu vào", scoreOutOf30 = baseline.coerceIn(0, 30))
    }
    val recentMocks = state.recentAttempts
        .filter { it.phase == ExamPhase.VACT.name && it.totalQuestions > 0 }
        .take(5)
        .reversed()
    recentMocks.forEachIndexed { idx, attempt ->
        val scaledOutOf30 = if (attempt.totalQuestions == 30) {
            attempt.rawCorrect.coerceIn(0, 30)
        } else {
            (attempt.rawCorrect * 30f / attempt.totalQuestions).roundToInt().coerceIn(0, 30)
        }
        points += SparklinePoint(label = "Đề ${idx + 1}", scoreOutOf30 = scaledOutOf30)
    }
    points += SparklinePoint(label = "Hiện tại", scoreOutOf30 = state.predictedVactScore.coerceIn(0, 30))
    return points
}

private fun tierShortLabel(tier: String): String = when (tier) {
    MasteryTier.GAP.name -> "Hổng ưu tiên"
    MasteryTier.SOLID.name -> "Vững"
    else -> "Gỉ nền"
}
