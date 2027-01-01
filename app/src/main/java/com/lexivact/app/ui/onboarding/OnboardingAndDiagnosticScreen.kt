package com.lexivact.app.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lexivact.app.AppContainer
import com.lexivact.app.data.local.GrammarModuleEntity
import com.lexivact.app.data.local.LexiVactDatabase
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.data.repository.DiagnosticRetakeOutcome
import com.lexivact.app.domain.diagnostic.CefrStartBand
import com.lexivact.app.domain.diagnostic.Confidence
import com.lexivact.app.domain.diagnostic.DiagnosticAnswer
import com.lexivact.app.domain.diagnostic.DiagnosticReport
import com.lexivact.app.domain.diagnostic.DiagnosticSection
import com.lexivact.app.domain.diagnostic.MasteryTier
import com.lexivact.app.domain.diagnostic.ReadingStartTier
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.QuestionType
import com.lexivact.app.ui.home.ExamDateEditorDialog
import com.lexivact.app.ui.home.formatEpochDayShort
import com.lexivact.app.ui.theme.extendedColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

private const val DIAGNOSTIC_DIFFICULTY = "DIAGNOSTIC"

private enum class OnboardingStage {
    SETUP,
    DIAGNOSTIC,
    REPORT
}

internal data class DiagnosticItem(
    val question: QuestionEntity,
    val section: DiagnosticSection,
    val options: List<String>,
    val segments: List<String>,
    val passage: ReadingPassageEntity?
)

internal data class DiagnosticBundle(
    val items: List<DiagnosticItem>,
    val modulesById: Map<String, GrammarModuleEntity>
)

/**
 * Loads diagnostic seed questions (`difficulty == "DIAGNOSTIC"`) directly from Room
 * without altering the core repository contract.
 */
internal object DiagnosticDataLoader {
    suspend fun load(database: LexiVactDatabase): DiagnosticBundle = withContext(Dispatchers.IO) {
        val modules = database.grammarModuleDao().getAll().sortedBy { it.orderIndex }
        val modulesById = modules.associateBy { it.id }
        val moduleOrder = modules.associate { it.id to it.orderIndex }
        val passagesById = database.readingPassageDao().getAll().associateBy { it.id }

        val diagnosticQuestions = database.questionDao().getAll()
            .filter { it.difficulty.equals(DIAGNOSTIC_DIFFICULTY, ignoreCase = true) }

        val items = diagnosticQuestions.map { q ->
            val section = classifySection(q)
            DiagnosticItem(
                question = q,
                section = section,
                options = decodeStringList(q.optionsJson),
                segments = decodeStringList(q.segmentsJson),
                passage = q.passageId?.let { passagesById[it] }
            )
        }.sortedWith(
            compareBy<DiagnosticItem> { sectionSortOrder(it.section) }
                .thenBy { moduleOrder[it.question.moduleId] ?: Int.MAX_VALUE }
                .thenBy { it.question.id }
        )

        DiagnosticBundle(items = items, modulesById = modulesById)
    }

    private fun classifySection(question: QuestionEntity): DiagnosticSection {
        val isReadingType = question.type == QuestionType.VACT_READING.name ||
            question.type == QuestionType.THPT_READING.name
        return when {
            !question.passageId.isNullOrBlank() || isReadingType -> DiagnosticSection.READING
            !question.moduleId.isNullOrBlank() -> DiagnosticSection.GRAMMAR
            else -> DiagnosticSection.VOCAB
        }
    }

    private fun sectionSortOrder(section: DiagnosticSection): Int = when (section) {
        DiagnosticSection.GRAMMAR -> 0
        DiagnosticSection.VOCAB -> 1
        DiagnosticSection.READING -> 2
    }

