package com.lexivact.app.ui.errorlog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lexivact.app.AppContainer
import com.lexivact.app.data.local.ContentSources
import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.ui.grammar.QuestionCardView
import com.lexivact.app.ui.theme.extendedColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

// =====================================================================
// Pure JVM-testable Error Notebook helpers
// =====================================================================

internal enum class ErrorNotebookTab(val label: String) {
    DUE("Đến hạn"),
    ACTIVE("Chưa xong"),
    RESOLVED("Đã khắc phục")
}

internal fun computeTopTrapTags(
    errors: List<ErrorLogEntity>,
    limit: Int = 3
): List<String> {
    if (limit <= 0) return emptyList()
    val unresolved = errors.filter { !it.resolved && it.trapTag.isNotBlank() }
    if (unresolved.isEmpty()) return emptyList()

    return unresolved
        .groupBy { it.trapTag }
        .entries
        .sortedWith(
            compareByDescending<Map.Entry<String, List<ErrorLogEntity>>> { entry ->
                entry.value.sumOf { it.wrongCount.coerceAtLeast(1) }
            }
                .thenByDescending { it.value.size }
                .thenBy { it.key }
        )
        .take(limit)
        .map { it.key }
}

internal fun filterErrorItems(
    errors: List<ErrorLogEntity>,
    tab: ErrorNotebookTab,
    selectedTrapTag: String?,
    todayEpochDay: Long
): List<ErrorLogEntity> {
    val byTab = when (tab) {
        ErrorNotebookTab.DUE -> errors.filter { !it.resolved && it.nextReviewEpochDay <= todayEpochDay }
        ErrorNotebookTab.ACTIVE -> errors.filter { !it.resolved }
        ErrorNotebookTab.RESOLVED -> errors.filter { it.resolved }
    }
    val byTrap = if (selectedTrapTag.isNullOrBlank()) {
        byTab
    } else {
        byTab.filter { it.trapTag == selectedTrapTag }
    }
    return byTrap.sortedWith(
        compareBy<ErrorLogEntity> { it.nextReviewEpochDay }
            .thenByDescending { it.wrongCount }
            .thenBy { it.questionId }
    )
}

internal fun describeErrorStage(stage: Int, resolved: Boolean): String {
    if (resolved || stage >= 3) return "3/3 • Đã khắc phục"
    return when {
        stage <= 0 -> "0/3 • Hẹn +1 ngày"
        stage == 1 -> "1/3 • Hẹn +3 ngày"
        else -> "2/3 • Hẹn +7 ngày"
    }
}

internal fun resolveEffectiveTrapFilter(
    tab: ErrorNotebookTab,
    selectedTrapTag: String,
    activeTrapTags: Set<String>
): String? {
    if (tab == ErrorNotebookTab.RESOLVED) return null
    val trimmed = selectedTrapTag.trim()
    if (trimmed.isEmpty() || trimmed !in activeTrapTags) return null
    return trimmed
}

internal fun formatReviewOutcomeMessage(
    stage: Int,
    resolved: Boolean,
    isCorrect: Boolean
): String = when {
    resolved -> "Đã khắc phục hoàn toàn (3/3)! Câu hỏi sẽ rời khỏi hàng đợi đến hạn."
    isCorrect -> "Lên mức ${describeErrorStage(stage, false)}"
    else -> "Quay về mức 0/3 • Hẹn ôn lại sau 1 ngày."
}

internal fun describeDueStatus(error: ErrorLogEntity, todayEpochDay: Long): String {
    if (error.resolved) return "Đã khắc phục"
    val diff = error.nextReviewEpochDay - todayEpochDay
    return when {
        diff < 0 -> "Quá hạn ${-diff} ngày"
        diff == 0L -> "Đến hạn hôm nay"
        else -> "Còn $diff ngày"
    }
}

