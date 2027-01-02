package com.lexivact.app.ui.library

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.lexivact.app.AppContainer
import com.lexivact.app.BuildConfig
import com.lexivact.app.data.local.ContentSources
import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.FullBackupV1
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.data.local.UserProfileEntity
import com.lexivact.app.data.local.VocabItemEntity
import com.lexivact.app.data.remote.ExamImageAnalysis
import com.lexivact.app.data.remote.ExternalTextAnalysis
import com.lexivact.app.data.remote.GeminiApiMode
import com.lexivact.app.data.remote.GeminiTutorClient
import com.lexivact.app.domain.io.CsvImportResult
import com.lexivact.app.domain.io.CsvVocabParser
import com.lexivact.app.domain.io.StudyExportFormatter
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.LexiVactPackV1
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.service.CompressedExamImage
import com.lexivact.app.service.ImageCompressionHelper
import com.lexivact.app.service.PdfExportGenerator
import com.lexivact.app.service.ReminderScheduler
import com.lexivact.app.service.TtsAccentPreference
import com.lexivact.app.service.TtsStatus
import com.lexivact.app.ui.errorlog.computeTopTrapTags
import com.lexivact.app.ui.grammar.QuestionCardView
import com.lexivact.app.ui.home.ExamDateEditorDialog
import com.lexivact.app.ui.home.formatEpochDayShort
import com.lexivact.app.ui.reading.READING_DEFAULT_FONT_SP
import com.lexivact.app.ui.reading.READING_MAX_FONT_SP
import com.lexivact.app.ui.reading.READING_MIN_FONT_SP
import com.lexivact.app.ui.reading.fontSizeSpFromScale
import com.lexivact.app.ui.theme.extendedColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

// =====================================================================
// Pure JVM-testable Library, Settings, Import & AI helpers
// =====================================================================

internal enum class LibraryTab(val label: String) {
    SETTINGS("Cài đặt"),
    IMPORT_BACKUP("Nhập & Sao lưu"),
    AI_TUTOR("Gia sư AI"),
    VOCAB("Từ vựng")
}

internal data class OpenSourceLibraryNotice(
    val name: String,
    val license: String,
    val note: String
)

internal fun formatReminderTime(hour: Int, minute: Int): String =
    String.format(Locale.ROOT, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

internal fun maskApiKey(key: String): String {
    val clean = key.trim()
    if (clean.isEmpty()) return ""
    if (clean.length <= 8) return "•".repeat(clean.length)
    return "${clean.take(4)}•••••${clean.takeLast(4)}"
}

internal fun readingFontSizeToScale(sizeSp: Int): Float =
    sizeSp.coerceIn(READING_MIN_FONT_SP, READING_MAX_FONT_SP) / READING_DEFAULT_FONT_SP.toFloat()

internal fun resolveGlossaryAttribution(
    license: String,
    attribution: String
): Pair<String, String> {
    val resolvedLicense = license.trim().ifEmpty {
        "CC-BY-SA 4.0 / CC-BY-SA 3.0 (dự kiến khi nạp từ điển Task 14)"
    }
    val resolvedAttribution = attribution.trim().ifEmpty {
        "Từ điển offline LexiVACT sẽ hiển thị giấy phép & ghi công chính thức từ gói dữ liệu mở Wiktionary/Kaikki cùng IPA mở sau khi đồng bộ assets/seed/offline_glossary_v1.json."
    }
    return resolvedLicense to resolvedAttribution
}

internal fun buildOpenSourceLibraries(): List<OpenSourceLibraryNotice> = listOf(
    OpenSourceLibraryNotice(
        name = "AndroidX, Jetpack Compose, Material 3, Navigation, Room, WorkManager",
        license = "Apache License 2.0",
        note = "The Android Open Source Project"
    ),
    OpenSourceLibraryNotice(
        name = "Kotlin Standard Library, Coroutines & kotlinx.serialization",
        license = "Apache License 2.0",
        note = "JetBrains s.r.o."
    ),
    OpenSourceLibraryNotice(
        name = "OkHttp 4.12.0",
        license = "Apache License 2.0",
        note = "Square, Inc. (chỉ dùng khi người học tự cấu hình BYOK Gemini API key)"
    ),
    OpenSourceLibraryNotice(
        name = "Từ điển Anh–Việt & IPA ngoại tuyến",
        license = "CC-BY-SA (Wiktionary/Kaikki + nguồn IPA mở)",
        note = "Xem giấy phép chính xác từ gói seed ở phía trên"
    )
)

internal fun formatPackPreviewSummary(pack: LexiVactPackV1): String =
    "${pack.vocab.size} từ vựng • ${pack.grammarModules.size} chuyên đề ngữ pháp • " +
        "${pack.passages.size} bài đọc • ${pack.questions.size} câu hỏi • ${pack.mockExams.size} đề thi thử"

internal fun formatCsvPreviewSummary(parsed: CsvImportResult): String =
    "Hợp lệ: ${parsed.items.size} từ • Bỏ qua: ${parsed.skippedRows.size} dòng"

internal fun sanitizeExportFileName(
    prefix: String,
    extension: String,
    date: LocalDate = LocalDate.now()
): String {
    val cleanPrefix = prefix.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]+"), "_").trim('_')
        .ifEmpty { "lexivact_export" }
    val cleanExt = extension.trimStart('.').ifEmpty { "json" }
    return "${cleanPrefix}_${date}.$cleanExt"
}

internal fun buildTopTrapTagsForDrill(errors: List<ErrorLogEntity>): List<String> =
    computeTopTrapTags(errors, limit = 3)

internal fun buildAiPackPromptTemplate(): String = """
Bạn là biên soạn đề tiếng Anh ôn thi V-ACT và THPTQG 2027 (QĐ 764/BGDĐT) tại Việt Nam.
Hãy trả về DUY NHẤT một đối tượng JSON hợp lệ chuẩn LexiVactPackV1 (không bọc chữ giải thích bên ngoài JSON).

Quy tắc bắt buộc:
1. schemaVersion = 1, phase ∈ ["VACT", "THPTQG", "SHARED"].
2. TUYỆT ĐỐI không tạo câu hỏi phát âm hoặc trọng âm cô lập.
3. Mọi mục trong "vocab" phải có: id duy nhất, word, pos, ipa, meaningVi, theme, cefrLevel, clozeSentence chứa đúng "${PackValidator.CLOZE_PLACEHOLDER}", clozeAnswer.
4. Mọi mục trong "questions" phải có: id duy nhất, type hợp lệ (VACT_WORD_CHOICE, VACT_ERROR_ID, VACT_CLOSEST_MEANING, VACT_READING, THPT_AD_CLOZE, THPT_LEAFLET_CLOZE, THPT_ORDERING, THPT_CLAUSE_INSERT, THPT_READING), đúng 4 options không trống, correctIndex ∈ [0, 1, 2, 3], đúng 4 optionExplanations tiếng Việt không trống, trapTag.
5. Câu VACT_READING / THPT_READING bắt buộc có passageId tồn tại trong mảng "passages"; nếu có evidenceSentenceIdx thì tính từ 0 theo danh sách câu của bài đọc.
6. Câu THPT_ORDERING bắt buộc có ít nhất 3 phần tử trong segments; câu VACT_ERROR_ID nếu có segments thì đúng 4 cụm.
7. Đề trong mockExams chỉ tham chiếu questionId có mặt trong mảng "questions" của chính gói JSON này.

Chủ đề tôi muốn tạo: [ĐIỀN CHỦ ĐỀ / SỐ CÂU TẠI ĐÂY]
""".trimIndent()

private fun contentColorForBackground(background: Color): Color =
    if (background.luminance() > 0.20f) Color(0xFF0F172A) else Color.White

private val BackupDateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

private fun formatBackupTime(epochMs: Long): String {
    if (epochMs <= 0L) return "Không rõ"
    return Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(BackupDateFormatter)
}

internal const val MAX_IMPORT_FILE_BYTES = 10 * 1024 * 1024

internal fun readBoundedUtf8(
    inputStream: InputStream,
    maxBytes: Int = MAX_IMPORT_FILE_BYTES
): String {
    val buffer = ByteArray(8 * 1024)
    val output = ByteArrayOutputStream()
    var totalBytes = 0
    while (true) {
        val read = inputStream.read(buffer)
        if (read == -1) break
        totalBytes += read
        if (totalBytes > maxBytes) {
            throw IllegalArgumentException("File quá lớn (tối đa 10 MB).")
        }
        output.write(buffer, 0, read)
    }
    return output.toString(Charsets.UTF_8.name())
}

private suspend fun readTextFromUri(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        readBoundedUtf8(stream, MAX_IMPORT_FILE_BYTES)
    } ?: throw IllegalStateException("Không thể mở tệp đã chọn.")
}

private suspend fun writeTextToUri(context: Context, uri: Uri, content: String) = withContext(Dispatchers.IO) {
    context.contentResolver.openOutputStream(uri)?.use { stream ->
        stream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(content)
            writer.flush()
        }
    } ?: throw IllegalStateException("Không thể ghi tệp đích.")
}