    private fun decodeStringList(rawJson: String): List<String> = try {
        PackValidator.json.decodeFromString<List<String>>(rawJson)
    } catch (_: Exception) {
        emptyList()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingAndDiagnosticScreen(
    container: AppContainer,
    onFinished: (reminderEnabled: Boolean, reminderHour: Int, reminderMinute: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val todayEpochDay = remember { LocalDate.now(ZoneId.systemDefault()).toEpochDay() }

    var stage by remember { mutableStateOf(OnboardingStage.SETUP) }
    var vactEpochDay by remember { mutableLongStateOf(todayEpochDay + 90L) }
    var thptEpochDay by remember { mutableLongStateOf(todayEpochDay + 180L) }
    var reminderEnabled by remember { mutableStateOf(true) }
    var reminderHour by remember { mutableIntStateOf(20) }
    var reminderMinute by remember { mutableIntStateOf(0) }
    var dailyNewVocab by remember { mutableIntStateOf(17) }

    var editingVactDate by remember { mutableStateOf(false) }
    var editingThptDate by remember { mutableStateOf(false) }
    var editingReminderTime by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var noDiagnosticSeedMessage by remember { mutableStateOf<String?>(null) }

    var diagnosticItems by remember { mutableStateOf<List<DiagnosticItem>>(emptyList()) }
    var modulesById by remember { mutableStateOf<Map<String, GrammarModuleEntity>>(emptyMap()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var selectedOptionIndex by remember { mutableIntStateOf(-1) }
    var selectedConfidence by remember { mutableStateOf<Confidence?>(null) }
    var itemStartMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val recordedAnswers = remember { mutableStateListOf<DiagnosticAnswer>() }

    var report by remember { mutableStateOf<DiagnosticReport?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Worker gracefully skips posting if permission is denied.
    }

    LaunchedEffect(Unit) {
        val profile = container.studyRepository.getProfile()
        vactEpochDay = profile.vactExamEpochDay ?: (todayEpochDay + 90L)
        thptEpochDay = profile.thptExamEpochDay ?: (todayEpochDay + 180L)
        reminderEnabled = profile.reminderEnabled || !profile.onboardingCompleted
        reminderHour = profile.reminderHour
        reminderMinute = profile.reminderMinute
        dailyNewVocab = profile.dailyNewVocabTarget.coerceIn(10, 30)
    }

    LaunchedEffect(stage, currentIndex) {
        if (stage == OnboardingStage.DIAGNOSTIC) {
            itemStartMs = SystemClock.elapsedRealtime()
            selectedOptionIndex = -1
            selectedConfidence = null
        }
    }

    suspend fun saveSetupPreferences() {
        container.studyRepository.updateProfile { current ->
            current.copy(
                vactExamEpochDay = vactEpochDay,
                thptExamEpochDay = thptEpochDay,
                dailyNewVocabTarget = dailyNewVocab,
                reminderEnabled = reminderEnabled,
                reminderHour = reminderHour,
                reminderMinute = reminderMinute
            )
        }
    }

    fun skipAndStartStandard() {
        if (isLoading) return
        isLoading = true
        scope.launch {
            try {
                saveSetupPreferences()
                container.studyRepository.completeDiagnosticOnboarding(
                    answers = emptyList(),
                    vactExamEpochDay = vactEpochDay,
                    thptExamEpochDay = thptEpochDay
                )
                onFinished(reminderEnabled, reminderHour, reminderMinute)
            } finally {
                isLoading = false
            }
        }
    }

    fun startDiagnostic() {
        if (isLoading) return
        isLoading = true
        noDiagnosticSeedMessage = null
        scope.launch {
            try {
                saveSetupPreferences()
                val bundle = DiagnosticDataLoader.load(container.database)
                modulesById = bundle.modulesById
                if (bundle.items.isEmpty()) {
                    noDiagnosticSeedMessage =
                        "Chưa có dữ liệu câu hỏi chẩn đoán (DIAGNOSTIC) trong gói học liệu hiện tại. Bạn có thể bỏ qua để bắt đầu ngay lộ trình tiêu chuẩn và làm kiểm tra sau."
                } else {
                    diagnosticItems = bundle.items
                    recordedAnswers.clear()
                    currentIndex = 0
                    stage = OnboardingStage.DIAGNOSTIC
                }
            } finally {
                isLoading = false
            }
        }
    }

    fun submitCurrentDiagnosticAnswer() {
        val item = diagnosticItems.getOrNull(currentIndex) ?: return
        if (selectedOptionIndex !in 0 until item.options.size) return
        if (item.section == DiagnosticSection.GRAMMAR && selectedConfidence == null) return

        val elapsedSeconds = ((SystemClock.elapsedRealtime() - itemStartMs) / 1000L)
            .toInt()
            .coerceAtLeast(1)

        recordedAnswers += DiagnosticAnswer(
            questionId = item.question.id,
            moduleId = item.question.moduleId,
            section = item.section,
            isCorrect = selectedOptionIndex == item.question.correctIndex,
            confidence = selectedConfidence ?: Confidence.SURE,
            elapsedSeconds = elapsedSeconds
        )

        if (currentIndex + 1 < diagnosticItems.size) {
            currentIndex += 1
        } else {
            isLoading = true
            scope.launch {
                try {
                    val evaluated = container.studyRepository.completeDiagnosticOnboarding(
                        answers = recordedAnswers.toList(),
                        vactExamEpochDay = vactEpochDay,
                        thptExamEpochDay = thptEpochDay
                    )
                    report = evaluated
                    stage = OnboardingStage.REPORT
                } finally {
                    isLoading = false
                }
            }
        }
    }

    if (editingVactDate) {
        ExamDateEditorDialog(
            title = "Ngày thi V-ACT Đợt 1",
            initialEpochDay = vactEpochDay,
            todayEpochDay = todayEpochDay,
            onDismiss = { editingVactDate = false },
            onSave = { picked ->
                vactEpochDay = picked
                editingVactDate = false
            }
        )
    }

    if (editingThptDate) {
        ExamDateEditorDialog(
            title = "Ngày thi THPTQG",
            initialEpochDay = thptEpochDay,
            todayEpochDay = todayEpochDay,
            onDismiss = { editingThptDate = false },
            onSave = { picked ->
                thptEpochDay = picked
                editingThptDate = false
            }
        )
    }

    if (editingReminderTime) {
        ReminderTimePickerDialog(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            onDismiss = { editingReminderTime = false },
            onSave = { hour, minute ->
                reminderHour = hour
                reminderMinute = minute
                editingReminderTime = false
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            when (stage) {
                OnboardingStage.SETUP -> Unit
                OnboardingStage.DIAGNOSTIC -> {
                    TopAppBar(
                        title = {
                            Text(
                                text = "Chẩn đoán đầu vào",
                                style = MaterialTheme.typography.titleLarge
                            )
                        },
                        actions = {
                            TextButton(onClick = { skipAndStartStandard() }) {
                                Text("Bỏ qua")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }

                OnboardingStage.REPORT -> {
                    TopAppBar(
                        title = {
                            Text(
                                text = "Bản đồ chẩn đoán",
                                style = MaterialTheme.typography.titleLarge
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }
            }
        }
    ) { padding ->
        when (stage) {
            OnboardingStage.SETUP -> {
                OnboardingSetupContent(
                    todayEpochDay = todayEpochDay,
                    vactEpochDay = vactEpochDay,
                    thptEpochDay = thptEpochDay,
                    reminderEnabled = reminderEnabled,
                    reminderHour = reminderHour,
                    reminderMinute = reminderMinute,
                    dailyNewVocab = dailyNewVocab,
                    isLoading = isLoading,
                    noDiagnosticSeedMessage = noDiagnosticSeedMessage,
                    onEditVactDate = { editingVactDate = true },
                    onEditThptDate = { editingThptDate = true },
                    onToggleReminder = { enabled ->
                        reminderEnabled = enabled
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    },
                    onEditReminderTime = { editingReminderTime = true },
                    onVocabTargetChange = { dailyNewVocab = it },
                    onStartDiagnostic = { startDiagnostic() },
                    onSkipStandard = { skipAndStartStandard() },
                    modifier = Modifier.padding(padding)
                )
            }

            OnboardingStage.DIAGNOSTIC -> {
                val item = diagnosticItems.getOrNull(currentIndex)
                if (item != null) {
                    DiagnosticQuestionContent(
                        item = item,
                        currentIndex = currentIndex,
                        totalCount = diagnosticItems.size,
                        selectedOptionIndex = selectedOptionIndex,
                        selectedConfidence = selectedConfidence,
                        isLoading = isLoading,
                        onSelectOption = { selectedOptionIndex = it },
                        onSelectConfidence = { selectedConfidence = it },
                        onSubmit = { submitCurrentDiagnosticAnswer() },
                        modifier = Modifier.padding(padding)
                    )
                }
            }

            OnboardingStage.REPORT -> {
                report?.let { evaluated ->
                    DiagnosticReportContent(
                        report = evaluated,
                        modulesById = modulesById,
                        onStartDayOne = {
                            onFinished(reminderEnabled, reminderHour, reminderMinute)
                        },
                        modifier = Modifier.padding(padding)
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingSetupContent(
    todayEpochDay: Long,
    vactEpochDay: Long,
    thptEpochDay: Long,
    reminderEnabled: Boolean,
    reminderHour: Int,
    reminderMinute: Int,
    dailyNewVocab: Int,
    isLoading: Boolean,
    noDiagnosticSeedMessage: String?,
    onEditVactDate: () -> Unit,
    onEditThptDate: () -> Unit,
    onToggleReminder: (Boolean) -> Unit,
    onEditReminderTime: () -> Unit,
    onVocabTargetChange: (Int) -> Unit,
    onStartDiagnostic: () -> Unit,
    onSkipStandard: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Column {
                Text(
                    text = "LexiVACT",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Lộ trình 90 ngày V-ACT & chuyển tiếp THPTQG",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Thiết lập nhanh mục tiêu học",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Ngày thi dự kiến",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExamDateRow(
                        label = "V-ACT Đợt 1",
                        epochDay = vactEpochDay,
                        todayEpochDay = todayEpochDay,
                        onClick = onEditVactDate
                    )
                    ExamDateRow(
                        label = "THPTQG 2027",
                        epochDay = thptEpochDay,
                        todayEpochDay = todayEpochDay,
                        onClick = onEditThptDate
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Từ vựng mới mỗi ngày",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$dailyNewVocab từ/ngày",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = dailyNewVocab.toFloat(),
                        onValueChange = { onVocabTargetChange(it.roundToInt().coerceIn(10, 30)) },
                        valueRange = 10f..30f,
                        steps = 19
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("10 từ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Khuyến nghị 17", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("30 từ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Nhắc học hằng ngày",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Khung giờ ${formatTime(reminderHour, reminderMinute)} mỗi ngày",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = onToggleReminder
                    )
                }

                if (reminderEnabled) {
                    OutlinedButton(
                        onClick = onEditReminderTime,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Đổi giờ nhắc học (${formatTime(reminderHour, reminderMinute)})")
                    }
                }
            }
        }

        if (noDiagnosticSeedMessage != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.extendedColors.warningContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Chưa có bộ đề chẩn đoán",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.extendedColors.onWarningContainer
                    )
                    Text(
                        text = noDiagnosticSeedMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.extendedColors.onWarningContainer
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = onStartDiagnostic,
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = MaterialTheme.shapes.medium
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = "Bắt đầu test chẩn đoán (~15 phút)",
                style = MaterialTheme.typography.labelLarge
            )
        }

        OutlinedButton(
            onClick = onSkipStandard,
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = MaterialTheme.shapes.medium
        ) {
            Text(
                text = "Bỏ qua & bắt đầu lộ trình tiêu chuẩn",
                style = MaterialTheme.typography.labelLarge
            )
        }

        Text(
            text = "100% học offline trên thiết bị. Bài chẩn đoán gồm 28 câu (16 ngữ pháp kèm mức tự tin, 6 từ vựng, 6 đọc hiểu) với bộ đếm thời gian ẩn để giảm áp lực.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ExamDateRow(
    label: String,
    epochDay: Long,
    todayEpochDay: Long,
    onClick: () -> Unit
) {
    val daysLeft = (epochDay - todayEpochDay).coerceAtLeast(0L)
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formatEpochDayShort(epochDay),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "Còn $daysLeft ngày",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DiagnosticQuestionContent(
    item: DiagnosticItem,
    currentIndex: Int,
    totalCount: Int,
    selectedOptionIndex: Int,
    selectedConfidence: Confidence?,
    isLoading: Boolean,
    onSelectOption: (Int) -> Unit,
    onSelectConfidence: (Confidence) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sectionLabel = when (item.section) {
        DiagnosticSection.GRAMMAR -> "Phần 1 • Ngữ pháp trọng tâm"
        DiagnosticSection.VOCAB -> "Phần 2 • Từ vựng & Collocation"
        DiagnosticSection.READING -> "Phần 3 • Đọc hiểu chuyển tiếp"
    }
    val progress = (currentIndex + 1).toFloat() / totalCount.coerceAtLeast(1).toFloat()
    val requiresConfidence = item.section == DiagnosticSection.GRAMMAR
    val canSubmit = selectedOptionIndex in 0 until item.options.size &&
        (!requiresConfidence || selectedConfidence != null) &&
        !isLoading

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = sectionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Câu ${currentIndex + 1}/$totalCount",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )

        if (item.passage != null) {
            val paragraphs = remember(item.passage.id) {
                try {
                    PackValidator.json.decodeFromString<List<String>>(item.passage.paragraphsJson)
                } catch (_: Exception) {
                    emptyList()
                }
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = item.passage.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    paragraphs.forEach { para ->
                        Text(
                            text = para,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = item.question.prompt,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (item.segments.isNotEmpty() && item.question.type == QuestionType.THPT_ORDERING.name) {
                    item.segments.forEach { seg ->
                        Text(
                            text = seg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val letters = listOf("A", "B", "C", "D")
            item.options.forEachIndexed { idx, optionText ->
                val isSelected = selectedOptionIndex == idx
                val borderColor = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
                val bgColor = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                }
                Surface(
                    onClick = { onSelectOption(idx) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = bgColor,
                    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = letters.getOrElse(idx) { "${idx + 1}" },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Text(
                            text = optionText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }

        if (requiresConfidence) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Mức tự tin của bạn (1 chạm)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = selectedConfidence == Confidence.SURE,
                        onClick = { onSelectConfidence(Confidence.SURE) },
                        label = {
                            Text(
                                text = "Chắc chắn",
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.extendedColors.correctContainer,
                            selectedLabelColor = MaterialTheme.extendedColors.onCorrectContainer
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = selectedConfidence == Confidence.UNSURE,
                        onClick = { onSelectConfidence(Confidence.UNSURE) },
                        label = {
                            Text(
                                text = "Phân vân",
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.extendedColors.warningContainer,
                            selectedLabelColor = MaterialTheme.extendedColors.onWarningContainer
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = onSubmit,
            enabled = canSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = MaterialTheme.shapes.medium
        ) {
            Text(
                text = if (currentIndex + 1 < totalCount) "Nộp câu & tiếp tục" else "Hoàn thành & xem bản đồ",
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun DiagnosticReportContent(
    report: DiagnosticReport,
    modulesById: Map<String, GrammarModuleEntity>,
    onStartDayOne: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gapIds = report.orderedModuleIds.filter { report.grammarTiers[it] == MasteryTier.GAP }
    val rustyIds = report.orderedModuleIds.filter { report.grammarTiers[it] == MasteryTier.RUSTY }
    val solidIds = report.orderedModuleIds.filter { report.grammarTiers[it] == MasteryTier.SOLID }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Điểm nền ước lượng ban đầu",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text(
                    text = "${report.estimatedBaselineOutOf30}/30 câu V-ACT",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TierInfoPill(
                        label = "Từ vựng: ${vocabBandLabel(report.vocabStartBand)}",
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                    TierInfoPill(
                        label = "Đọc: ${readingTierLabel(report.readingStartTier)}",
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        GrammarTierSection(
            title = "Hổng ưu tiên (Tuần 1–2) • ${gapIds.size}",
            moduleNames = gapIds.map { modulesById[it]?.title ?: it },
            containerColor = MaterialTheme.extendedColors.errorContainer,
            accentColor = MaterialTheme.extendedColors.onErrorContainer,
            emptyText = "Tuyệt vời — chưa phát hiện lỗ hổng ưu tiên nào."
        )

        GrammarTierSection(
            title = "Gỉ nền (Tuần 3–4) • ${rustyIds.size}",
            moduleNames = rustyIds.map { modulesById[it]?.title ?: it },
            containerColor = MaterialTheme.extendedColors.warningContainer,
            accentColor = MaterialTheme.extendedColors.onWarningContainer,
            emptyText = "Không có chuyên đề ở nhóm Gỉ nền."
        )

        GrammarTierSection(
            title = "Vững (Lướt nhanh 2 phút) • ${solidIds.size}",
            moduleNames = solidIds.map { modulesById[it]?.title ?: it },
            containerColor = MaterialTheme.extendedColors.correctContainer,
            accentColor = MaterialTheme.extendedColors.onCorrectContainer,
            emptyText = "Các chuyên đề vững sẽ dần xuất hiện sau khi bạn đạt ≥80% bài luyện."
        )

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = onStartDayOne,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = MaterialTheme.shapes.medium
        ) {
            Text(
                text = "Bắt đầu Ngày 1",
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun GrammarTierSection(
    title: String,
    moduleNames: List<String>,
    containerColor: androidx.compose.ui.graphics.Color,
    accentColor: androidx.compose.ui.graphics.Color,
    emptyText: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = containerColor
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            if (moduleNames.isEmpty()) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                moduleNames.forEach { name ->
                    Text(
                        text = "• $name",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun TierInfoPill(
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ReminderTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onSave: (hour: Int, minute: Int) -> Unit
) {
    var hour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var minute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Giờ nhắc học hằng ngày") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = formatTime(hour, minute),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TimeUnitStepper(
                        label = "Giờ",
                        value = String.format(Locale.US, "%02d", hour),
                        onDecrement = { hour = if (hour == 0) 23 else hour - 1 },
                        onIncrement = { hour = (hour + 1) % 24 }
                    )
                    TimeUnitStepper(
                        label = "Phút",
                        value = String.format(Locale.US, "%02d", minute),
                        onDecrement = { minute = (minute + 45) % 60 },
                        onIncrement = { minute = (minute + 15) % 60 }
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(7 to 0, 19 to 30, 20 to 0, 21 to 0).forEach { (presetH, presetM) ->
                        FilterChip(
                            selected = hour == presetH && minute == presetM,
                            onClick = {
                                hour = presetH
                                minute = presetM
                            },
                            label = { Text(formatTime(presetH, presetM), style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(hour, minute) }) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

@Composable
private fun TimeUnitStepper(
    label: String,
    value: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrement) {
                Icon(Icons.Outlined.Remove, contentDescription = "Giảm $label")
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            IconButton(onClick = onIncrement) {
                Icon(Icons.Outlined.Add, contentDescription = "Tăng $label")
            }
        }
    }
}

private fun vocabBandLabel(band: CefrStartBand): String = when (band) {
    CefrStartBand.B1_CORE -> "B1 nền"
    CefrStartBand.B1_PLUS_MIXED -> "B1+ đan xen"
    CefrStartBand.B2_C1_FASTTRACK -> "B2–C1 tăng tốc"
}

private fun readingTierLabel(tier: ReadingStartTier): String = when (tier) {
    ReadingStartTier.WARMUP_B1 -> "Chuyển tiếp B1"
    ReadingStartTier.STANDARD_VACT_B2 -> "Chuẩn V-ACT B2"
}

private fun formatTime(hour: Int, minute: Int): String =
    String.format(Locale.US, "%02d:%02d", hour, minute)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticRetakeScreen(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var diagnosticItems by remember { mutableStateOf<List<DiagnosticItem>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var selectedOptionIndex by remember { mutableIntStateOf(-1) }
    var selectedConfidence by remember { mutableStateOf<Confidence?>(null) }
    var itemStartMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val recordedAnswers = remember { mutableStateListOf<DiagnosticAnswer>() }
    var retakeOutcome by remember { mutableStateOf<DiagnosticRetakeOutcome?>(null) }

    LaunchedEffect(Unit) {
        try {
            val bundle = withContext(Dispatchers.IO) {
                DiagnosticDataLoader.load(container.database)
            }
            if (bundle.items.isEmpty()) {
                loadError = "Không tìm thấy câu hỏi chẩn đoán (DIAGNOSTIC) trong kho dữ liệu."
            } else {
                diagnosticItems = bundle.items
                currentIndex = 0
                itemStartMs = SystemClock.elapsedRealtime()
            }
        } catch (e: Exception) {
            loadError = "Không thể tải bài kiểm tra chẩn đoán: ${e.message ?: "lỗi dữ liệu"}"
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(currentIndex, diagnosticItems.size) {
        if (diagnosticItems.isNotEmpty()) {
            itemStartMs = SystemClock.elapsedRealtime()
            selectedOptionIndex = -1
            selectedConfidence = null
        }
    }

    fun submitCurrentAnswer() {
        val item = diagnosticItems.getOrNull(currentIndex) ?: return
        if (selectedOptionIndex !in 0 until item.options.size) return
        if (item.section == DiagnosticSection.GRAMMAR && selectedConfidence == null) return

        val elapsedSeconds = ((SystemClock.elapsedRealtime() - itemStartMs) / 1000L)
            .toInt()
            .coerceAtLeast(1)

        recordedAnswers += DiagnosticAnswer(
            questionId = item.question.id,
            moduleId = item.question.moduleId,
            section = item.section,
            isCorrect = selectedOptionIndex == item.question.correctIndex,
            confidence = selectedConfidence ?: Confidence.SURE,
            elapsedSeconds = elapsedSeconds
        )

        if (currentIndex + 1 < diagnosticItems.size) {
            currentIndex += 1
        } else {
            isLoading = true
            scope.launch {
                try {
                    retakeOutcome = container.studyRepository.completeDiagnosticRetake(
                        answers = recordedAnswers.toList()
                    )
                } finally {
                    isLoading = false
                }
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Kiểm tra lại Chẩn đoán",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Đo tiến bộ định kỳ (không hạ chuyên đề đã vững)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        val outcome = retakeOutcome
        when {
            outcome != null -> {
                DiagnosticRetakeComparisonContent(
                    outcome = outcome,
                    onDone = onBack,
                    modifier = Modifier.padding(padding)
                )
            }
            loadError != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = loadError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Quay lại") }
                }
            }
            diagnosticItems.isEmpty() && isLoading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Đang chuẩn bị 28 câu chẩn đoán...")
                }
            }
            else -> {
                val item = diagnosticItems.getOrNull(currentIndex)
                if (item != null) {
                    DiagnosticQuestionContent(
                        item = item,
                        currentIndex = currentIndex,
                        totalCount = diagnosticItems.size,
                        selectedOptionIndex = selectedOptionIndex,
                        selectedConfidence = selectedConfidence,
                        isLoading = isLoading,
                        onSelectOption = { selectedOptionIndex = it },
                        onSelectConfidence = { selectedConfidence = it },
                        onSubmit = { submitCurrentAnswer() },
                        modifier = Modifier.padding(padding)
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRetakeComparisonContent(
    outcome: DiagnosticRetakeOutcome,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val diff = outcome.diff
    val ext = MaterialTheme.extendedColors
    val deltaText = when {
        diff.baselineDelta == null -> "Mốc đầu tiên"
        diff.baselineDelta > 0 -> "+${diff.baselineDelta} điểm"
        diff.baselineDelta < 0 -> "${diff.baselineDelta} điểm"
        else -> "Giữ nguyên"
    }
    val deltaBg = when {
        (diff.baselineDelta ?: 0) > 0 -> ext.correctContainer
        (diff.baselineDelta ?: 0) < 0 -> ext.warningContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val deltaFg = when {
        (diff.baselineDelta ?: 0) > 0 -> ext.onCorrectContainer
        (diff.baselineDelta ?: 0) < 0 -> ext.onWarningContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "So sánh Trước vs. Sau",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (diff.previousBaselineOutOf30 != null) {
                        "${diff.previousBaselineOutOf30}/30 → ${diff.newBaselineOutOf30}/30"
                    } else {
                        "${diff.newBaselineOutOf30}/30"
                    },
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(shape = RoundedCornerShape(10.dp), color = deltaBg) {
                    Text(
                        text = deltaText,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = deltaFg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                Text(
                    text = "Vững: ${diff.newSolidCount} • Rỉ: ${diff.newRustyCount} • Hổng: ${diff.newGapCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (diff.preservedMasteredModuleIds.isNotEmpty()) {
                    Text(
                        text = "Đã bảo toàn ${diff.preservedMasteredModuleIds.size} chuyên đề đạt chuẩn Thành thạo (≥80%).",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.correct,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        if (diff.upgradedModules.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Chuyên đề đã tăng hạng (${diff.upgradedModules.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.correct
                    )
                    diff.upgradedModules.forEach { change ->
                        Text(
                            text = "• ${change.moduleTitle}: ${change.fromTier.name} → ${change.toTier.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (diff.regressedModules.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Cần ôn lại thêm (${diff.regressedModules.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.warning
                    )
                    diff.regressedModules.forEach { change ->
                        Text(
                            text = "• ${change.moduleTitle}: ${change.fromTier.name} → ${change.toTier.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Hoàn tất & quay lại học")
        }
    }
}