private fun friendlyErrorTrapLabel(trapTag: String): String = when (trapTag.uppercase()) {
    "SUBJECT_VERB_AGREEMENT" -> "Hòa hợp S–V"
    "WORD_FORM" -> "Từ loại"
    "COLLOCATION" -> "Cụm từ cố định"
    "TENSE_SEQUENCE" -> "Phối thì"
    "LOGIC_FLIP" -> "Đảo logic câu"
    "NEGATION_FLIP" -> "Bẫy phủ định"
    "MODAL_SHIFT" -> "Động từ khuyết thiếu"
    "PASSIVE_ACTIVE" -> "Chủ động ↔ Bị động"
    "DISCOURSE_COHESION" -> "Liên kết mạch văn"
    "QUANTIFIER" -> "Lượng từ"
    "PREPOSITION" -> "Giới từ"
    "RELATIVE_CLAUSE" -> "Mệnh đề quan hệ"
    "CONJUNCTION" -> "Liên từ"
    "VOCAB_IN_CONTEXT" -> "Nghĩa từ ngữ cảnh"
    "PARAPHRASE" -> "Paraphrase"
    "INFERENCE" -> "Suy luận"
    "MAIN_IDEA" -> "Ý chính"
    "DETAIL" -> "Chi tiết"
    else -> trapTag
}