// =====================================================================
// Main Library, Settings, SAF Import/Backup & BYOK Gemini Screen
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryAndAiScreen(
    container: AppContainer,
    onToggleDarkMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    requestedTabIndex: Int = 0,
    requestedTabSeq: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(requestedTabSeq) {
        if (requestedTabSeq > 0) {
            selectedTabIndex = requestedTabIndex.coerceIn(0, LibraryTab.entries.lastIndex)
        }
    }
    val repository = container.studyRepository
    val profileFlow = remember(repository) { repository.observeProfile() }
    val activeErrorsFlow = remember(repository) { repository.observeActiveErrors() }
    val profile by profileFlow.collectAsState(initial = UserProfileEntity(id = 1))
    val activeErrors by activeErrorsFlow.collectAsState(initial = emptyList())
    val ttsStatus by container.ttsManager.status.collectAsState()

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Kho từ, Cài đặt & AI",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Ngoại tuyến 100% • Tùy chọn BYOK Gemini",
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = 12.dp
            ) {
                LibraryTab.entries.forEachIndexed { idx, tab ->
                    Tab(
                        selected = selectedTabIndex == idx,
                        onClick = { selectedTabIndex = idx },
                        text = { Text(text = tab.label, maxLines = 1) }
                    )
                }
            }

            when (LibraryTab.entries.getOrElse(selectedTabIndex) { LibraryTab.SETTINGS }) {
                LibraryTab.SETTINGS -> SettingsTabContent(
                    container = container,
                    profile = profile,
                    ttsStatus = ttsStatus,
                    onToggleDarkMode = onToggleDarkMode,
                    onShowMessage = showMessage
                )

                LibraryTab.IMPORT_BACKUP -> ImportBackupTabContent(
                    container = container,
                    onShowMessage = showMessage
                )

                LibraryTab.AI_TUTOR -> GeminiTutorTabContent(
                    container = container,
                    activeErrors = activeErrors,
                    defaultPhase = if (profile.currentPhase == ExamPhase.THPTQG.name) {
                        ExamPhase.THPTQG
                    } else {
                        ExamPhase.VACT
                    },
                    onShowMessage = showMessage
                )

                LibraryTab.VOCAB -> VocabBrowserTabContent(
                    container = container,
                    ttsStatus = ttsStatus,
                    onOpenTtsSettings = { container.ttsManager.openTtsSettings(context) },
                    onShowMessage = showMessage
                )
            }
        }
    }
}

