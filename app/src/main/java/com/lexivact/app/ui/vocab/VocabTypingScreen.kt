package com.lexivact.app.ui.vocab

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexivact.app.AppContainer
import com.lexivact.app.data.local.VocabItemEntity
import com.lexivact.app.data.repository.VocabStudyCard
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.srs.CharDiffToken
import com.lexivact.app.domain.srs.DiffOp
import com.lexivact.app.domain.srs.SrsGrade
import com.lexivact.app.domain.srs.TypingDiffGrader
import com.lexivact.app.domain.srs.TypingGradeResult
import com.lexivact.app.service.StudyTimeTracker
import com.lexivact.app.service.TtsStatus
import com.lexivact.app.ui.theme.extendedColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val MAX_REQUEUES_PER_CARD = 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabTypingScreen(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val ttsStatus by container.ttsManager.status.collectAsState()
    val studyTimeTracker = remember { StudyTimeTracker() }

    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    val sessionQueue = remember { mutableStateListOf<VocabStudyCard>() }

    // Saveable mirrors survive rotation & dark-mode recreation
    var queueInitialized by rememberSaveable { mutableStateOf(false) }
    var savedQueueIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var savedQueueIsNew by rememberSaveable { mutableStateOf(booleanArrayOf()) }
    var savedIntroducedIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var savedResolvedIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var savedRequeueKeys by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var savedRequeueVals by rememberSaveable { mutableStateOf(intArrayOf()) }

    var initialTotalCount by rememberSaveable { mutableIntStateOf(0) }
    var deferredOverdueCount by rememberSaveable { mutableIntStateOf(0) }
    var completedUniqueCount by rememberSaveable { mutableIntStateOf(0) }
    var totalReviewsSubmitted by rememberSaveable { mutableIntStateOf(0) }
    var exactMatchesCount by rememberSaveable { mutableIntStateOf(0) }
    var totalRequeues by rememberSaveable { mutableIntStateOf(0) }
    var sessionFinished by rememberSaveable { mutableStateOf(false) }

    val introducedIds = remember { mutableStateListOf<String>() }
    val requeueCounts = remember { mutableMapOf<String, Int>() }
    val resolvedIds = remember { mutableStateListOf<String>() }

    // Per-card interactive state
    var typedInput by rememberSaveable { mutableStateOf("") }
    var hintLevel by rememberSaveable { mutableIntStateOf(0) }
    var priorWrongAttempts by rememberSaveable { mutableIntStateOf(0) }
    var isGraded by rememberSaveable { mutableStateOf(false) }
    var gradeResult by remember { mutableStateOf<TypingGradeResult?>(null) }
    var inputError by rememberSaveable { mutableStateOf<String?>(null) }
    var showWordFamilyHint by rememberSaveable { mutableStateOf(false) }
    var isSavingReview by remember { mutableStateOf(false) }
    var studyModeName by rememberSaveable { mutableStateOf(VocabStudyMode.DEEP_TYPING.name) }
    var flashcardFlipped by rememberSaveable { mutableStateOf(false) }
    val studyMode = VocabStudyMode.entries.firstOrNull { it.name == studyModeName }
        ?: VocabStudyMode.DEEP_TYPING

    fun persistQueueState() {
        savedQueueIds = ArrayList(sessionQueue.map { it.item.id })
        savedQueueIsNew = sessionQueue.map { it.isNew }.toBooleanArray()
        savedIntroducedIds = ArrayList(introducedIds)
        savedResolvedIds = ArrayList(resolvedIds)
        savedRequeueKeys = ArrayList(requeueCounts.keys)
        savedRequeueVals = requeueCounts.values.toIntArray()
    }

    fun resetCardState() {
        typedInput = ""
        hintLevel = 0
        priorWrongAttempts = 0
        isGraded = false
        gradeResult = null
        inputError = null
        showWordFamilyHint = false
        flashcardFlipped = false
    }

    LaunchedEffect(Unit) {
        try {
            if (!queueInitialized) {
                val plan = container.studyRepository.buildDailyVocabQueue()
                sessionQueue.clear()
                sessionQueue.addAll(plan.allCards)
                initialTotalCount = plan.allCards.size
                deferredOverdueCount = plan.deferredOverdueCount
                sessionFinished = false
                queueInitialized = true
                persistQueueState()
            } else {
                introducedIds.clear()
                introducedIds.addAll(savedIntroducedIds)
                resolvedIds.clear()
                resolvedIds.addAll(savedResolvedIds)
                requeueCounts.clear()
                savedRequeueKeys.forEachIndexed { idx, key ->
                    if (idx < savedRequeueVals.size) {
                        requeueCounts[key] = savedRequeueVals[idx]
                    }
                }
                if (!sessionFinished && sessionQueue.isEmpty() && savedQueueIds.isNotEmpty()) {
                    val itemsById = container.database.vocabDao()
                        .getByIds(savedQueueIds.distinct())
                        .associateBy { it.id }
                    val srsById = container.database.vocabSrsDao()
                        .getAll()
                        .associateBy { it.vocabId }
                    savedQueueIds.forEachIndexed { idx, id ->
                        val item = itemsById[id] ?: return@forEachIndexed
                        val isNewFlag = savedQueueIsNew.getOrElse(idx) { false }
                        sessionQueue.add(
                            VocabStudyCard(
                                item = item,
                                srsState = srsById[id],
                                isNew = isNewFlag
                            )
                        )
                    }
                }
                val activeCard = sessionQueue.firstOrNull()
                if (isGraded && activeCard != null && gradeResult == null) {
                    gradeResult = TypingDiffGrader.grade(
                        userInput = typedInput,
                        expected = activeCard.item.clozeAnswer,
                        hintLevelUsed = hintLevel,
                        priorWrongAttempts = priorWrongAttempts
                    )
                }
            }
        } catch (e: Exception) {
            loadError = e.message ?: "Không thể tải hàng đợi từ vựng."
        } finally {
            isLoading = false
        }
    }

    val currentCard = sessionQueue.firstOrNull()
    val progressFraction = if (initialTotalCount == 0) {
        0f
    } else {
        (completedUniqueCount.toFloat() / initialTotalCount.toFloat()).coerceIn(0f, 1f)
    }

    fun submitTypedAnswer(card: VocabStudyCard) {
        if (typedInput.isBlank()) {
            inputError = "Hãy gõ từ tiếng Anh vào ô trống trước khi kiểm tra."
            return
        }
        inputError = null
        keyboardController?.hide()
        gradeResult = TypingDiffGrader.grade(
            userInput = typedInput,
            expected = card.item.clozeAnswer,
            hintLevelUsed = hintLevel,
            priorWrongAttempts = priorWrongAttempts
        )
        isGraded = true
    }

    fun confirmRating(card: VocabStudyCard, selectedGrade: SrsGrade) {
        if (isSavingReview) return
        val currentResult = gradeResult ?: return
        val priorRequeues = requeueCounts[card.item.id] ?: 0
        val shouldRequeue = (selectedGrade == SrsGrade.AGAIN || hintLevel >= 3) &&
            priorRequeues < MAX_REQUEUES_PER_CARD
        val willFinishSession = !shouldRequeue && sessionQueue.size <= 1

        isSavingReview = true
        scope.launch {
            try {
                val studyMinutesDelta = studyTimeTracker.flushDeltaMinutes(
                    isPomodoroFocusActive = container.pomodoroController.isFocusActive()
                )
                container.studyRepository.recordVocabReview(
                    vocabId = card.item.id,
                    userInput = typedInput,
                    expectedAnswer = card.item.clozeAnswer,
                    hintLevelUsed = hintLevel,
                    priorWrongAttempts = priorWrongAttempts,
                    overrideGrade = selectedGrade,
                    markVocabBlockDone = willFinishSession,
                    studyMinutesDelta = studyMinutesDelta
                )

                totalReviewsSubmitted++
                if (currentResult.isExactMatch) {
                    exactMatchesCount++
                }

                if (sessionQueue.isNotEmpty()) {
                    val finishedCard = sessionQueue.removeAt(0)
                    if (shouldRequeue) {
                        requeueCounts[finishedCard.item.id] = priorRequeues + 1
                        totalRequeues++
                        // Mark as already introduced so re-typed card goes straight to typing
                        if (finishedCard.item.id !in introducedIds) {
                            introducedIds.add(finishedCard.item.id)
                        }
                        sessionQueue.add(finishedCard.copy(isNew = false))
                    } else {
                        if (finishedCard.item.id !in resolvedIds) {
                            resolvedIds.add(finishedCard.item.id)
                            completedUniqueCount++
                        }
                    }
                }

                resetCardState()
                if (sessionQueue.isEmpty()) {
                    sessionFinished = true
                }
                persistQueueState()
            } finally {
                isSavingReview = false
            }
        }
    }

    fun confirmFlashcardRating(card: VocabStudyCard, selectedGrade: SrsGrade) {
        if (isSavingReview) return
        val priorRequeues = requeueCounts[card.item.id] ?: 0
        val shouldRequeue = selectedGrade == SrsGrade.AGAIN && priorRequeues < MAX_REQUEUES_PER_CARD
        val willFinishSession = !shouldRequeue && sessionQueue.size <= 1

        isSavingReview = true
        scope.launch {
            try {
                val studyMinutesDelta = studyTimeTracker.flushDeltaMinutes(
                    isPomodoroFocusActive = container.pomodoroController.isFocusActive()
                )
                container.studyRepository.submitFlashcardReview(
                    vocabId = card.item.id,
                    grade = selectedGrade,
                    markVocabBlockDone = willFinishSession,
                    studyMinutesDelta = studyMinutesDelta
                )
                totalReviewsSubmitted++
                if (selectedGrade == SrsGrade.GOOD || selectedGrade == SrsGrade.EASY) {
                    exactMatchesCount++
                }
                if (sessionQueue.isNotEmpty()) {
                    val finishedCard = sessionQueue.removeAt(0)
                    if (shouldRequeue) {
                        requeueCounts[finishedCard.item.id] = priorRequeues + 1
                        totalRequeues++
                        sessionQueue.add(finishedCard.copy(isNew = false))
                    } else if (finishedCard.item.id !in resolvedIds) {
                        resolvedIds.add(finishedCard.item.id)
                        completedUniqueCount++
                    }
                }
                resetCardState()
                if (sessionQueue.isEmpty()) {
                    sessionFinished = true
                }
                persistQueueState()
            } finally {
                isSavingReview = false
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
                            text = when (studyMode) {
                                VocabStudyMode.DEEP_TYPING -> "Từ vựng gõ sâu SRS"
                                VocabStudyMode.QUICK_FLASHCARD -> "Ôn nhanh Flashcard"
                                VocabStudyMode.HANDS_FREE_TTS -> "Nghe thụ động TTS"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (!isLoading && initialTotalCount > 0 && !sessionFinished) {
                            Text(
                                text = "Đã xong $completedUniqueCount/$initialTotalCount thẻ • Còn ${sessionQueue.size} lượt",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            if (!isLoading && initialTotalCount > 0 && !sessionFinished) {
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    VocabStudyMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = studyMode == mode,
                            onClick = {
                                if (studyMode != mode) {
                                    container.ttsManager.stop()
                                    keyboardController?.hide()
                                    studyModeName = mode.name
                                    flashcardFlipped = false
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = VocabStudyMode.entries.size
                            ),
                            label = {
                                Text(
                                    text = mode.labelVi,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }

            if (ttsStatus == TtsStatus.MISSING_VOICE) {
                TtsMissingBanner(
                    onOpenSettings = { container.ttsManager.openTtsSettings(context) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                loadError != null -> {
                    VocabEmptyOrErrorCard(
                        title = "Chưa tải được hàng đợi",
                        body = loadError.orEmpty(),
                        buttonLabel = "Quay lại",
                        onAction = onBack
                    )
                }

                sessionFinished -> {
                    VocabSessionSummaryCard(
                        completedCards = completedUniqueCount,
                        totalSubmissions = totalReviewsSubmitted,
                        exactMatches = exactMatchesCount,
                        requeuedCount = totalRequeues,
                        deferredOverdueCount = deferredOverdueCount,
                        onDone = onBack
                    )
                }

                currentCard == null -> {
                    VocabEmptyOrErrorCard(
                        title = "Không còn thẻ cần ôn hôm nay",
                        body = "Tất cả từ vựng đến hạn đã hoàn tất, hoặc chưa có gói dữ liệu từ vựng nào được nạp.",
                        buttonLabel = "Quay về Hôm nay",
                        onAction = onBack
                    )
                }

                studyMode == VocabStudyMode.HANDS_FREE_TTS -> {
                    HandsFreeTtsPane(
                        cards = sessionQueue.toList(),
                        ttsManager = container.ttsManager,
                        onOpenTtsSettings = { container.ttsManager.openTtsSettings(context) },
                        onCardCompleted = { listenedCount ->
                            scope.launch {
                                val deltaMinutes = studyTimeTracker.flushDeltaMinutes(
                                    isPomodoroFocusActive = container.pomodoroController.isFocusActive()
                                )
                                container.studyRepository.recordPassiveListeningProgress(
                                    studyMinutesDelta = deltaMinutes,
                                    markVocabBlockDone = listenedCount >= sessionQueue.size && sessionQueue.isNotEmpty()
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                studyMode == VocabStudyMode.QUICK_FLASHCARD -> {
                    QuickFlashcardPane(
                        card = currentCard,
                        isFlipped = flashcardFlipped,
                        ttsStatus = ttsStatus,
                        isSaving = isSavingReview,
                        onFlip = { flashcardFlipped = !flashcardFlipped },
                        onSpeak = { text, slow -> container.ttsManager.speak(text, slow = slow) },
                        onOpenTtsSettings = { container.ttsManager.openTtsSettings(context) },
                        onRate = { grade -> confirmFlashcardRating(currentCard, grade) },
                        modifier = Modifier.weight(1f)
                    )
                }

                else -> {
                    val showIntro = currentCard.isNew && currentCard.item.id !in introducedIds
                    val isRequeuedCard = (requeueCounts[currentCard.item.id] ?: 0) > 0

                    AnimatedContent(
                        targetState = Pair(currentCard.item.id, showIntro),
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "vocab_card_transition",
                        modifier = Modifier.weight(1f)
                    ) { (_, isIntroMode) ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (deferredOverdueCount > 0 && completedUniqueCount == 0 && !isRequeuedCard) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.extendedColors.warningContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Cân bằng tải: đã hoãn $deferredOverdueCount thẻ quá hạn sang các ngày tiếp theo để tránh dồn ứ.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.extendedColors.onWarningContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }

                            if (isIntroMode) {
                                NewWordIntroCard(
                                    item = currentCard.item,
                                    ttsReady = ttsStatus == TtsStatus.READY,
                                    onSpeak = { slow ->
                                        container.ttsManager.speak(currentCard.item.word, slow = slow)
                                    },
                                    onStartTyping = {
                                        if (currentCard.item.id !in introducedIds) {
                                            introducedIds.add(currentCard.item.id)
                                            persistQueueState()
                                        }
                                        resetCardState()
                                    }
                                )
                            } else {
                                ClozeTypingContent(
                                    card = currentCard,
                                    isRequeued = isRequeuedCard,
                                    willRequeueOnAgain = (requeueCounts[currentCard.item.id] ?: 0) < MAX_REQUEUES_PER_CARD,
                                    typedInput = typedInput,
                                    onTypedInputChange = {
                                        typedInput = it
                                        inputError = null
                                    },
                                    inputError = inputError,
                                    hintLevel = hintLevel,
                                    showWordFamilyHint = showWordFamilyHint,
                                    onToggleWordFamilyHint = { showWordFamilyHint = !showWordFamilyHint },
                                    gradeResult = gradeResult,
                                    ttsReady = ttsStatus == TtsStatus.READY,
                                    isSaving = isSavingReview,
                                    onSpeakWord = { slow ->
                                        container.ttsManager.speak(currentCard.item.word, slow = slow)
                                    },
                                    onSpeakSentence = {
                                        val filled = currentCard.item.clozeSentence.replace(
                                            PackValidator.CLOZE_PLACEHOLDER,
                                            currentCard.item.clozeAnswer
                                        )
                                        container.ttsManager.speak(filled, slow = false)
                                    },
                                    onCycleHint = {
                                        if (hintLevel < 3) {
                                            hintLevel++
                                            if (hintLevel >= 1) {
                                                showWordFamilyHint = true
                                            }
                                        }
                                    },
                                    onSubmit = { submitTypedAnswer(currentCard) },
                                    onRetryTyping = {
                                        isGraded = false
                                        gradeResult = null
                                        priorWrongAttempts++
                                        typedInput = ""
                                        inputError = null
                                    },
                                    onConfirmGrade = { grade -> confirmRating(currentCard, grade) }
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewWordIntroCard(
    item: VocabItemEntity,
    ttsReady: Boolean,
    onSpeak: (slow: Boolean) -> Unit,
    onStartTyping: () -> Unit
) {
    val wordFamily = remember(item.wordFamilyJson) { decodeJsonStringList(item.wordFamilyJson) }
    val collocations = remember(item.collocationsJson) { decodeJsonStringList(item.collocationsJson) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallBadge(
                    text = "Từ mới • Nạp trước khi gõ",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                SmallBadge(
                    text = item.cefrLevel,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SmallBadge(
                    text = item.theme,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.word,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "(${item.pos})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (item.ipa.isNotBlank()) {
                        Text(
                            text = item.ipa,
                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.SansSerif),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            TtsButtonsRow(
                ttsReady = ttsReady,
                onSpeakNormal = { onSpeak(false) },
                onSpeakSlow = { onSpeak(true) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Nghĩa tiếng Việt",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = item.meaningVi,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = buildFilledExampleAnnotated(
                            sentence = item.clozeSentence,
                            answer = item.clozeAnswer,
                            highlightColor = MaterialTheme.colorScheme.primary
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (item.exampleVi.isNotBlank()) {
                        Text(
                            text = item.exampleVi,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (collocations.isNotEmpty()) {
                InfoChipSection(title = "Cụm từ cố định (Collocations)", items = collocations)
            }
            if (wordFamily.isNotEmpty()) {
                InfoChipSection(title = "Họ từ (Word Family)", items = wordFamily)
            }
            if (item.spellingTrapNote.isNotBlank()) {
                SpellingTrapBanner(note = item.spellingTrapNote)
            }

            Button(
                onClick = onStartTyping,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                Text("Bắt đầu gõ kiểm tra")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClozeTypingContent(
    card: VocabStudyCard,
    isRequeued: Boolean,
    willRequeueOnAgain: Boolean,
    typedInput: String,
    onTypedInputChange: (String) -> Unit,
    inputError: String?,
    hintLevel: Int,
    showWordFamilyHint: Boolean,
    onToggleWordFamilyHint: () -> Unit,
    gradeResult: TypingGradeResult?,
    ttsReady: Boolean,
    isSaving: Boolean,
    onSpeakWord: (slow: Boolean) -> Unit,
    onSpeakSentence: () -> Unit,
    onCycleHint: () -> Unit,
    onSubmit: () -> Unit,
    onRetryTyping: () -> Unit,
    onConfirmGrade: (SrsGrade) -> Unit
) {
    val item = card.item
    val wordFamily = remember(item.wordFamilyJson) { decodeJsonStringList(item.wordFamilyJson) }
    val collocations = remember(item.collocationsJson) { decodeJsonStringList(item.collocationsJson) }
    val synonyms = remember(item.synonymsJson) { decodeJsonStringList(item.synonymsJson) }
    val antonyms = remember(item.antonymsJson) { decodeJsonStringList(item.antonymsJson) }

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
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallBadge(
                    text = item.cefrLevel,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                SmallBadge(
                    text = item.theme,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SmallBadge(
                    text = item.pos,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isRequeued) {
                    SmallBadge(
                        text = "Cần gõ lại",
                        containerColor = MaterialTheme.extendedColors.errorContainer,
                        contentColor = MaterialTheme.extendedColors.onErrorContainer
                    )
                } else if (card.srsState != null) {
                    SmallBadge(
                        text = "Ôn lại • ${card.srsState.intervalDays}d",
                        containerColor = MaterialTheme.extendedColors.warningContainer,
                        contentColor = MaterialTheme.extendedColors.onWarningContainer
                    )
                }
            }

            // Cloze sentence with styled blank or revealed answer
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                val sentenceAnnotated = if (gradeResult != null) {
                    buildFilledExampleAnnotated(
                        sentence = item.clozeSentence,
                        answer = item.clozeAnswer,
                        highlightColor = MaterialTheme.extendedColors.correct
                    )
                } else {
                    buildClozeBlankAnnotated(
                        sentence = item.clozeSentence,
                        blankColor = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = sentenceAnnotated,
                    style = MaterialTheme.typography.titleMedium.copy(lineHeight = 25.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(14.dp)
                )
            }

            // Meaning + POS hint
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Nghĩa gợi ý (${item.pos})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = item.meaningVi,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (wordFamily.isNotEmpty() && gradeResult == null) {
                    TextButton(onClick = onToggleWordFamilyHint) {
                        Text(if (showWordFamilyHint) "Ẩn họ từ" else "Họ từ")
                    }
                }
            }

            if (showWordFamilyHint && wordFamily.isNotEmpty() && gradeResult == null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "Họ từ: ${wordFamily.joinToString(" • ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            TtsButtonsRow(
                ttsReady = ttsReady,
                onSpeakNormal = { onSpeakWord(false) },
                onSpeakSlow = { onSpeakWord(true) },
                onSpeakSentence = if (gradeResult != null) onSpeakSentence else null
            )

            if (gradeResult == null) {
                if (hintLevel > 0) {
                    val masked = remember(item.clozeAnswer, hintLevel, item.ipa) {
                        TypingDiffGrader.hintMask(item.clozeAnswer, hintLevel, item.ipa)
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lightbulb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Gợi ý bậc $hintLevel: $masked",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = typedInput,
                    onValueChange = onTypedInputChange,
                    label = { Text("Gõ đúng dạng từ vào chỗ trống") },
                    placeholder = { Text("Ví dụ: measures") },
                    singleLine = true,
                    isError = inputError != null,
                    supportingText = inputError?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onCycleHint,
                        enabled = hintLevel < 3,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lightbulb,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (hintLevel < 3) "Gợi ý ($hintLevel/3)" else "Đã lộ gợi ý")
                    }
                    Button(
                        onClick = onSubmit,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Kiểm tra")
                    }
                }
            }
        }
    }

    if (gradeResult != null) {
        TypingDiffResultCard(
            result = gradeResult,
            expectedAnswer = item.clozeAnswer,
            userInput = typedInput,
            exampleVi = item.exampleVi,
            ipa = item.ipa,
            spellingTrapNote = item.spellingTrapNote,
            wordFamily = wordFamily,
            collocations = collocations,
            synonyms = synonyms,
            antonyms = antonyms,
            onRetryTyping = if (!gradeResult.isExactMatch) onRetryTyping else null
        )

        SrsRatingBar(
            suggestedGrade = gradeResult.suggestedGrade,
            willRequeueOnAgain = willRequeueOnAgain,
            hintLevel = hintLevel,
            enabled = !isSaving,
            onSelectGrade = onConfirmGrade
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypingDiffResultCard(
    result: TypingGradeResult,
    expectedAnswer: String,
    userInput: String,
    exampleVi: String,
    ipa: String,
    spellingTrapNote: String,
    wordFamily: List<String>,
    collocations: List<String>,
    synonyms: List<String>,
    antonyms: List<String>,
    onRetryTyping: (() -> Unit)?
) {
    val ext = MaterialTheme.extendedColors
    val accuracyPct = (result.accuracy * 100f).roundToInt()

    val (bannerBg, bannerFg, statusText) = when {
        result.isExactMatch -> Triple(ext.correctContainer, ext.onCorrectContainer, "Chính xác tuyệt đối!")
        result.editDistance <= 2 && result.accuracy >= 0.6f -> Triple(
            ext.warningContainer,
            ext.onWarningContainer,
            "Gần đúng (lệch ${result.editDistance} ký tự • $accuracyPct%)"
        )
        else -> Triple(
            ext.errorContainer,
            ext.onErrorContainer,
            "Chưa chính xác (lệch ${result.editDistance} ký tự • $accuracyPct%)"
        )
    }

    val diffAnnotated = buildTypingDiffAnnotated(
        tokens = result.tokens,
        matchColor = ext.correct,
        wrongColor = ext.error,
        wrongBg = ext.errorContainer,
        missingColor = ext.warning,
        missingBg = ext.warningContainer
    )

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
            Surface(
                shape = MaterialTheme.shapes.small,
                color = bannerBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (result.isExactMatch) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = bannerFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = bannerFg
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Đối chiếu từng ký tự",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = diffAnnotated,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.sp
                        ),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
                Text(
                    text = "Xanh: đúng • Đỏ đậm: sai/thừa • Gạch chân vàng: thiếu ký tự",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!result.isExactMatch) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bạn gõ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = userInput.trim(),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = ext.error
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Đáp án chuẩn",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = expectedAnswer,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = ext.correct
                        )
                    }
                }
            } else if (ipa.isNotBlank()) {
                Text(
                    text = "$expectedAnswer  $ipa",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = ext.correct
                )
            }

            if (exampleVi.isNotBlank()) {
                Text(
                    text = "Dịch câu: $exampleVi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (onRetryTyping != null) {
                OutlinedButton(
                    onClick = onRetryTyping,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Replay,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gõ lại trước khi chấm mức nhớ")
                }
            }

            if (spellingTrapNote.isNotBlank()) {
                SpellingTrapBanner(note = spellingTrapNote)
            }

            if (wordFamily.isNotEmpty() || collocations.isNotEmpty() || synonyms.isNotEmpty() || antonyms.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (wordFamily.isNotEmpty()) {
                    InfoChipSection(title = "Họ từ (Word Family)", items = wordFamily)
                }
                if (collocations.isNotEmpty()) {
                    InfoChipSection(title = "Cụm từ cố định (Collocations)", items = collocations)
                }
                if (synonyms.isNotEmpty()) {
                    InfoChipSection(title = "Từ đồng nghĩa", items = synonyms)
                }
                if (antonyms.isNotEmpty()) {
                    InfoChipSection(title = "Từ trái nghĩa", items = antonyms)
                }
            }
        }
    }
}

@Composable
private fun SrsRatingBar(
    suggestedGrade: SrsGrade,
    willRequeueOnAgain: Boolean,
    hintLevel: Int,
    enabled: Boolean,
    onSelectGrade: (SrsGrade) -> Unit
) {
    val ext = MaterialTheme.extendedColors
    val options = listOf(
        Triple(SrsGrade.AGAIN, "Quên", ext.error),
        Triple(SrsGrade.HARD, "Khó", ext.warning),
        Triple(SrsGrade.GOOD, "Tốt", MaterialTheme.colorScheme.primary),
        Triple(SrsGrade.EASY, "Dễ", ext.correct)
    )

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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Đánh giá mức nhớ SM-2+",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (willRequeueOnAgain && (suggestedGrade == SrsGrade.AGAIN || hintLevel >= 3)) {
                Text(
                    text = if (hintLevel >= 3) {
                        "Bạn đã mở gợi ý mức 3 nên thẻ sẽ quay lại cuối phiên để tự gõ lại."
                    } else {
                        "Chọn \"Quên\" sẽ đưa thẻ về cuối phiên để bạn gõ lại."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { (grade, label, accentColor) ->
                    val isSuggested = grade == suggestedGrade
                    if (isSuggested) {
                        Button(
                            onClick = { onSelectGrade(grade) },
                            enabled = enabled,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = contrastingInkOn(accentColor)
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1
                                )
                                Text(
                                    text = "Gợi ý",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onSelectGrade(grade) },
                            enabled = enabled,
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accentColor,
                                    maxLines = 1
                                )
                                Text(
                                    text = " ",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TtsButtonsRow(
    ttsReady: Boolean,
    onSpeakNormal: () -> Unit,
    onSpeakSlow: () -> Unit,
    onSpeakSentence: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onSpeakNormal,
            enabled = ttsReady,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("1.0x", style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(
            onClick = onSpeakSlow,
            enabled = ttsReady,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.SlowMotionVideo,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("0.75x", style = MaterialTheme.typography.labelMedium)
        }
        if (onSpeakSentence != null) {
            OutlinedButton(
                onClick = onSpeakSentence,
                enabled = ttsReady,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Đọc câu", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun TtsMissingBanner(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.extendedColors.warningContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.extendedColors.warning,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Máy chưa cài gói giọng đọc tiếng Anh offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extendedColors.onWarningContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Cài đặt TTS")
            }
        }
    }
}

@Composable
private fun SpellingTrapBanner(note: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.extendedColors.warningContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.extendedColors.warning,
                modifier = Modifier.size(18.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Bẫy chính tả hay gặp",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.extendedColors.onWarningContainer
                )
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.onWarningContainer
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfoChipSection(
    title: String,
    items: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items.forEach { entry ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = entry,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallBadge(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Box(
        modifier = Modifier
            .background(containerColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor
        )
    }
}

@Composable
private fun VocabSessionSummaryCard(
    completedCards: Int,
    totalSubmissions: Int,
    exactMatches: Int,
    requeuedCount: Int,
    deferredOverdueCount: Int,
    onDone: () -> Unit
) {
    val accuracy = if (totalSubmissions == 0) 0 else {
        ((exactMatches * 100f) / totalSubmissions).roundToInt()
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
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
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.extendedColors.correct,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "Hoàn thành Block 1!",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Đã đánh dấu xong nhiệm vụ Từ vựng gõ sâu hôm nay.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        SummaryStatLine("Số thẻ hoàn tất", "$completedCards thẻ")
                        SummaryStatLine("Tổng lượt gõ kiểm tra", "$totalSubmissions lượt")
                        SummaryStatLine("Tỷ lệ gõ đúng ngay", "$accuracy%")
                        SummaryStatLine("Số lần gõ lại cuối phiên", "$requeuedCount lần")
                        if (deferredOverdueCount > 0) {
                            SummaryStatLine("Thẻ quá hạn hẹn ngày mai", "$deferredOverdueCount thẻ")
                        }
                    }
                }
                Button(
                    onClick = onDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Text("Quay về Hôm nay")
                }
            }
        }
    }
}

@Composable
private fun VocabEmptyOrErrorCard(
    title: String,
    body: String,
    buttonLabel: String,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onAction,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(buttonLabel)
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

private fun buildClozeBlankAnnotated(sentence: String, blankColor: Color): AnnotatedString {
    val placeholder = PackValidator.CLOZE_PLACEHOLDER
    val idx = sentence.indexOf(placeholder)
    if (idx == -1) return AnnotatedString(sentence)
    return buildAnnotatedString {
        append(sentence.substring(0, idx))
        withStyle(
            SpanStyle(
                color = blankColor,
                fontWeight = FontWeight.Bold,
                textDecoration = TextDecoration.Underline
            )
        ) {
            append("  ________  ")
        }
        append(sentence.substring(idx + placeholder.length))
    }
}

private fun buildFilledExampleAnnotated(
    sentence: String,
    answer: String,
    highlightColor: Color
): AnnotatedString {
    val placeholder = PackValidator.CLOZE_PLACEHOLDER
    val idx = sentence.indexOf(placeholder)
    if (idx == -1) return AnnotatedString(sentence)
    return buildAnnotatedString {
        append(sentence.substring(0, idx))
        withStyle(
            SpanStyle(
                color = highlightColor,
                fontWeight = FontWeight.Bold,
                textDecoration = TextDecoration.Underline
            )
        ) {
            append(answer)
        }
        append(sentence.substring(idx + placeholder.length))
    }
}

private fun buildTypingDiffAnnotated(
    tokens: List<CharDiffToken>,
    matchColor: Color,
    wrongColor: Color,
    wrongBg: Color,
    missingColor: Color,
    missingBg: Color
): AnnotatedString {
    return buildAnnotatedString {
        tokens.forEach { token ->
            when (token.op) {
                DiffOp.MATCH -> {
                    withStyle(
                        SpanStyle(
                            color = matchColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    ) {
                        append(token.char)
                    }
                }

                DiffOp.SUBSTITUTE -> {
                    withStyle(
                        SpanStyle(
                            color = wrongColor,
                            background = wrongBg,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        append(token.char)
                    }
                }

                DiffOp.INSERT -> {
                    withStyle(
                        SpanStyle(
                            color = wrongColor,
                            background = wrongBg,
                            fontWeight = FontWeight.Bold,
                            textDecoration = TextDecoration.LineThrough
                        )
                    ) {
                        append(token.char)
                    }
                }

                DiffOp.DELETE -> {
                    withStyle(
                        SpanStyle(
                            color = missingColor,
                            background = missingBg,
                            fontWeight = FontWeight.Bold,
                            textDecoration = TextDecoration.Underline
                        )
                    ) {
                        append(token.expectedChar ?: token.char)
                    }
                }
            }
        }
    }
}

private fun decodeJsonStringList(rawJson: String): List<String> = try {
    PackValidator.json.decodeFromString<List<String>>(rawJson)
} catch (_: Exception) {
    emptyList()
}

private fun contrastingInkOn(background: Color): Color =
    if (background.luminance() > 0.20f) Color(0xFF0F172A) else Color.White