// =====================================================================
// Error Notebook Screen (1–3–7 spaced review)
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ErrorNotebookScreen(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val repository = container.studyRepository
    val coroutineScope = rememberCoroutineScope()
    val allErrors by repository.observeAllErrors().collectAsState(initial = emptyList())
    val todayEpochDay = remember { LocalDate.now(ZoneId.systemDefault()).toEpochDay() }

    var hasApiKey by remember { mutableStateOf(false) }
    var currentPhase by remember { mutableStateOf(ExamPhase.VACT) }

    // Filter state
    var selectedTabName by rememberSaveable { mutableStateOf(ErrorNotebookTab.DUE.name) }
    val selectedTab = ErrorNotebookTab.entries.firstOrNull { it.name == selectedTabName }
        ?: ErrorNotebookTab.DUE
    var selectedTrapTag by rememberSaveable { mutableStateOf("") }

    // Question & linked passage cache
    var questionsById by remember { mutableStateOf<Map<String, QuestionEntity>>(emptyMap()) }
    var passagesById by remember { mutableStateOf<Map<String, ReadingPassageEntity>>(emptyMap()) }

    // Active re-drill queue (snapshot IDs survive Room live updates & Dark Mode toggles)
    var isRedrilling by rememberSaveable { mutableStateOf(false) }
    var isAiPracticeMode by rememberSaveable { mutableStateOf(false) }
    var queueIdsEncoded by rememberSaveable { mutableStateOf("") }
    var redrillIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedOption by rememberSaveable { mutableIntStateOf(-1) }
    var isSubmitted by rememberSaveable { mutableStateOf(false) }
    var sessionDone by rememberSaveable { mutableStateOf(false) }
    var sessionCorrect by rememberSaveable { mutableIntStateOf(0) }
    var sessionWrong by rememberSaveable { mutableIntStateOf(0) }
    var sessionResolved by rememberSaveable { mutableIntStateOf(0) }
    var lastOutcomeMessage by rememberSaveable { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    // AI mistake drill generation state
    var aiGenerating by remember { mutableStateOf(false) }
    var aiGenerateError by remember { mutableStateOf<String?>(null) }
    var aiGeneratedSuccessCount by rememberSaveable { mutableIntStateOf(0) }
    var aiGeneratedQuestionIdsEncoded by rememberSaveable { mutableStateOf("") }

    // Per-question AI tutor explanations inside re-drill
    val aiExplanations = remember { mutableStateMapOf<String, String>() }
    val aiErrors = remember { mutableStateMapOf<String, String>() }
    var aiLoadingQuestionId by remember { mutableStateOf<String?>(null) }

    val queueIds = remember(queueIdsEncoded) {
        if (queueIdsEncoded.isBlank()) emptyList() else queueIdsEncoded.split("\u001F").filter { it.isNotEmpty() }
    }
    val aiGeneratedIds = remember(aiGeneratedQuestionIdsEncoded) {
        if (aiGeneratedQuestionIdsEncoded.isBlank()) {
            emptyList()
        } else {
            aiGeneratedQuestionIdsEncoded.split("\u001F").filter { it.isNotEmpty() }
        }
    }

    LaunchedEffect(Unit) {
        hasApiKey = withContext(Dispatchers.IO) {
            !container.secureKeyStore.loadApiKey().isNullOrBlank()
        }
        val profile = repository.getProfile()
        currentPhase = ExamPhase.entries.firstOrNull { it.name == profile.currentPhase } ?: ExamPhase.VACT
    }

    LaunchedEffect(allErrors, queueIdsEncoded, aiGeneratedQuestionIdsEncoded) {
        val neededIds = (allErrors.map { it.questionId } + queueIds + aiGeneratedIds).distinct()
        if (neededIds.isEmpty()) return@LaunchedEffect
        val fetched = repository.getQuestionsByIds(neededIds)
        val merged = questionsById.toMutableMap()
        fetched.forEach { merged[it.id] = it }
        questionsById = merged

        val passageIds = fetched.mapNotNull { it.passageId }.filter { it.isNotBlank() }.distinct()
            .filter { it !in passagesById }
        if (passageIds.isNotEmpty()) {
            val loadedPassages = passagesById.toMutableMap()
            for (pId in passageIds) {
                repository.getReadingPassageDetail(pId)?.passage?.let { loadedPassages[pId] = it }
            }
            passagesById = loadedPassages
        }
    }

    val activeErrors = remember(allErrors) { allErrors.filter { !it.resolved } }
    val dueCount = remember(activeErrors, todayEpochDay) {
        activeErrors.count { it.nextReviewEpochDay <= todayEpochDay }
    }
    val resolvedCount = remember(allErrors) { allErrors.count { it.resolved } }
    val topTrapTags = remember(activeErrors) { computeTopTrapTags(activeErrors, limit = 3) }
    val trapCounts = remember(activeErrors) {
        activeErrors.groupingBy { it.trapTag }.eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    }

    LaunchedEffect(trapCounts, selectedTrapTag) {
        if (selectedTrapTag.isNotEmpty() && trapCounts.none { it.key == selectedTrapTag }) {
            selectedTrapTag = ""
        }
    }

    val filteredErrors = remember(allErrors, selectedTab, selectedTrapTag, trapCounts, todayEpochDay) {
        val activeTagSet = trapCounts.mapTo(HashSet()) { it.key }
        filterErrorItems(
            errors = allErrors,
            tab = selectedTab,
            selectedTrapTag = resolveEffectiveTrapFilter(selectedTab, selectedTrapTag, activeTagSet),
            todayEpochDay = todayEpochDay
        )
    }

    fun startRedrill(ids: List<String>, aiPractice: Boolean) {
        if (ids.isEmpty()) return
        queueIdsEncoded = ids.joinToString("\u001F")
        redrillIndex = 0
        selectedOption = -1
        isSubmitted = false
        sessionDone = false
        sessionCorrect = 0
        sessionWrong = 0
        sessionResolved = 0
        lastOutcomeMessage = ""
        isAiPracticeMode = aiPractice
        isRedrilling = true
    }

    fun exitRedrill() {
        isRedrilling = false
        isAiPracticeMode = false
        sessionDone = false
        lastOutcomeMessage = ""
    }

    val currentQuestionId = queueIds.getOrNull(redrillIndex)
    val currentQuestion = currentQuestionId?.let { questionsById[it] }
    val currentErrorEntity = remember(allErrors, currentQuestionId) {
        allErrors.firstOrNull { it.questionId == currentQuestionId }
    }

    fun submitCurrentReview() {
        val q = currentQuestion ?: return
        if (selectedOption !in 0..3 || isSubmitted || isSubmitting) return
        val chosen = selectedOption
        val isCorrect = chosen == q.correctIndex
        isSubmitting = true

        coroutineScope.launch {
            if (isAiPracticeMode) {
                repository.recordQuestionAnswer(
                    question = q,
                    selectedOptionIndex = chosen,
                    markGrammarBlockDone = false
                )
                lastOutcomeMessage = if (isCorrect) {
                    "Chính xác! Câu luyện AI đã ghi nhận."
                } else {
                    "Chưa đúng — câu này đã được lưu vào Sổ lỗi 1–3–7."
                }
            } else {
                val updated = repository.recordErrorReview(
                    questionId = q.id,
                    selectedOptionIndex = chosen,
                    isCorrect = isCorrect
                )
                if (updated != null) {
                    if (updated.resolved) {
                        sessionResolved++
                    }
                    lastOutcomeMessage = formatReviewOutcomeMessage(
                        stage = updated.stage,
                        resolved = updated.resolved,
                        isCorrect = isCorrect
                    )
                }
            }
            if (isCorrect) sessionCorrect++ else sessionWrong++
            isSubmitted = true
            isSubmitting = false
        }
    }

    fun generateAiMistakeDrill() {
        if (aiGenerating) return
        aiGenerating = true
        aiGenerateError = null
        coroutineScope.launch {
            val apiKey = withContext(Dispatchers.IO) { container.secureKeyStore.loadApiKey() }
            if (apiKey.isNullOrBlank()) {
                hasApiKey = false
                aiGenerateError = "Chưa cấu hình Gemini API key."
                aiGenerating = false
                return@launch
            }
            try {
                container.geminiTutorClient.generateMistakeDrill(
                    apiKey = apiKey,
                    topTrapTags = topTrapTags,
                    phase = currentPhase,
                    count = 6
                ).onSuccess { pack ->
                    val beforeIds = withContext(Dispatchers.IO) {
                        container.database.questionDao().getAllIdSources().mapTo(HashSet()) { it.id }
                    }
                    val summary = repository.saveAiGeneratedPack(pack)
                    val newlySaved = withContext(Dispatchers.IO) {
                        container.database.questionDao().getNonSeedQuestions()
                            .filter { it.id !in beforeIds && it.source == ContentSources.AI }
                    }
                    aiGeneratedSuccessCount = summary.questionsImported
                    if (newlySaved.isNotEmpty()) {
                        val merged = questionsById.toMutableMap()
                        newlySaved.forEach { merged[it.id] = it }
                        questionsById = merged
                        aiGeneratedQuestionIdsEncoded = newlySaved.joinToString("\u001F") { it.id }
                    } else {
                        aiGeneratedQuestionIdsEncoded = ""
                    }
                }.onFailure { err ->
                    aiGenerateError = err.message ?: "Không thể sinh bài luyện từ Gia sư AI."
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                aiGenerating = false
            }
        }
    }

    fun requestAiExplanation(q: QuestionEntity) {
        if (selectedOption !in 0..3) return
        val options = decodeErrorStringList(q.optionsJson)
        if (options.size != 4) return
        aiLoadingQuestionId = q.id
        aiErrors.remove(q.id)
        coroutineScope.launch {
            val apiKey = withContext(Dispatchers.IO) { container.secureKeyStore.loadApiKey() }
            if (apiKey.isNullOrBlank()) {
                hasApiKey = false
                aiErrors[q.id] = "Chưa cấu hình Gemini API key."
                aiLoadingQuestionId = null
                return@launch
            }
            try {
                container.geminiTutorClient.explainMistake(
                    apiKey = apiKey,
                    questionPrompt = q.prompt,
                    options = options,
                    correctIndex = q.correctIndex,
                    chosenIndex = selectedOption,
                    trapTag = q.trapTag
                ).onSuccess { explanation ->
                    aiExplanations[q.id] = explanation
                }.onFailure { err ->
                    aiErrors[q.id] = err.message ?: "Không thể tải giải thích AI."
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                aiLoadingQuestionId = null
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
                            text = if (isRedrilling) {
                                if (isAiPracticeMode) "Luyện bẫy AI" else "Ôn lỗi 1–3–7"
                            } else {
                                "Sổ lỗi 1–3–7"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (isRedrilling && queueIds.isNotEmpty() && !sessionDone) {
                            Text(
                                text = "Câu ${(redrillIndex + 1).coerceAtMost(queueIds.size)}/${queueIds.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (isRedrilling) exitRedrill() else onBack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Quay lại"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            if (isRedrilling && !sessionDone && currentQuestion != null) {
                val isLast = redrillIndex >= queueIds.lastIndex
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        if (!isSubmitted) {
                            Button(
                                onClick = { submitCurrentReview() },
                                enabled = selectedOption in 0..3 && !isSubmitting,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Kiểm tra đáp án")
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (isLast) {
                                        sessionDone = true
                                    } else {
                                        redrillIndex++
                                        selectedOption = -1
                                        isSubmitted = false
                                        lastOutcomeMessage = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isLast) "Xem kết quả ôn tập" else "Câu tiếp theo")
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
    ) { innerPadding ->
        if (isRedrilling) {
            if (sessionDone) {
                RedrillSummaryBody(
                    isAiPracticeMode = isAiPracticeMode,
                    correctCount = sessionCorrect,
                    wrongCount = sessionWrong,
                    resolvedCount = sessionResolved,
                    onDone = { exitRedrill() },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            } else if (currentQuestion == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val ext = MaterialTheme.extendedColors
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    LinearProgressIndicator(
                        progress = {
                            ((redrillIndex + if (isSubmitted) 1 else 0).toFloat() /
                                queueIds.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!isAiPracticeMode && currentErrorEntity != null) {
                            ErrorStageBanner(error = currentErrorEntity)
                        }

                        QuestionCardView(
                            question = currentQuestion,
                            selectedIndex = selectedOption.takeIf { it in 0..3 },
                            isSubmitted = isSubmitted,
                            onSelectOption = { idx ->
                                if (!isSubmitted) selectedOption = idx
                            },
                            linkedPassage = currentQuestion.passageId?.let { passagesById[it] },
                            questionNumber = redrillIndex + 1,
                            totalQuestions = queueIds.size,
                            showExplanations = isSubmitted,
                            showSavedToErrorBadge = false,
                            showAiTutorButton = hasApiKey && isSubmitted,
                            aiTutorLoading = aiLoadingQuestionId == currentQuestion.id,
                            aiTutorExplanation = aiExplanations[currentQuestion.id],
                            aiTutorError = aiErrors[currentQuestion.id],
                            onRequestAiExplanation = { requestAiExplanation(currentQuestion) },
                            extraFooterContent = {
                                if (lastOutcomeMessage.isNotBlank()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    val wasRight = selectedOption == currentQuestion.correctIndex
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = if (wasRight) ext.correctContainer else ext.warningContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = lastOutcomeMessage,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = if (wasRight) ext.onCorrectContainer else ext.onWarningContainer,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        } else {
            val ext = MaterialTheme.extendedColors
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Summary metrics card (1–3–7 spaced review)
                item(key = "summary_header") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Chu kỳ ôn lỗi 1–3–7 ngày",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Đúng 3 lần liên tiếp (+1 ngày → +3 ngày → +7 ngày) để khắc phục hẳn câu sai.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatMiniTile(
                                    label = "Đến hạn",
                                    value = "$dueCount",
                                    containerColor = if (dueCount > 0) ext.warningContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (dueCount > 0) ext.onWarningContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                StatMiniTile(
                                    label = "Chưa xong",
                                    value = "${activeErrors.size}",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                StatMiniTile(
                                    label = "Đã xong",
                                    value = "$resolvedCount",
                                    containerColor = ext.correctContainer,
                                    contentColor = ext.onCorrectContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (dueCount > 0) {
                                val dueIds = activeErrors
                                    .filter { it.nextReviewEpochDay <= todayEpochDay }
                                    .sortedBy { it.nextReviewEpochDay }
                                    .map { it.questionId }
                                Button(
                                    onClick = { startRedrill(dueIds, aiPractice = false) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Ôn ngay $dueCount câu đến hạn")
                                }
                            } else if (activeErrors.isNotEmpty()) {
                                val allActiveIds = activeErrors
                                    .sortedBy { it.nextReviewEpochDay }
                                    .map { it.questionId }
                                OutlinedButton(
                                    onClick = { startRedrill(allActiveIds, aiPractice = false) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Luyện sớm ${activeErrors.size} câu chưa khắc phục")
                                }
                            }
                        }
                    }
                }

                // Optional BYOK Gemini Mistake Drill generator
                if (hasApiKey && activeErrors.isNotEmpty()) {
                    item(key = "ai_drill_cta") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Gia sư AI • Top ${topTrapTags.size} bẫy hay sai",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = topTrapTags.joinToString(" • ") { friendlyErrorTrapLabel(it) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Button(
                                    onClick = { generateAiMistakeDrill() },
                                    enabled = !aiGenerating,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (aiGenerating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Đang sinh 6 câu luyện tập...")
                                    } else {
                                        Text("Sinh bài luyện từ Top 3 bẫy hay sai")
                                    }
                                }
                                if (aiGenerateError != null) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = ext.errorContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = aiGenerateError.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ext.onErrorContainer,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                                if (aiGeneratedSuccessCount > 0) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = ext.correctContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "Đã lưu $aiGeneratedSuccessCount câu luyện tập AI mới vào kho đề!",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = ext.onCorrectContainer
                                            )
                                            if (aiGeneratedIds.isNotEmpty()) {
                                                OutlinedButton(
                                                    onClick = {
                                                        startRedrill(aiGeneratedIds, aiPractice = true)
                                                    },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text("Luyện ngay ${aiGeneratedIds.size} câu vừa sinh")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Tab filter row
                item(key = "status_tabs") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(ErrorNotebookTab.entries, key = { it.name }) { tab ->
                            val count = when (tab) {
                                ErrorNotebookTab.DUE -> dueCount
                                ErrorNotebookTab.ACTIVE -> activeErrors.size
                                ErrorNotebookTab.RESOLVED -> resolvedCount
                            }
                            FilterChip(
                                selected = selectedTab == tab,
                                onClick = { selectedTabName = tab.name },
                                label = { Text("${tab.label} ($count)") }
                            )
                        }
                    }
                }

                // Trap-category filter chips
                if (trapCounts.isNotEmpty() && selectedTab != ErrorNotebookTab.RESOLVED) {
                    item(key = "trap_filters") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                FilterChip(
                                    selected = selectedTrapTag.isBlank(),
                                    onClick = { selectedTrapTag = "" },
                                    label = { Text("Tất cả bẫy") }
                                )
                            }
                            items(trapCounts, key = { it.key }) { (tag, count) ->
                                FilterChip(
                                    selected = selectedTrapTag == tag,
                                    onClick = {
                                        selectedTrapTag = if (selectedTrapTag == tag) "" else tag
                                    },
                                    label = { Text("${friendlyErrorTrapLabel(tag)} ($count)") }
                                )
                            }
                        }
                    }
                }

                // List of error items or empty state
                if (filteredErrors.isEmpty()) {
                    item(key = "empty_errors") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.TaskAlt,
                                    contentDescription = null,
                                    tint = ext.correct,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = when (selectedTab) {
                                        ErrorNotebookTab.DUE -> "Không còn câu lỗi đến hạn hôm nay!"
                                        ErrorNotebookTab.ACTIVE -> "Sổ lỗi trống — rất tốt!"
                                        ErrorNotebookTab.RESOLVED -> "Chưa có câu nào hoàn tất 3/3."
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Mọi câu trả lời sai trong Luyện tập, Đọc hiểu và Thi thử đều tự động lưu vào đây theo chu kỳ 1–3–7 ngày.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(filteredErrors, key = { it.questionId }) { err ->
                        val question = questionsById[err.questionId]
                        ErrorLogItemCard(
                            error = err,
                            question = question,
                            todayEpochDay = todayEpochDay,
                            onClick = {
                                if (!err.resolved) {
                                    val startFromClicked = listOf(err.questionId) +
                                        filteredErrors.map { it.questionId }.filter { it != err.questionId }
                                    startRedrill(startFromClicked, aiPractice = false)
                                } else {
                                    startRedrill(listOf(err.questionId), aiPractice = true)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniTile(
    label: String,
    value: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = contentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ErrorLogItemCard(
    error: ErrorLogEntity,
    question: QuestionEntity?,
    todayEpochDay: Long,
    onClick: () -> Unit
) {
    val ext = MaterialTheme.extendedColors
    val isDue = !error.resolved && error.nextReviewEpochDay <= todayEpochDay
    val dueBg = when {
        error.resolved -> ext.correctContainer
        isDue -> ext.warningContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val dueFg = when {
        error.resolved -> ext.onCorrectContainer
        isDue -> ext.onWarningContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isDue) ext.warning.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = dueBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (error.resolved) Icons.Outlined.CheckCircle else Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = dueFg,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = describeDueStatus(error, todayEpochDay),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = dueFg
                        )
                    }
                }
                Text(
                    text = "Sai ${error.wrongCount} lần",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = question?.prompt ?: "Câu hỏi #${error.questionId}",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.warningContainer
                ) {
                    Text(
                        text = friendlyErrorTrapLabel(error.trapTag),
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.onWarningContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = describeErrorStage(error.stage, error.resolved),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            StageDotsRow(stage = if (error.resolved) 3 else error.stage)
        }
    }
}

@Composable
private fun ErrorStageBanner(error: ErrorLogEntity) {
    val ext = MaterialTheme.extendedColors
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Tiến độ khắc phục 1–3–7",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = describeErrorStage(error.stage, error.resolved),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (error.resolved) ext.correct else MaterialTheme.colorScheme.onSurface
                )
            }
            StageDotsRow(stage = if (error.resolved) 3 else error.stage)
        }
    }
}

@Composable
private fun StageDotsRow(stage: Int) {
    val ext = MaterialTheme.extendedColors
    val steps = listOf("1d", "3d", "7d")
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { idx, label ->
            val reached = stage > idx
            val bg = if (reached) ext.correct else MaterialTheme.colorScheme.surfaceVariant
            val fg = if (reached) contrastingInkOn(bg) else MaterialTheme.colorScheme.onSurfaceVariant
            Box(
                modifier = Modifier
                    .background(bg, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = fg
                )
            }
        }
    }
}

@Composable
private fun RedrillSummaryBody(
    isAiPracticeMode: Boolean,
    correctCount: Int,
    wrongCount: Int,
    resolvedCount: Int,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.extendedColors
    val total = (correctCount + wrongCount).coerceAtLeast(1)
    val pct = (correctCount * 100) / total

    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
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
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = if (wrongCount == 0) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = if (wrongCount == 0) ext.correct else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = if (isAiPracticeMode) "Hoàn thành bài luyện AI!" else "Xong lượt ôn Sổ lỗi!",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SummaryStatLine("Số câu đúng", "$correctCount/$total ($pct%)")
                        SummaryStatLine("Cần ôn lại (+1 ngày)", "$wrongCount câu")
                        if (!isAiPracticeMode) {
                            SummaryStatLine("Đã khắc phục (3/3)", "$resolvedCount câu")
                        }
                    }
                }
                Button(
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Quay lại Sổ lỗi")
                }
            }
        }
    }
}

@Composable
private fun SummaryStatLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun contrastingInkOn(background: Color): Color =
    if (background.luminance() > 0.20f) Color(0xFF0F172A) else Color.White

private fun decodeErrorStringList(rawJson: String): List<String> = try {
    PackValidator.json.decodeFromString<List<String>>(rawJson)
} catch (_: Exception) {
    emptyList()
}