// =====================================================================
// Tab 1: Cài đặt
// =====================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsTabContent(
    container: AppContainer,
    profile: UserProfileEntity,
    ttsStatus: TtsStatus,
    onToggleDarkMode: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val todayEpochDay = remember { LocalDate.now(ZoneId.systemDefault()).toEpochDay() }

    var showVactDateDialog by remember { mutableStateOf(false) }
    var showThptDateDialog by remember { mutableStateOf(false) }
    var showAttributionDialog by remember { mutableStateOf(false) }

    var vocabCapSlider by remember(profile.dailyNewVocabTarget) {
        mutableStateOf(profile.dailyNewVocabTarget.coerceIn(10, 30).toFloat())
    }
    var readingFontSpSlider by remember(profile.fontScale) {
        mutableStateOf(fontSizeSpFromScale(profile.fontScale).toFloat())
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch {
                container.studyRepository.updateProfile { it.copy(reminderEnabled = true) }
                ReminderScheduler.scheduleDaily(context, profile.reminderHour, profile.reminderMinute)
                onShowMessage("Đã bật nhắc học lúc ${formatReminderTime(profile.reminderHour, profile.reminderMinute)}.")
            }
        } else {
            onShowMessage("Bạn chưa cấp quyền thông báo. Có thể bật lại trong Cài đặt ứng dụng.")
        }
    }

    if (showVactDateDialog) {
        ExamDateEditorDialog(
            title = "Ngày thi V-ACT (Chặng 1)",
            initialEpochDay = profile.vactExamEpochDay ?: (todayEpochDay + 90L),
            todayEpochDay = todayEpochDay,
            onDismiss = { showVactDateDialog = false },
            onSave = { newDay ->
                showVactDateDialog = false
                scope.launch {
                    container.studyRepository.updateProfile { it.copy(vactExamEpochDay = newDay) }
                    onShowMessage("Đã cập nhật ngày thi V-ACT: ${formatEpochDayShort(newDay)}.")
                }
            }
        )
    }

    if (showThptDateDialog) {
        ExamDateEditorDialog(
            title = "Ngày thi THPTQG 2027 (Chặng 2)",
            initialEpochDay = profile.thptExamEpochDay ?: (todayEpochDay + 180L),
            todayEpochDay = todayEpochDay,
            onDismiss = { showThptDateDialog = false },
            onSave = { newDay ->
                showThptDateDialog = false
                scope.launch {
                    container.studyRepository.updateProfile { it.copy(thptExamEpochDay = newDay) }
                    onShowMessage("Đã cập nhật ngày thi THPTQG: ${formatEpochDayShort(newDay)}.")
                }
            }
        )
    }

    if (showAttributionDialog) {
        AttributionDialog(
            licenseRaw = profile.glossaryLicense,
            attributionRaw = profile.glossaryAttribution,
            onDismiss = { showAttributionDialog = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Exam dates & phase
        SettingsSectionCard(title = "Lịch thi & Chặng mục tiêu", icon = Icons.Outlined.CalendarMonth) {
            SettingsActionRow(
                label = "Ngày thi V-ACT",
                value = profile.vactExamEpochDay?.let { formatEpochDayShort(it) } ?: "Chưa đặt",
                actionLabel = "Đổi",
                onClick = { showVactDateDialog = true }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsActionRow(
                label = "Ngày thi THPTQG 2027",
                value = profile.thptExamEpochDay?.let { formatEpochDayShort(it) } ?: "Chưa đặt",
                actionLabel = "Đổi",
                onClick = { showThptDateDialog = true }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = "Chặng học hiện tại",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = profile.currentPhase != ExamPhase.THPTQG.name,
                    onClick = {
                        scope.launch {
                            container.studyRepository.updateProfile {
                                it.copy(currentPhase = ExamPhase.VACT.name)
                            }
                        }
                    },
                    label = { Text("V-ACT • Chặng 1") }
                )
                FilterChip(
                    selected = profile.currentPhase == ExamPhase.THPTQG.name,
                    onClick = {
                        scope.launch {
                            container.studyRepository.updateProfile {
                                it.copy(currentPhase = ExamPhase.THPTQG.name)
                            }
                        }
                    },
                    label = { Text("THPTQG • Chặng 2") }
                )
            }
        }

        // Daily reminder
        SettingsSectionCard(title = "Nhắc học hàng ngày", icon = Icons.Outlined.Notifications) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bật nhắc ôn SRS & Sổ lỗi",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (profile.reminderEnabled) {
                            "Nhắc lúc ${formatReminderTime(profile.reminderHour, profile.reminderMinute)} mỗi ngày"
                        } else {
                            "Đang tắt thông báo nhắc học"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = profile.reminderEnabled,
                    onCheckedChange = { enable ->
                        if (enable) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                scope.launch {
                                    container.studyRepository.updateProfile { it.copy(reminderEnabled = true) }
                                    ReminderScheduler.scheduleDaily(
                                        context,
                                        profile.reminderHour,
                                        profile.reminderMinute
                                    )
                                    onShowMessage("Đã bật nhắc học lúc ${formatReminderTime(profile.reminderHour, profile.reminderMinute)}.")
                                }
                            }
                        } else {
                            scope.launch {
                                container.studyRepository.updateProfile { it.copy(reminderEnabled = false) }
                                ReminderScheduler.cancel(context)
                                onShowMessage("Đã tắt nhắc học hàng ngày.")
                            }
                        }
                    }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsActionRow(
                label = "Giờ nhắc học",
                value = formatReminderTime(profile.reminderHour, profile.reminderMinute),
                actionLabel = "Chọn giờ",
                onClick = {
                    TimePickerDialog(
                        context,
                        { _, hour, minute ->
                            scope.launch {
                                container.studyRepository.updateProfile {
                                    it.copy(reminderHour = hour, reminderMinute = minute)
                                }
                                if (profile.reminderEnabled) {
                                    ReminderScheduler.scheduleDaily(context, hour, minute)
                                }
                                onShowMessage("Đã đặt giờ nhắc học: ${formatReminderTime(hour, minute)}.")
                            }
                        },
                        profile.reminderHour,
                        profile.reminderMinute,
                        true
                    ).show()
                }
            )
        }

        // Study pace & display
        SettingsSectionCard(title = "Nhịp học & Giao diện", icon = Icons.Outlined.Settings) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Số từ mới mỗi ngày",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${vocabCapSlider.roundToInt()} từ/ngày",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = vocabCapSlider,
                    onValueChange = { vocabCapSlider = it },
                    onValueChangeFinished = {
                        val cap = vocabCapSlider.roundToInt().coerceIn(10, 30)
                        scope.launch {
                            container.studyRepository.updateProfile {
                                it.copy(dailyNewVocabTarget = cap)
                            }
                        }
                    },
                    valueRange = 10f..30f,
                    steps = 19
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DarkMode,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Chế độ nền tối (Dark Mode)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Switch(
                    checked = profile.darkMode,
                    onCheckedChange = onToggleDarkMode
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Cỡ chữ bài đọc mặc định",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${readingFontSpSlider.roundToInt()}sp",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = readingFontSpSlider,
                    onValueChange = { readingFontSpSlider = it },
                    onValueChangeFinished = {
                        val sizeSp = readingFontSpSlider.roundToInt()
                            .coerceIn(READING_MIN_FONT_SP, READING_MAX_FONT_SP)
                        val scale = readingFontSizeToScale(sizeSp)
                        scope.launch {
                            container.studyRepository.updateProfile { it.copy(fontScale = scale) }
                        }
                    },
                    valueRange = READING_MIN_FONT_SP.toFloat()..READING_MAX_FONT_SP.toFloat(),
                    steps = (READING_MAX_FONT_SP - READING_MIN_FONT_SP) - 1
                )
                Text(
                    text = "Sample reading preview: Urban green corridors mitigate summer heat.",
                    fontSize = readingFontSpSlider.roundToInt().sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Offline TTS & Built-in Ready Voice Selector
        SettingsSectionCard(title = "Phát âm & Giọng đọc sẵn (TTS)", icon = Icons.AutoMirrored.Outlined.VolumeUp) {
            val availableVoices by container.ttsManager.availableVoices.collectAsState()
            val accentPreference by container.ttsManager.accentPreference.collectAsState()
            val selectedVoiceName by container.ttsManager.selectedVoiceName.collectAsState()
            val defaultSpeechRate by container.ttsManager.defaultSpeechRate.collectAsState()
            val activeVoiceLabel by container.ttsManager.activeVoiceLabel.collectAsState()
            val viAvailable by container.ttsManager.vietnameseAvailable.collectAsState()

            val statusLabel = when (ttsStatus) {
                TtsStatus.READY -> "Sẵn sàng: $activeVoiceLabel"
                TtsStatus.INITIALIZING -> "Đang khởi tạo bộ đọc TTS..."
                TtsStatus.MISSING_VOICE -> "Thiếu gói giọng đọc tiếng Anh trên máy. Bấm \"Tải giọng offline\" bên dưới để cài đặt."
                TtsStatus.ERROR -> "Không khởi tạo được bộ đọc TTS của thiết bị."
            }
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (viAvailable) {
                    "Giọng tiếng Việt (chế độ Nghe thụ động): Đã sẵn sàng trên máy."
                } else {
                    "Giọng tiếng Việt: Chưa cài (chế độ Nghe thụ động vẫn hiện nghĩa trên màn hình)."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Chuẩn giọng vùng (US / UK):",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TtsAccentPreference.entries.forEach { accent ->
                    FilterChip(
                        selected = accentPreference == accent,
                        onClick = {
                            container.ttsManager.selectAccent(accent)
                            onShowMessage("Đã chuyển ưu tiên giọng sang ${accent.labelVi}.")
                        },
                        label = { Text(accent.labelVi) }
                    )
                }
            }

            if (availableVoices.isNotEmpty()) {
                Text(
                    text = "Giọng đọc có sẵn trên máy (${availableVoices.size} giọng):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    availableVoices.take(8).forEach { voice ->
                        FilterChip(
                            selected = selectedVoiceName == voice.name,
                            onClick = {
                                container.ttsManager.selectVoice(voice.name)
                                if (ttsStatus == TtsStatus.READY) {
                                    container.ttsManager.speak("Ready to practice.")
                                }
                            },
                            label = {
                                Text(
                                    text = voice.displayLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            Text(
                text = "Tốc độ đọc mặc định:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    0.75f to "0.75x",
                    0.9f to "0.9x",
                    1.0f to "1.0x",
                    1.15f to "1.15x"
                ).forEach { (rate, label) ->
                    FilterChip(
                        selected = kotlin.math.abs(defaultSpeechRate - rate) < 0.03f,
                        onClick = { container.ttsManager.setDefaultSpeechRate(rate) },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { container.ttsManager.speak("Achieve consistent progress every day.") },
                    enabled = ttsStatus == TtsStatus.READY,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Nghe thử")
                }
                OutlinedButton(
                    onClick = { container.ttsManager.requestInstallVoiceData(context) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Tải giọng offline")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        container.ttsManager.reinitialize()
                        onShowMessage("Đã quét lại danh sách giọng đọc trên máy.")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Quét lại giọng")
                }
                TextButton(
                    onClick = { container.ttsManager.openTtsSettings(context) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cài đặt TTS máy")
                }
            }
        }

        // Open-source attribution
        SettingsSectionCard(
            title = "Nguồn dữ liệu & Giấy phép nguồn mở",
            icon = Icons.Outlined.Info
        ) {
            Text(
                text = "Phiên bản ứng dụng: LexiVACT ${BuildConfig.VERSION_NAME} • Dữ liệu seed v${profile.appliedSeedVersion}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = { showAttributionDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Xem Attribution từ điển & thư viện")
            }
        }
    }
}

@Composable
private fun AttributionDialog(
    licenseRaw: String,
    attributionRaw: String,
    onDismiss: () -> Unit
) {
    val (license, attribution) = remember(licenseRaw, attributionRaw) {
        resolveGlossaryAttribution(licenseRaw, attributionRaw)
    }
    val libraries = remember { buildOpenSourceLibraries() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nguồn dữ liệu & Giấy phép nguồn mở") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Giấy phép từ điển offline",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = license,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = attribution,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Text(
                    text = "Thư viện mã nguồn mở",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                libraries.forEach { lib ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = lib.name,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${lib.license} • ${lib.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Đóng")
            }
        }
    )
}

// =====================================================================
// Tab 2: Nhập & Sao lưu (Android SAF)
// =====================================================================

@Composable
private fun ImportBackupTabContent(
    container: AppContainer,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val ext = MaterialTheme.extendedColors

    var showPromptPreview by remember { mutableStateOf(false) }
    var lastStatusMessage by remember { mutableStateOf<String?>(null) }
    var lastErrorMessage by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    // Pending confirmation previews before committing SAF imports
    var pendingCsvRaw by remember { mutableStateOf<String?>(null) }
    var pendingCsvResult by remember { mutableStateOf<CsvImportResult?>(null) }
    var pendingPackRaw by remember { mutableStateOf<String?>(null) }
    var pendingPack by remember { mutableStateOf<LexiVactPackV1?>(null) }
    var pendingBackupRaw by remember { mutableStateOf<String?>(null) }
    var pendingBackup by remember { mutableStateOf<FullBackupV1?>(null) }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            lastErrorMessage = null
            try {
                val raw = readTextFromUri(context, uri)
                val parsed = withContext(Dispatchers.Default) { CsvVocabParser.parse(raw) }
                pendingCsvRaw = raw
                pendingCsvResult = parsed
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastErrorMessage = "Không thể đọc tệp CSV: ${e.message}"
            } finally {
                isBusy = false
            }
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            lastErrorMessage = null
            try {
                val csv = container.studyRepository.exportVocabCsv()
                writeTextToUri(context, uri, csv)
                val msg = "Đã xuất tệp CSV từ vựng thành công."
                lastStatusMessage = msg
                onShowMessage(msg)
            } catch (e: Exception) {
                lastErrorMessage = "Lỗi xuất CSV: ${e.message}"
            } finally {
                isBusy = false
            }
        }
    }

    val packImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            lastErrorMessage = null
            try {
                val raw = readTextFromUri(context, uri)
                val validatedResult = withContext(Dispatchers.Default) {
                    PackValidator.parseAndValidate(raw)
                }
                validatedResult
                    .onSuccess { validated ->
                        pendingPackRaw = raw
                        pendingPack = validated
                    }
                    .onFailure { err ->
                        lastErrorMessage = err.message ?: "Gói JSON không hợp lệ."
                    }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastErrorMessage = "Không thể đọc gói JSON: ${e.message}"
            } finally {
                isBusy = false
            }
        }
    }

    val samplePackExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            lastErrorMessage = null
            try {
                writeTextToUri(context, uri, PackValidator.generateSamplePackJson())
                val msg = "Đã xuất gói mẫu LexiVactPackV1 JSON."
                lastStatusMessage = msg
                onShowMessage(msg)
            } catch (e: Exception) {
                lastErrorMessage = "Lỗi xuất gói mẫu: ${e.message}"
            } finally {
                isBusy = false
            }
        }
    }

    val srsStates by remember(container.studyRepository) {
        container.studyRepository.observeSrsStates()
    }.collectAsState(initial = emptyList())
    val activeErrorsForExport by remember(container.studyRepository) {
        container.studyRepository.observeActiveErrors()
    }.collectAsState(initial = emptyList())
    val weakVocabCount = remember(srsStates) { srsStates.count { it.lapses >= 2 } }
    val unresolvedErrorCount = activeErrorsForExport.size

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            lastErrorMessage = null
            try {
                val json = container.studyRepository.exportBackupJson(BuildConfig.VERSION_NAME)
                writeTextToUri(context, uri, json)
                container.studyRepository.recordBackupExported()
                val msg = "Đã sao lưu toàn bộ tiến độ học thành công."
                lastStatusMessage = msg
                onShowMessage(msg)
            } catch (e: Exception) {
                lastErrorMessage = "Lỗi sao lưu dữ liệu: ${e.message}"
            } finally {
                isBusy = false
            }
        }
    }

    val weakVocabCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            lastErrorMessage = null
            try {
                val rows = container.studyRepository.getWeakVocabForExport(minLapses = 2)
                val csv = withContext(Dispatchers.Default) {
                    StudyExportFormatter.formatWeakVocabCsv(rows)
                }
                writeTextToUri(context, uri, csv)
                val msg = "Đã xuất ${rows.size} từ hay quên ra tệp CSV."
                lastStatusMessage = msg
                onShowMessage(msg)
            } catch (e: Exception) {
                lastErrorMessage = "Lỗi xuất CSV từ hay quên: ${e.message}"
            } finally {
                isBusy = false
            }
        }
    }

    val weakVocabPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            lastErrorMessage = null
            try {
                val rows = container.studyRepository.getWeakVocabForExport(minLapses = 2)
                val entries = StudyExportFormatter.buildWeakVocabPrintEntries(rows)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        PdfExportGenerator.writeStudySheetPdf(
                            title = "LexiVACT — Danh sách từ vựng hay quên (Lapses >= 2)",
                            subtitle = "Tổng cộng ${rows.size} từ cần ôn kỹ trước ngày thi • Xuất ngày ${formatBackupTime(System.currentTimeMillis())}",
                            entries = entries,
                            outputStream = out
                        )
                    } ?: throw IllegalStateException("Không thể ghi tệp PDF đích.")
                }
                val msg = "Đã xuất ${rows.size} từ hay quên ra tệp PDF chuẩn A4."
                lastStatusMessage = msg
                onShowMessage(msg)
            } catch (e: Exception) {
                lastErrorMessage = "Lỗi xuất PDF từ hay quên: ${e.message}"
            } finally {
                isBusy = false
            }
        }
    }

    val errorsCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            lastErrorMessage = null
            try {
                val rows = container.studyRepository.getUnresolvedErrorsForExport()
                val csv = withContext(Dispatchers.Default) {
                    StudyExportFormatter.formatUnresolvedErrorsCsv(rows)
                }
                writeTextToUri(context, uri, csv)
                val msg = "Đã xuất ${rows.size} câu sổ lỗi chưa khắc phục ra tệp CSV."
                lastStatusMessage = msg
                onShowMessage(msg)
            } catch (e: Exception) {
                lastErrorMessage = "Lỗi xuất CSV sổ lỗi: ${e.message}"
            } finally {
                isBusy = false
            }
        }
    }

    val errorsPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            lastErrorMessage = null
            try {
                val rows = container.studyRepository.getUnresolvedErrorsForExport()
                val entries = StudyExportFormatter.buildUnresolvedErrorsPrintEntries(rows)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        PdfExportGenerator.writeStudySheetPdf(
                            title = "LexiVACT — Sổ lỗi sai chưa khắc phục",
                            subtitle = "Tổng cộng ${rows.size} câu hỏi cần ôn lại • Xuất ngày ${formatBackupTime(System.currentTimeMillis())}",
                            entries = entries,
                            outputStream = out
                        )
                    } ?: throw IllegalStateException("Không thể ghi tệp PDF đích.")
                }
                val msg = "Đã xuất ${rows.size} câu sổ lỗi ra tệp PDF chuẩn A4."
                lastStatusMessage = msg
                onShowMessage(msg)
            } catch (e: Exception) {
                lastErrorMessage = "Lỗi xuất PDF sổ lỗi: ${e.message}"
            } finally {
                isBusy = false
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            lastErrorMessage = null
            try {
                val raw = readTextFromUri(context, uri)
                val backupResult = withContext(Dispatchers.Default) {
                    container.backupManager.deserialize(raw)
                }
                backupResult
                    .onSuccess { backup ->
                        pendingBackupRaw = raw
                        pendingBackup = backup
                    }
                    .onFailure { err ->
                        lastErrorMessage = err.message ?: "Bản sao lưu không hợp lệ."
                    }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastErrorMessage = "Không thể đọc tệp sao lưu: ${e.message}"
            } finally {
                isBusy = false
            }
        }
    }

    // CSV preview confirmation dialog
    val csvPreview = pendingCsvResult
    val csvRaw = pendingCsvRaw
    if (csvPreview != null && csvRaw != null) {
        AlertDialog(
            onDismissRequest = {
                pendingCsvRaw = null
                pendingCsvResult = null
            },
            title = { Text("Xem trước nhập CSV từ vựng") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatCsvPreviewSummary(csvPreview),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (csvPreview.items.isNotEmpty()) {
                        Text(
                            text = "Một số từ sẽ nhập:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        csvPreview.items.take(4).forEach { item ->
                            Text(
                                text = "• ${item.word} (${item.pos}): ${item.meaningVi}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (csvPreview.skippedRows.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Dòng bị bỏ qua (tối đa 5 dòng đầu):",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.warning
                        )
                        csvPreview.skippedRows.take(5).forEach { (line, reason) ->
                            Text(
                                text = "• Dòng $line: $reason",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = csvPreview.items.isNotEmpty(),
                    onClick = {
                        pendingCsvRaw = null
                        pendingCsvResult = null
                        scope.launch {
                            isBusy = true
                            try {
                                val summary = withContext(Dispatchers.IO) {
                                    container.studyRepository.importVocabCsv(csvRaw)
                                }
                                val msg = "CSV hoàn tất: thêm ${summary.importedCount}, cập nhật ${summary.updatedCount}, bỏ qua ${summary.skippedRows.size} dòng."
                                lastStatusMessage = msg
                                onShowMessage(msg)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                lastErrorMessage = "Lỗi lưu CSV: ${e.message}"
                            } finally {
                                isBusy = false
                            }
                        }
                    }
                ) {
                    Text("Nhập ngay")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingCsvRaw = null
                    pendingCsvResult = null
                }) {
                    Text("Hủy")
                }
            }
        )
    }

    // JSON Pack preview confirmation dialog
    val packPreview = pendingPack
    val packRaw = pendingPackRaw
    if (packPreview != null && packRaw != null) {
        AlertDialog(
            onDismissRequest = {
                pendingPackRaw = null
                pendingPack = null
            },
            title = { Text("Xem trước gói LexiVactPackV1") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = packPreview.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "ID: ${packPreview.packId} • Chặng: ${packPreview.phase.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatPackPreviewSummary(packPreview),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Các bản ghi trùng ID dữ liệu gốc (SEED) sẽ được bỏ qua để đảm bảo an toàn.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingPackRaw = null
                        pendingPack = null
                        scope.launch {
                            isBusy = true
                            try {
                                withContext(Dispatchers.IO) {
                                    container.studyRepository.importPackJson(packRaw)
                                }
                                    .onSuccess { summary ->
                                        val msg = "Đã nhập '${summary.title}': ${summary.vocabImported} từ, " +
                                            "${summary.grammarImported} chuyên đề, ${summary.passagesImported} bài đọc, " +
                                            "${summary.questionsImported} câu hỏi, ${summary.mockExamsImported} đề thi." +
                                            if (summary.skippedSeedCollisions > 0) " (Bỏ qua ${summary.skippedSeedCollisions} trùng SEED)" else ""
                                        lastStatusMessage = msg
                                        onShowMessage(msg)
                                    }
                                    .onFailure { err ->
                                        lastErrorMessage = err.message ?: "Không thể nhập gói JSON."
                                    }
                            } catch (ce: CancellationException) {
                                throw ce
                            } finally {
                                isBusy = false
                            }
                        }
                    }
                ) {
                    Text("Xác nhận nhập gói")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingPackRaw = null
                    pendingPack = null
                }) {
                    Text("Hủy")
                }
            }
        )
    }

    // Full backup restore preview confirmation dialog
    val backupPreview = pendingBackup
    val backupRaw = pendingBackupRaw
    if (backupPreview != null && backupRaw != null) {
        AlertDialog(
            onDismissRequest = {
                pendingBackupRaw = null
                pendingBackup = null
            },
            title = { Text("Xác nhận khôi phục bản sao lưu") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Ngày tạo: ${formatBackupTime(backupPreview.exportedAtEpochMs)} (App ${backupPreview.appVersionName})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• Từ tự thêm/AI: ${backupPreview.customVocab.size}\n" +
                            "• Thẻ SRS: ${backupPreview.vocabSrsStates.size}\n" +
                            "• Sổ lỗi: ${backupPreview.errorLogs.size}\n" +
                            "• Lịch sử thi thử: ${backupPreview.mockAttempts.size}\n" +
                            "• Nhật ký ngày học: ${backupPreview.dailyStudyLogs.size}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Dữ liệu học gốc SEED sẽ không bị ghi đè hay xóa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingBackupRaw = null
                        pendingBackup = null
                        scope.launch {
                            isBusy = true
                            try {
                                withContext(Dispatchers.IO) {
                                    container.studyRepository.restoreBackupJson(backupRaw)
                                }
                                    .onSuccess { summary ->
                                        if (summary.needsSeedResync) {
                                            withContext(Dispatchers.IO) {
                                                container.syncBundledSeedsIfNeeded()
                                            }
                                        }
                                        val msg = "Khôi phục thành công: ${summary.restoredVocabCount} từ tự thêm, " +
                                            "${summary.restoredSrsCount} thẻ SRS, ${summary.restoredErrorCount} lỗi, " +
                                            "${summary.restoredAttemptsCount} lượt thi." +
                                            if (summary.needsSeedResync) " Đã đồng bộ lại dữ liệu gốc." else ""
                                        lastStatusMessage = msg
                                        onShowMessage(msg)
                                    }
                                    .onFailure { err ->
                                        lastErrorMessage = err.message ?: "Khôi phục thất bại."
                                    }
                            } catch (ce: CancellationException) {
                                throw ce
                            } finally {
                                isBusy = false
                            }
                        }
                    }
                ) {
                    Text("Khôi phục dữ liệu")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingBackupRaw = null
                    pendingBackup = null
                }) {
                    Text("Hủy")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isBusy) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Đang xử lý tệp...", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (lastErrorMessage != null) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = ext.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = lastErrorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (lastStatusMessage != null) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = ext.correctContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = lastStatusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.onCorrectContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // CSV Vocab card
        SettingsSectionCard(title = "Từ vựng CSV (2 cột hoặc 7 cột)", icon = Icons.Outlined.UploadFile) {
            Text(
                text = "Hỗ trợ UTF-8 BOM, dấu ngoặc kép có dấu phẩy và tự xem trước số dòng hợp lệ/bỏ qua trước khi nhập.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        csvImportLauncher.launch(
                            arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/csv", "*/*")
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Nhập CSV")
                }
                OutlinedButton(
                    onClick = {
                        csvExportLauncher.launch(sanitizeExportFileName("lexivact_vocab", "csv"))
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Xuất CSV")
                }
            }
        }

        // JSON Pack card
        SettingsSectionCard(title = "Gói học liệu LexiVactPackV1 (JSON)", icon = Icons.Outlined.UploadFile) {
            Text(
                text = "Nhập thêm bộ từ vựng, chuyên đề ngữ pháp, bài đọc, câu hỏi hoặc đề thi thử đã kiểm duyệt chuẩn schemaVersion = 1.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = {
                    packImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Nhập gói LexiVactPackV1 JSON")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        samplePackExportLauncher.launch(sanitizeExportFileName("lexivact_sample_pack_v1", "json"))
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Xuất JSON mẫu")
                }
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(buildAiPackPromptTemplate()))
                        onShowMessage("Đã sao chép AI Prompt mẫu chuẩn LexiVactPackV1.")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Chép Prompt")
                }
            }
            TextButton(onClick = { showPromptPreview = !showPromptPreview }) {
                Text(if (showPromptPreview) "Ẩn nội dung Prompt mẫu" else "Xem nội dung Prompt mẫu")
            }
            if (showPromptPreview) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = buildAiPackPromptTemplate(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        // Targeted Study Sheets Export (Weak Vocab lapses >= 2 & Unresolved Errors -> CSV / PDF)
        SettingsSectionCard(title = "Xuất tờ ôn tập in giấy (CSV / PDF)", icon = Icons.Outlined.PictureAsPdf) {
            Text(
                text = "Xuất riêng danh sách từ hay quên (lapses >= 2) hoặc câu sổ lỗi chưa khắc phục ra CSV/PDF A4 để in giấy ôn gấp trước ngày thi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Từ hay quên (lapses >= 2): $weakVocabCount từ",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        weakVocabCsvLauncher.launch(sanitizeExportFileName("lexivact_tu_hay_quen", "csv"))
                    },
                    enabled = !isBusy && weakVocabCount > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Từ khó CSV")
                }
                Button(
                    onClick = {
                        weakVocabPdfLauncher.launch(sanitizeExportFileName("lexivact_tu_hay_quen", "pdf"))
                    },
                    enabled = !isBusy && weakVocabCount > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Từ khó PDF")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Sổ lỗi chưa khắc phục: $unresolvedErrorCount câu",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        errorsCsvLauncher.launch(sanitizeExportFileName("lexivact_so_loi_sai", "csv"))
                    },
                    enabled = !isBusy && unresolvedErrorCount > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sổ lỗi CSV")
                }
                Button(
                    onClick = {
                        errorsPdfLauncher.launch(sanitizeExportFileName("lexivact_so_loi_sai", "pdf"))
                    },
                    enabled = !isBusy && unresolvedErrorCount > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sổ lỗi PDF")
                }
            }
        }

        // Full backup / restore card
        SettingsSectionCard(title = "Sao lưu & Khôi phục toàn bộ", icon = Icons.Outlined.Backup) {
            Text(
                text = "Lưu toàn bộ hồ sơ, trạng thái SRS, tiến độ ngữ pháp/đọc hiểu, Sổ lỗi 1–3–7, lịch sử thi thử và thẻ tự tạo. Không bao giờ ghi đè dữ liệu gốc SEED.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        backupExportLauncher.launch(sanitizeExportFileName("lexivact_backup", "json"))
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sao lưu")
                }
                OutlinedButton(
                    onClick = {
                        backupRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Khôi phục")
                }
            }
        }
    }
}

// =====================================================================
// Tab 3: Gia sư AI (BYOK Gemini)
// =====================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeminiTutorTabContent(
    container: AppContainer,
    activeErrors: List<ErrorLogEntity>,
    defaultPhase: ExamPhase,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.extendedColors

    var savedApiKey by remember { mutableStateOf<String?>(null) }
    var keyInput by remember { mutableStateOf("") }
    var savedModel by remember { mutableStateOf(GeminiTutorClient.DEFAULT_MODEL) }
    var modelInput by remember { mutableStateOf(GeminiTutorClient.DEFAULT_MODEL) }
    var savedApiMode by remember { mutableStateOf(GeminiApiMode.GENERATE_CONTENT) }
    var showApiKey by rememberSaveable { mutableStateOf(false) }
    var isTestingKey by remember { mutableStateOf(false) }
    var keyStatusNote by remember { mutableStateOf<String?>(null) }
    var keyErrorNote by remember { mutableStateOf<String?>(null) }

    // Paper-exam Gemini Vision scanner state
    val context = LocalContext.current
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var selectedScanImage by remember { mutableStateOf<CompressedExamImage?>(null) }
    var isPreparingImage by remember { mutableStateOf(false) }
    var visionNote by rememberSaveable { mutableStateOf("") }
    var isScanningImage by remember { mutableStateOf(false) }
    var visionError by remember { mutableStateOf<String?>(null) }
    var visionResult by remember { mutableStateOf<ExamImageAnalysis?>(null) }
    val selectedVisionVocabIds = remember { mutableStateMapOf<String, Boolean>() }
    var isSavingVisionVocab by remember { mutableStateOf(false) }

    fun handlePickedImageUri(uri: Uri) {
        scope.launch {
            isPreparingImage = true
            visionError = null
            visionResult = null
            selectedVisionVocabIds.clear()
            val compressed = withContext(Dispatchers.IO) {
                ImageCompressionHelper.compressUriToBase64Jpeg(context, uri)
            }
            compressed
                .onSuccess { img ->
                    selectedScanImage = img
                }
                .onFailure { err ->
                    selectedScanImage = null
                    visionError = err.message ?: "Không thể xử lý ảnh đã chọn."
                }
            isPreparingImage = false
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) handlePickedImageUri(uri)
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            handlePickedImageUri(uri)
        }
    }

    // Passage analyzer state
    var pastedText by rememberSaveable { mutableStateOf("") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var analysisError by remember { mutableStateOf<String?>(null) }
    var analysisResult by remember { mutableStateOf<ExternalTextAnalysis?>(null) }
    val selectedVocabIds = remember { mutableStateMapOf<String, Boolean>() }
    var isSavingVocab by remember { mutableStateOf(false) }

    // Mistake drill generator state
    val topTrapTags = remember(activeErrors) { buildTopTrapTagsForDrill(activeErrors) }
    var drillPhaseName by rememberSaveable(defaultPhase) { mutableStateOf(defaultPhase.name) }
    var drillCount by rememberSaveable { mutableIntStateOf(6) }
    var isGeneratingDrill by remember { mutableStateOf(false) }
    var drillError by remember { mutableStateOf<String?>(null) }
    var drillSummaryText by remember { mutableStateOf<String?>(null) }
    var generatedQuestionIdsEncoded by rememberSaveable { mutableStateOf("") }
    var generatedDrillTitle by rememberSaveable { mutableStateOf("") }
    var isRunningInlineDrill by rememberSaveable { mutableStateOf(false) }

    val generatedQuestionIds = remember(generatedQuestionIdsEncoded) {
        if (generatedQuestionIdsEncoded.isBlank()) emptyList()
        else generatedQuestionIdsEncoded.split("\u001F").filter { it.isNotBlank() }
    }

    // Load encrypted key, model, and API mode lazily off the main thread; zero network calls.
    LaunchedEffect(Unit) {
        try {
            val (loaded, loadedModel, loadedApiMode) = withContext(Dispatchers.IO) {
                Triple(
                    container.secureKeyStore.loadApiKey(),
                    container.secureKeyStore.loadGeminiModel(),
                    container.secureKeyStore.loadGeminiApiMode()
                )
            }
            savedApiKey = loaded
            savedModel = loadedModel
            modelInput = loadedModel
            savedApiMode = loadedApiMode
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            keyErrorNote = "Không thể đọc khóa API đã lưu: ${e.message ?: "lỗi Keystore"}"
        }
    }

    val hasConfiguredKey = !savedApiKey.isNullOrBlank()
    val drillPhase = remember(drillPhaseName) {
        if (drillPhaseName == ExamPhase.THPTQG.name) ExamPhase.THPTQG else ExamPhase.VACT
    }

    if (isRunningInlineDrill && generatedQuestionIds.isNotEmpty()) {
        InlineAiDrillRunner(
            container = container,
            drillTitle = generatedDrillTitle.ifBlank { "Bài luyện AI (${generatedQuestionIds.size} câu)" },
            questionIds = generatedQuestionIds,
            hasApiKey = hasConfiguredKey,
            onExit = { isRunningInlineDrill = false }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Key management card
        SettingsSectionCard(title = "Khóa Gemini API (BYOK)", icon = Icons.Outlined.Key) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (hasConfiguredKey) ext.correctContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (hasConfiguredKey) {
                        "Đã cấu hình: ${maskApiKey(savedApiKey.orEmpty())} (mã hóa Android Keystore AES-256-GCM)"
                    } else {
                        "Chưa cấu hình — Ứng dụng hoạt động 100% offline, không gửi bất kỳ dữ liệu mạng nào."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasConfiguredKey) ext.onCorrectContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }

            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                label = { Text("Nhập Gemini API key mới") },
                singleLine = true,
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showApiKey = !showApiKey }) {
                        Icon(
                            imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showApiKey) "Ẩn khóa" else "Hiện khóa"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val toSave = keyInput.trim()
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    container.secureKeyStore.saveApiKey(toSave)
                                }
                                savedApiKey = toSave.ifEmpty { null }
                                keyInput = ""
                                keyErrorNote = null
                                keyStatusNote = if (toSave.isEmpty()) {
                                    "Đã xóa khóa API."
                                } else {
                                    "Đã lưu khóa API an toàn trên thiết bị."
                                }
                                onShowMessage(keyStatusNote.orEmpty())
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                keyStatusNote = null
                                keyErrorNote = "Không thể lưu khóa API: ${e.message ?: "lỗi Keystore"}"
                            }
                        }
                    },
                    enabled = keyInput.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Lưu khóa")
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    container.secureKeyStore.clearApiKey()
                                }
                                savedApiKey = null
                                keyInput = ""
                                keyStatusNote = "Đã xóa khóa API và quay về chế độ offline hoàn toàn."
                                keyErrorNote = null
                                onShowMessage(keyStatusNote.orEmpty())
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                keyStatusNote = null
                                keyErrorNote = "Không thể xóa khóa API: ${e.message ?: "lỗi Keystore"}"
                            }
                        }
                    },
                    enabled = hasConfiguredKey
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Xóa khóa", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Xóa")
                }
            }

            Text(
                text = "Chọn nhanh model Gemini gợi ý:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GeminiTutorClient.SUGGESTED_MODELS.forEach { preset ->
                    FilterChip(
                        selected = savedModel == preset.id,
                        onClick = {
                            scope.launch {
                                try {
                                    val normalized = withContext(Dispatchers.IO) {
                                        container.secureKeyStore.saveGeminiModel(preset.id)
                                    }
                                    savedModel = normalized
                                    modelInput = normalized
                                    keyErrorNote = null
                                    keyStatusNote = "Đã chọn model: $normalized (${preset.descriptionVi})"
                                    onShowMessage(keyStatusNote.orEmpty())
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (e: Exception) {
                                    keyErrorNote = e.message ?: "Không thể lưu model."
                                }
                            }
                        },
                        label = { Text(preset.labelVi) }
                    )
                }
            }

            OutlinedTextField(
                value = modelInput,
                onValueChange = { modelInput = it },
                label = { Text("Model Gemini (mặc định: ${GeminiTutorClient.DEFAULT_MODEL})") },
                supportingText = {
                    Text("Đang dùng: $savedModel — hỗ trợ dán dạng models/...")
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Chuẩn gọi Gemini API:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = savedApiMode == GeminiApiMode.GENERATE_CONTENT,
                    onClick = {
                        scope.launch {
                            val updated = withContext(Dispatchers.IO) {
                                container.secureKeyStore.saveGeminiApiMode(GeminiApiMode.GENERATE_CONTENT)
                            }
                            savedApiMode = updated
                            keyStatusNote = "Đang dùng chuẩn generateContent (mặc định)."
                        }
                    },
                    label = { Text("generateContent") }
                )
                FilterChip(
                    selected = savedApiMode == GeminiApiMode.INTERACTIONS,
                    onClick = {
                        scope.launch {
                            val updated = withContext(Dispatchers.IO) {
                                container.secureKeyStore.saveGeminiApiMode(GeminiApiMode.INTERACTIONS)
                            }
                            savedApiMode = updated
                            keyStatusNote = "Đã bật chuẩn Interactions API (/v1beta/interactions)."
                        }
                    },
                    label = { Text("Interactions API") }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            try {
                                val normalized = withContext(Dispatchers.IO) {
                                    container.secureKeyStore.saveGeminiModel(modelInput)
                                }
                                savedModel = normalized
                                modelInput = normalized
                                keyErrorNote = null
                                keyStatusNote = "Đã chuyển model Gemini sang: $normalized"
                                onShowMessage(keyStatusNote.orEmpty())
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: IllegalArgumentException) {
                                keyStatusNote = null
                                keyErrorNote = e.message ?: "Tên model Gemini không hợp lệ."
                            } catch (e: Exception) {
                                keyStatusNote = null
                                keyErrorNote = "Không thể lưu model Gemini: ${e.message ?: "lỗi lưu trữ"}"
                            }
                        }
                    },
                    enabled = modelInput.trim() != savedModel,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Lưu model")
                }

                TextButton(
                    onClick = {
                        scope.launch {
                            try {
                                val resetModel = withContext(Dispatchers.IO) {
                                    container.secureKeyStore.saveGeminiModel("")
                                }
                                savedModel = resetModel
                                modelInput = resetModel
                                keyErrorNote = null
                                keyStatusNote = "Đã đặt lại model mặc định: $resetModel"
                                onShowMessage(keyStatusNote.orEmpty())
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                keyStatusNote = null
                                keyErrorNote = "Không thể đặt lại model: ${e.message ?: "lỗi lưu trữ"}"
                            }
                        }
                    },
                    enabled = savedModel != GeminiTutorClient.DEFAULT_MODEL ||
                        modelInput.trim() != GeminiTutorClient.DEFAULT_MODEL
                ) {
                    Text("Mặc định")
                }
            }

            OutlinedButton(
                onClick = {
                    val activeKey = savedApiKey.orEmpty()
                    if (activeKey.isBlank()) return@OutlinedButton
                    isTestingKey = true
                    keyStatusNote = null
                    keyErrorNote = null
                    scope.launch {
                        container.geminiTutorClient.explainMistake(
                            apiKey = activeKey,
                            questionPrompt = "The number of students ___ rising.",
                            options = listOf("is", "are", "were", "be"),
                            correctIndex = 0,
                            chosenIndex = 1,
                            trapTag = "SUBJECT_VERB_AGREEMENT"
                        ).onSuccess {
                            keyStatusNote = "Kết nối Gemini API thành công! (model: $savedModel)"
                        }.onFailure { err ->
                            keyErrorNote = err.message ?: "Kiểm tra kết nối thất bại."
                        }
                        isTestingKey = false
                    }
                },
                enabled = hasConfiguredKey && !isTestingKey,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isTestingKey) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Đang kiểm tra...")
                } else {
                    Text("Kiểm tra kết nối Gemini")
                }
            }

            if (keyStatusNote != null) {
                Text(
                    text = keyStatusNote.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.correct
                )
            }
            if (keyErrorNote != null) {
                Text(
                    text = keyErrorNote.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.error
                )
            }
        }

        // Paper-exam photo scanner (Gemini Vision)
        SettingsSectionCard(title = "Quét ảnh đề giấy (Gemini Vision)", icon = Icons.Outlined.DocumentScanner) {
            Text(
                text = "Chụp trang đề giấy hoặc chọn ảnh từ máy để Gia sư AI giải thích câu sai và trích xuất từ vựng lưu thẳng vào SRS.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        try {
                            val uri = ImageCompressionHelper.createTempCameraImageUri(context)
                            pendingCameraUri = uri
                            cameraCaptureLauncher.launch(uri)
                        } catch (e: Exception) {
                            visionError = "Không thể mở Camera: ${e.message ?: "lỗi thiết bị"}"
                        }
                    },
                    enabled = !isPreparingImage && !isScanningImage,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chụp ảnh")
                }

                OutlinedButton(
                    onClick = { galleryPickerLauncher.launch("image/*") },
                    enabled = !isPreparingImage && !isScanningImage,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chọn ảnh")
                }
            }

            if (isPreparingImage) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("Đang tối ưu kích thước ảnh...", style = MaterialTheme.typography.bodySmall)
                }
            }

            val img = selectedScanImage
            if (img != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.correctContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Đã sẵn sàng ảnh JPEG (${img.width}×${img.height}px • ${img.byteSize / 1024} KB)",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.onCorrectContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                selectedScanImage = null
                                visionResult = null
                                visionError = null
                                selectedVisionVocabIds.clear()
                            }
                        ) {
                            Text("Xóa")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = visionNote,
                onValueChange = { visionNote = it },
                label = { Text("Ghi chú thêm (tùy chọn)") },
                placeholder = { Text("Ví dụ: Giải thích câu 14, mình chọn nhầm B") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val activeKey = savedApiKey.orEmpty()
                    val readyImg = selectedScanImage ?: return@Button
                    if (activeKey.isBlank()) return@Button
                    isScanningImage = true
                    visionError = null
                    visionResult = null
                    selectedVisionVocabIds.clear()
                    scope.launch {
                        container.geminiTutorClient.analyzeExamImage(
                            apiKey = activeKey,
                            imageBase64 = readyImg.base64,
                            mimeType = readyImg.mimeType,
                            userNote = visionNote
                        ).onSuccess { parsed ->
                            visionResult = parsed
                            parsed.extractedVocab.forEach { dto ->
                                selectedVisionVocabIds[dto.id] = true
                            }
                        }.onFailure { err ->
                            visionError = err.message ?: "Không thể phân tích ảnh đề."
                        }
                        isScanningImage = false
                    }
                },
                enabled = hasConfiguredKey && selectedScanImage != null && !isScanningImage && !isPreparingImage,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isScanningImage) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = contentColorForBackground(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Đang đọc & giải thích ảnh...")
                } else {
                    Text(
                        if (!hasConfiguredKey) "Cần lưu API key trước"
                        else if (selectedScanImage == null) "Chọn hoặc chụp ảnh đề giấy"
                        else "Giải thích ảnh đề & bóc từ vào SRS"
                    )
                }
            }

            if (visionError != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = visionError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            val scanned = visionResult
            if (scanned != null) {
                if (scanned.transcribedExcerpt.isNotBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Nội dung đọc được từ ảnh",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = scanned.transcribedExcerpt,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Giải thích chi tiết",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = scanned.explanationVi,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (scanned.keyTakeawayVi.isNotBlank()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f))
                            Text(
                                text = "Mẹo ghi nhớ: ${scanned.keyTakeawayVi}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                if (scanned.extractedVocab.isNotEmpty()) {
                    Text(
                        text = "Từ vựng trích xuất từ đề giấy (${scanned.extractedVocab.size}):",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                    scanned.extractedVocab.forEach { dto ->
                        val checked = selectedVisionVocabIds[dto.id] == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedVisionVocabIds[dto.id] = !checked }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { selectedVisionVocabIds[dto.id] = it }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${dto.word} (${dto.pos}) ${dto.ipa}".trim(),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = "${dto.meaningVi} • ${dto.clozeSentence}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val pickedDtos = scanned.extractedVocab.filter { selectedVisionVocabIds[it.id] == true }
                    Button(
                        onClick = {
                            if (pickedDtos.isEmpty() || isSavingVisionVocab) return@Button
                            isSavingVisionVocab = true
                            scope.launch {
                                try {
                                    var savedCount = 0
                                    for (dto in pickedDtos) {
                                        container.studyRepository.saveVocabFromDto(dto, source = ContentSources.AI)
                                        savedCount++
                                    }
                                    onShowMessage("Đã lưu $savedCount từ từ ảnh đề giấy vào hàng đợi SRS!")
                                } finally {
                                    isSavingVisionVocab = false
                                }
                            }
                        },
                        enabled = pickedDtos.isNotEmpty() && !isSavingVisionVocab,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (isSavingVisionVocab) "Đang lưu..."
                            else "Lưu ${pickedDtos.size} từ đã chọn vào SRS"
                        )
                    }
                }
            }
        }

        // External text analyzer
        SettingsSectionCard(title = "Phân tích đoạn văn / câu hỏi ngoài", icon = Icons.Outlined.AutoAwesome) {
            OutlinedTextField(
                value = pastedText,
                onValueChange = { pastedText = it },
                label = { Text("Dán đoạn văn hoặc câu hỏi tiếng Anh") },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val activeKey = savedApiKey.orEmpty()
                    if (activeKey.isBlank()) return@Button
                    isAnalyzing = true
                    analysisError = null
                    analysisResult = null
                    selectedVocabIds.clear()
                    scope.launch {
                        container.geminiTutorClient.analyzeExternalText(
                            apiKey = activeKey,
                            pastedText = pastedText
                        ).onSuccess { result ->
                            analysisResult = result
                            result.extractedVocab.forEach { dto ->
                                selectedVocabIds[dto.id] = true
                            }
                        }.onFailure { err ->
                            analysisError = err.message ?: "Không thể phân tích văn bản."
                        }
                        isAnalyzing = false
                    }
                },
                enabled = hasConfiguredKey && pastedText.isNotBlank() && !isAnalyzing,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isAnalyzing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = contentColorForBackground(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Đang phân tích...")
                } else {
                    Text(if (hasConfiguredKey) "Phân tích & trích xuất từ B2–C1" else "Cần lưu API key trước")
                }
            }

            if (analysisError != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = analysisError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            val result = analysisResult
            if (result != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Tóm tắt ý chính",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = result.summaryVi,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                if (result.sentenceBreakdowns.isNotEmpty()) {
                    Text(
                        text = "Phân tích cấu trúc câu",
                        style = MaterialTheme.typography.labelLarge
                    )
                    result.sentenceBreakdowns.forEach { breakdown ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = breakdown.sentence,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = breakdown.structureVi,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (breakdown.keyVocabularyNoteVi.isNotBlank()) {
                                    Text(
                                        text = "Từ khóa: ${breakdown.keyVocabularyNoteVi}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                if (result.extractedVocab.isNotEmpty()) {
                    Text(
                        text = "Chọn từ B2–C1 để lưu vào SRS",
                        style = MaterialTheme.typography.labelLarge
                    )
                    result.extractedVocab.forEach { dto ->
                        val checked = selectedVocabIds[dto.id] ?: false
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedVocabIds[dto.id] = !checked }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { selectedVocabIds[dto.id] = it }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${dto.word} (${dto.pos}) ${dto.ipa}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = "${dto.meaningVi} • ${dto.cefrLevel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val chosenList = result.extractedVocab.filter { selectedVocabIds[it.id] == true }
                    Button(
                        onClick = {
                            if (chosenList.isEmpty()) return@Button
                            isSavingVocab = true
                            analysisError = null
                            scope.launch {
                                try {
                                    val saved = container.studyRepository.saveAiExtractedVocab(chosenList)
                                    onShowMessage("Đã lưu ${saved.size} từ vào kho SRS.")
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (e: Exception) {
                                    analysisError = "Không thể lưu từ vựng vào kho SRS: ${e.message ?: "lỗi cơ sở dữ liệu"}"
                                } finally {
                                    isSavingVocab = false
                                }
                            }
                        },
                        enabled = chosenList.isNotEmpty() && !isSavingVocab,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Lưu các từ đã chọn vào SRS (${chosenList.size})")
                    }
                }
            }
        }

        // Mistake drill generator
        SettingsSectionCard(title = "Tạo bài luyện từ Sổ lỗi (Top 3 bẫy)", icon = Icons.Outlined.AutoAwesome) {
            if (topTrapTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    topTrapTags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ext.warningContainer
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = ext.onWarningContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Hiện chưa có bẫy chưa khắc phục trong Sổ lỗi — AI sẽ tạo bài luyện tổng hợp.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = drillPhase == ExamPhase.VACT,
                    onClick = { drillPhaseName = ExamPhase.VACT.name },
                    label = { Text("V-ACT") }
                )
                FilterChip(
                    selected = drillPhase == ExamPhase.THPTQG,
                    onClick = { drillPhaseName = ExamPhase.THPTQG.name },
                    label = { Text("THPTQG") }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(6, 8, 10).forEach { countOpt ->
                    FilterChip(
                        selected = drillCount == countOpt,
                        onClick = { drillCount = countOpt },
                        label = { Text("$countOpt câu") }
                    )
                }
            }

            Button(
                onClick = {
                    val activeKey = savedApiKey.orEmpty()
                    if (activeKey.isBlank()) return@Button
                    isGeneratingDrill = true
                    drillError = null
                    drillSummaryText = null
                    scope.launch {
                        container.geminiTutorClient.generateMistakeDrill(
                            apiKey = activeKey,
                            topTrapTags = topTrapTags,
                            phase = drillPhase,
                            count = drillCount
                        ).onSuccess { pack ->
                            try {
                                val summary = container.studyRepository.saveAiGeneratedPack(pack)
                                val msg = "Đã tạo & lưu '${summary.title}' (${summary.questionsImported} câu hỏi AI)."
                                drillSummaryText = msg
                                generatedDrillTitle = summary.title
                                generatedQuestionIdsEncoded = summary.savedQuestionIds.joinToString("\u001F")
                                onShowMessage(msg)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                drillError = "Không thể lưu bài luyện AI: ${e.message ?: "lỗi cơ sở dữ liệu"}"
                            }
                        }.onFailure { err ->
                            drillError = err.message ?: "Không thể sinh đề luyện AI."
                        }
                        isGeneratingDrill = false
                    }
                },
                enabled = hasConfiguredKey && !isGeneratingDrill,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isGeneratingDrill) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = contentColorForBackground(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Đang sinh câu hỏi...")
                } else {
                    Text(if (hasConfiguredKey) "Tạo bài luyện $drillCount câu (AI)" else "Cần lưu API key trước")
                }
            }

            if (drillError != null) {
                Text(
                    text = drillError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.error
                )
            }
            if (drillSummaryText != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.correctContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = drillSummaryText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.onCorrectContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            if (generatedQuestionIds.isNotEmpty()) {
                Button(
                    onClick = { isRunningInlineDrill = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Luyện ngay ${generatedQuestionIds.size} câu vừa sinh")
                }
            }
        }
    }
}

@Composable
private fun InlineAiDrillRunner(
    container: AppContainer,
    drillTitle: String,
    questionIds: List<String>,
    hasApiKey: Boolean,
    onExit: () -> Unit
) {
    BackHandler(enabled = true) {
        onExit()
    }
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.extendedColors

    var isLoading by remember(questionIds) { mutableStateOf(true) }
    var questions by remember(questionIds) { mutableStateOf<List<QuestionEntity>>(emptyList()) }
    var passagesById by remember(questionIds) { mutableStateOf<Map<String, ReadingPassageEntity>>(emptyMap()) }

    var currentIndex by rememberSaveable(questionIds) { mutableIntStateOf(0) }
    var selectedOption by rememberSaveable(questionIds) { mutableStateOf<Int?>(null) }
    var isSubmitted by rememberSaveable(questionIds) { mutableStateOf(false) }
    var savedToError by rememberSaveable(questionIds) { mutableStateOf(false) }
    var correctCount by rememberSaveable(questionIds) { mutableIntStateOf(0) }
    var wrongLoggedCount by rememberSaveable(questionIds) { mutableIntStateOf(0) }
    var finished by rememberSaveable(questionIds) { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val aiExplanations = remember(questionIds) { mutableStateMapOf<String, String>() }
    val aiErrors = remember(questionIds) { mutableStateMapOf<String, String>() }
    var aiLoadingQuestionId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(questionIds) {
        isLoading = true
        try {
            val loadedMap = container.studyRepository.getQuestionsByIds(questionIds).associateBy { it.id }
            val ordered = questionIds.mapNotNull { loadedMap[it] }
            questions = ordered
            val passageIds = ordered.mapNotNull { it.passageId }.distinct()
            val pMap = mutableMapOf<String, ReadingPassageEntity>()
            for (pid in passageIds) {
                container.studyRepository.getReadingPassageDetail(pid)?.passage?.let { pMap[pid] = it }
            }
            passagesById = pMap
        } finally {
            isLoading = false
        }
    }

    val currentQuestion = questions.getOrNull(currentIndex)

    fun submitAnswer() {
        val q = currentQuestion ?: return
        val chosen = selectedOption ?: return
        if (isSubmitted || isSubmitting) return
        isSubmitting = true
        scope.launch {
            try {
                val outcome = container.studyRepository.recordQuestionAnswer(
                    question = q,
                    selectedOptionIndex = chosen,
                    markGrammarBlockDone = false
                )
                isSubmitted = true
                if (outcome.isCorrect) {
                    correctCount++
                    savedToError = false
                } else {
                    savedToError = outcome.errorLogUpdated != null
                    if (savedToError) wrongLoggedCount++
                }
            } finally {
                isSubmitting = false
            }
        }
    }

    fun requestAiExplanation(q: QuestionEntity) {
        val chosen = selectedOption ?: return
        val options = try {
            PackValidator.json.decodeFromString<List<String>>(q.optionsJson)
        } catch (_: Exception) {
            emptyList()
        }
        if (options.size != 4) return
        aiLoadingQuestionId = q.id
        aiErrors.remove(q.id)
        scope.launch {
            try {
                val apiKey = try {
                    withContext(Dispatchers.IO) {
                        container.secureKeyStore.loadApiKey()?.takeIf { it.isNotBlank() }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    null
                }
                if (apiKey == null) {
                    aiErrors[q.id] = "Chưa cấu hình Gemini API key trong tab Kho & AI."
                    return@launch
                }
                container.geminiTutorClient.explainMistake(
                    apiKey = apiKey,
                    questionPrompt = q.prompt,
                    options = options,
                    correctIndex = q.correctIndex,
                    chosenIndex = chosen,
                    trapTag = q.trapTag
                ).onSuccess { text ->
                    aiExplanations[q.id] = text
                }.onFailure { err ->
                    aiErrors[q.id] = err.message ?: "Không thể lấy giải thích từ Gia sư AI."
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                aiLoadingQuestionId = null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onExit) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Quay lại",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Quay lại")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = drillTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (questions.isNotEmpty() && !finished) {
                    Text(
                        text = "Câu ${currentIndex + 1}/${questions.size} • Đúng $correctCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (questions.isNotEmpty() && !finished) {
            LinearProgressIndicator(
                progress = { ((currentIndex + 1).toFloat() / questions.size.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }

        when {
            isLoading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            questions.isEmpty() -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Không tìm thấy câu hỏi AI đã lưu.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            finished -> {
                val pct = if (questions.isEmpty()) 0 else ((correctCount * 100f) / questions.size).roundToInt()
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
                            text = "Hoàn thành bài luyện AI!",
                            style = MaterialTheme.typography.titleMedium,
                            color = ext.correct
                        )
                        Text(
                            text = "Kết quả: $correctCount/${questions.size} câu đúng ($pct%).",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (wrongLoggedCount > 0) {
                            Text(
                                text = "Đã lưu $wrongLoggedCount câu sai vào Sổ lỗi 1–3–7 để ôn lại.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.warning
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    currentIndex = 0
                                    selectedOption = null
                                    isSubmitted = false
                                    savedToError = false
                                    correctCount = 0
                                    wrongLoggedCount = 0
                                    finished = false
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Luyện lại")
                            }
                            Button(
                                onClick = onExit,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Xong")
                            }
                        }
                    }
                }
            }

            currentQuestion != null -> {
                QuestionCardView(
                    question = currentQuestion,
                    selectedIndex = selectedOption,
                    isSubmitted = isSubmitted,
                    onSelectOption = { idx ->
                        if (!isSubmitted) selectedOption = idx
                    },
                    linkedPassage = currentQuestion.passageId?.let { passagesById[it] },
                    questionNumber = currentIndex + 1,
                    totalQuestions = questions.size,
                    showExplanations = isSubmitted,
                    showSavedToErrorBadge = isSubmitted && savedToError,
                    showAiTutorButton = isSubmitted && hasApiKey,
                    aiTutorLoading = aiLoadingQuestionId == currentQuestion.id,
                    aiTutorExplanation = aiExplanations[currentQuestion.id],
                    aiTutorError = aiErrors[currentQuestion.id],
                    onRequestAiExplanation = { requestAiExplanation(currentQuestion) }
                )

                if (!isSubmitted) {
                    Button(
                        onClick = { submitAnswer() },
                        enabled = selectedOption != null && !isSubmitting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Kiểm tra đáp án")
                    }
                } else {
                    val isLast = currentIndex >= questions.lastIndex
                    Button(
                        onClick = {
                            if (isLast) {
                                finished = true
                            } else {
                                currentIndex++
                                selectedOption = null
                                isSubmitted = false
                                savedToError = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isLast) "Xem tổng kết" else "Câu tiếp theo")
                        if (!isLast) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// =====================================================================
// Tab 4: Từ vựng của tôi (Live Search + TTS)
// =====================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VocabBrowserTabContent(
    container: AppContainer,
    ttsStatus: TtsStatus,
    onOpenTtsSettings: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sourceFilter by rememberSaveable { mutableStateOf("ALL") }

    var showEditorDialog by remember { mutableStateOf(false) }
    var editingVocabItem by remember { mutableStateOf<VocabItemEntity?>(null) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var isSavingVocab by remember { mutableStateOf(false) }
    var deletingVocabItem by remember { mutableStateOf<VocabItemEntity?>(null) }

    val trimmedQuery = searchQuery.trim()
    val searchFlow = remember(container.studyRepository, trimmedQuery) {
        container.studyRepository.searchVocab(trimmedQuery)
    }
    val rawResults by searchFlow.collectAsState(initial = emptyList())
    val filtered = remember(rawResults, sourceFilter) {
        if (sourceFilter == "ALL") rawResults
        else rawResults.filter { it.source == sourceFilter }
    }

    if (showEditorDialog) {
        VocabEditorDialog(
            initialItem = editingVocabItem,
            errorMessage = editorError,
            isSaving = isSavingVocab,
            onDismiss = {
                showEditorDialog = false
                editingVocabItem = null
                editorError = null
            },
            onSave = { input ->
                isSavingVocab = true
                editorError = null
                scope.launch {
                    val res = container.studyRepository.saveManualVocab(input)
                    isSavingVocab = false
                    res.onSuccess { saved ->
                        showEditorDialog = false
                        editingVocabItem = null
                        onShowMessage(
                            if (input.id == null) "Đã thêm từ \"${saved.word}\" vào kho từ!"
                            else "Đã cập nhật thẻ \"${saved.word}\"."
                        )
                    }.onFailure { err ->
                        editorError = err.message ?: "Không thể lưu từ vựng."
                    }
                }
            }
        )
    }

    val pendingDelete = deletingVocabItem
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingVocabItem = null },
            title = { Text("Xóa thẻ từ vựng?") },
            text = {
                Text(
                    "Bạn có chắc muốn xóa \"${pendingDelete.word} (${pendingDelete.pos})\" cùng tiến độ SRS của thẻ này không?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = pendingDelete
                        deletingVocabItem = null
                        scope.launch {
                            val removed = container.studyRepository.deleteVocabItem(target.id)
                            if (removed) {
                                onShowMessage("Đã xóa từ \"${target.word}\".")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Xóa")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingVocabItem = null }) {
                    Text("Hủy")
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Tìm từ, nghĩa hoặc chủ đề") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Outlined.Clear, contentDescription = "Xóa tìm kiếm")
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        editingVocabItem = null
                        editorError = null
                        showEditorDialog = true
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Thêm")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    "ALL" to "Tất cả",
                    ContentSources.SEED to "Gốc",
                    ContentSources.READING to "Bài đọc",
                    ContentSources.CUSTOM to "CSV/Tự thêm",
                    ContentSources.AI to "AI"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = sourceFilter == key,
                        onClick = { sourceFilter = key },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Hiển thị ${filtered.size} từ vựng",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (ttsStatus == TtsStatus.MISSING_VOICE) {
                    TextButton(onClick = onOpenTtsSettings) {
                        Text("Tải giọng TTS EN")
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (searchQuery.isBlank()) {
                        "Kho từ hiện chưa có mục nào khớp bộ lọc."
                    } else {
                        "Không tìm thấy từ vựng khớp '$searchQuery'."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    VocabBrowserItemCard(
                        item = item,
                        ttsReady = ttsStatus == TtsStatus.READY,
                        onSpeak = { slow -> container.ttsManager.speak(item.word, slow = slow) },
                        onEdit = {
                            editingVocabItem = item
                            editorError = null
                            showEditorDialog = true
                        },
                        onDelete = { deletingVocabItem = item }
                    )
                }
            }
        }
    }
}

@Composable
private fun VocabBrowserItemCard(
    item: VocabItemEntity,
    ttsReady: Boolean,
    onSpeak: (slow: Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.word,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "(${item.pos})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.ipa.isNotBlank()) {
                        Text(
                            text = item.ipa,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { onSpeak(true) },
                        enabled = ttsReady,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("0.75x", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(
                        onClick = { onSpeak(false) },
                        enabled = ttsReady
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = "Nghe phát âm ${item.word}",
                            tint = if (ttsReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }

            Text(
                text = item.meaningVi,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = item.clozeSentence,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallMetaChip(text = item.cefrLevel)
                    SmallMetaChip(text = item.theme)
                    SmallMetaChip(
                        text = when (item.source) {
                            ContentSources.SEED -> "Gốc"
                            ContentSources.READING -> "Bài đọc"
                            ContentSources.AI -> "AI"
                            else -> "Tự thêm"
                        }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Sửa ${item.word}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Xóa ${item.word}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallMetaChip(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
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
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingsActionRow(
    label: String,
    value: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onClick) {
            Text(actionLabel)
        }
    }
}
