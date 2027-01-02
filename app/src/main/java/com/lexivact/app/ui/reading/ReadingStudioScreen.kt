package com.lexivact.app.ui.reading

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexivact.app.AppContainer
import com.lexivact.app.data.local.OfflineGlossaryEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.data.remote.ExternalTextAnalysis
import com.lexivact.app.data.repository.ReadingPassageDetail
import com.lexivact.app.data.repository.ReadingWordLookupResult
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.service.StudyTimeTracker
import com.lexivact.app.service.TtsStatus
import com.lexivact.app.ui.grammar.QuestionCardView
import com.lexivact.app.ui.theme.extendedColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

// =====================================================================
// Pure JVM-testable Reading Studio helpers
// =====================================================================

internal const val READING_MIN_FONT_SP = 14
internal const val READING_MAX_FONT_SP = 22
internal const val READING_DEFAULT_FONT_SP = 16
internal const val READING_FONT_STEP_SP = 2

internal enum class ReadingSplitMode(
    val label: String,
    val passageWeight: Float,
    val questionWeight: Float
) {
    PASSAGE_FOCUS("Đề", 0.66f, 0.34f),
    BALANCED("Cân bằng", 0.48f, 0.52f),
    QUESTION_FOCUS("Câu", 0.25f, 0.75f)
}

internal enum class ReadingTimerAlertLevel {
    NORMAL,
    WARNING,
    OVERRUN
}

internal fun computeReadingTimerAlert(
    elapsedSeconds: Int,
    targetMinutes: Int
): ReadingTimerAlertLevel {
    val targetSeconds = targetMinutes.coerceAtLeast(1) * 60
    return when {
        elapsedSeconds > targetSeconds -> ReadingTimerAlertLevel.OVERRUN
        targetSeconds - elapsedSeconds <= 120 -> ReadingTimerAlertLevel.WARNING
        else -> ReadingTimerAlertLevel.NORMAL
    }
}

internal fun formatReadingTimerLabel(
    elapsedSeconds: Int,
    targetMinutes: Int
): String {
    val safeElapsed = elapsedSeconds.coerceAtLeast(0)
    val mins = safeElapsed / 60
    val secs = safeElapsed % 60
    val base = String.format(Locale.ROOT, "%02d:%02d", mins, secs)
    val targetSeconds = targetMinutes.coerceAtLeast(1) * 60
    return if (safeElapsed > targetSeconds) {
        val over = safeElapsed - targetSeconds
        String.format(Locale.ROOT, "%s (+%02d:%02d)", base, over / 60, over % 60)
    } else {
        "$base / ${targetMinutes}p"
    }
}

internal data class ReadingWordToken(
    val text: String,
    val isWord: Boolean,
    val charRange: IntRange
)

internal data class ReadingSentenceSpan(
    val globalIndex: Int,
    val paragraphIndex: Int,
    val text: String,
    val charRangeInParagraph: IntRange
)

internal data class ReadingParagraphBlock(
    val paragraphIndex: Int,
    val rawText: String,
    val sentences: List<ReadingSentenceSpan>
)

internal data class AbsoluteTrapAlert(
    val triggerKeywords: List<String>,
    val absoluteWords: List<String>
)

private val WORD_TOKEN_REGEX = Regex("[A-Za-z]+(?:['\u2019][A-Za-z]+)*")
private val SENTENCE_SPLIT_REGEX = Regex("(?<=[.!?])\\s+")
private val ABSOLUTE_PROMPT_TRIGGER_UPPER = Regex("\\b(NOT|EXCEPT|FALSE|TRUE|INCORRECT|LEAST)\\b")
private val ABSOLUTE_PROMPT_TRIGGER_PHRASES = Regex(
    "(?i)\\b(not true|not mentioned|is true|is false|except that|least likely|true according|false according)\\b"
)
private val ABSOLUTE_WORDS_REGEX = Regex("(?i)\\b(only|all|always|never|must|every|none)\\b")
private val BOILERPLATE_ALL_OF_FOLLOWING_REGEX = Regex("(?i)\\ball\\s+of\\s+the\\s+following\\b")

internal fun clampReadingFontSizeSp(sizeSp: Int): Int =
    sizeSp.coerceIn(READING_MIN_FONT_SP, READING_MAX_FONT_SP)

internal fun fontSizeSpFromScale(fontScale: Float): Int =
    clampReadingFontSizeSp((READING_DEFAULT_FONT_SP * fontScale).roundToInt())

internal fun tokenizeSentenceForTap(sentence: String): List<ReadingWordToken> {
    if (sentence.isEmpty()) return emptyList()
    val tokens = mutableListOf<ReadingWordToken>()
    var cursor = 0
    for (match in WORD_TOKEN_REGEX.findAll(sentence)) {
        if (match.range.first > cursor) {
            val nonWordRange = cursor until match.range.first
            tokens += ReadingWordToken(
                text = sentence.substring(nonWordRange),
                isWord = false,
                charRange = nonWordRange
            )
        }
        tokens += ReadingWordToken(
            text = match.value,
            isWord = true,
            charRange = match.range
        )
        cursor = match.range.last + 1
    }
    if (cursor < sentence.length) {
        val tailRange = cursor until sentence.length
        tokens += ReadingWordToken(
            text = sentence.substring(tailRange),
            isWord = false,
            charRange = tailRange
        )
    }
    return tokens
}

internal fun buildReadingParagraphBlocks(
    paragraphs: List<String>,
    explicitSentences: List<String>
): List<ReadingParagraphBlock> {
    if (paragraphs.isEmpty()) return emptyList()

    val resolvedSentences = if (explicitSentences.isNotEmpty()) {
        explicitSentences.map { it.trim() }.filter { it.isNotEmpty() }
    } else {
        paragraphs.flatMap { para ->
            para.trim()
                .split(SENTENCE_SPLIT_REGEX)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }
    }

    val spansByParagraph = MutableList(paragraphs.size) { mutableListOf<ReadingSentenceSpan>() }
    var searchParaIdx = 0
    var searchCursor = 0

    for ((globalIdx, sentence) in resolvedSentences.withIndex()) {
        var matchedPara = -1
        var matchedRange: IntRange? = null

        for (pIdx in searchParaIdx until paragraphs.size) {
            val para = paragraphs[pIdx]
            val start = if (pIdx == searchParaIdx) searchCursor else 0
            val range = findSentenceRangeInParagraph(para, sentence, start)
            if (range != null) {
                matchedPara = pIdx
                matchedRange = range
                searchParaIdx = pIdx
                searchCursor = range.last + 1
                break
            }
        }

        if (matchedPara >= 0 && matchedRange != null) {
            spansByParagraph[matchedPara] += ReadingSentenceSpan(
                globalIndex = globalIdx,
                paragraphIndex = matchedPara,
                text = sentence,
                charRangeInParagraph = matchedRange
            )
        }
    }

    return paragraphs.mapIndexed { pIdx, rawText ->
        ReadingParagraphBlock(
            paragraphIndex = pIdx,
            rawText = rawText,
            sentences = spansByParagraph[pIdx]
        )
    }
}

private fun findSentenceRangeInParagraph(
    paragraph: String,
    sentence: String,
    startIndex: Int
): IntRange? {
    if (sentence.isEmpty() || startIndex >= paragraph.length) return null
    val exactIdx = paragraph.indexOf(sentence, startIndex = startIndex)
    if (exactIdx >= 0) {
        return exactIdx until (exactIdx + sentence.length)
    }
    val insensitiveIdx = paragraph.indexOf(sentence, startIndex = startIndex, ignoreCase = true)
    if (insensitiveIdx >= 0) {
        return insensitiveIdx until (insensitiveIdx + sentence.length)
    }
    val parts = sentence.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    val flexRegex = Regex(parts.joinToString("\\s+") { Regex.escape(it) }, RegexOption.IGNORE_CASE)
    return flexRegex.find(paragraph, startIndex = startIndex)?.range
}

internal fun findParagraphIndexForEvidence(
    blocks: List<ReadingParagraphBlock>,
    evidenceSentenceIdx: Int?
): Int? {
    if (evidenceSentenceIdx == null || evidenceSentenceIdx < 0) return null
    for (block in blocks) {
        if (block.sentences.any { it.globalIndex == evidenceSentenceIdx }) {
            return block.paragraphIndex
        }
    }
    return null
}

internal fun detectAbsoluteWordTraps(
    prompt: String,
    options: List<String>
): AbsoluteTrapAlert? {
    if (prompt.isBlank()) return null
    val upperTriggers = ABSOLUTE_PROMPT_TRIGGER_UPPER.findAll(prompt)
        .map { it.value.uppercase(Locale.ROOT) }
        .toCollection(LinkedHashSet())
    val phraseTriggers = ABSOLUTE_PROMPT_TRIGGER_PHRASES.findAll(prompt)
        .map { it.value.uppercase(Locale.ROOT) }
        .toCollection(LinkedHashSet())
    val allTriggers = (upperTriggers + phraseTriggers).distinct()
    if (allTriggers.isEmpty()) return null

    val foundAbsolutes = LinkedHashSet<String>()
    val cleanedPrompt = BOILERPLATE_ALL_OF_FOLLOWING_REGEX.replace(prompt, " ")
    for (m in ABSOLUTE_WORDS_REGEX.findAll(cleanedPrompt)) {
        foundAbsolutes.add(m.value.lowercase(Locale.ROOT))
    }
    for (opt in options) {
        for (m in ABSOLUTE_WORDS_REGEX.findAll(opt)) {
            foundAbsolutes.add(m.value.lowercase(Locale.ROOT))
        }
    }
    if (foundAbsolutes.isEmpty()) return null

    return AbsoluteTrapAlert(
        triggerKeywords = allTriggers,
        absoluteWords = foundAbsolutes.toList()
    )
}

internal fun encodeIntMap(map: Map<Int, Int>): String =
    map.entries.joinToString(",") { "${it.key}:${it.value}" }

internal fun decodeIntMap(raw: String): Map<Int, Int> {
    if (raw.isBlank()) return emptyMap()
    val result = LinkedHashMap<Int, Int>()
    for (entry in raw.split(",")) {
        val parts = entry.split(":")
        if (parts.size == 2) {
            val k = parts[0].toIntOrNull()
            val v = parts[1].toIntOrNull()
            if (k != null && v != null) {
                result[k] = v
            }
        }
    }
    return result
}

internal fun encodeStringSet(values: Set<String>): String =
    values.joinToString("\u001F")

internal fun decodeStringSet(raw: String): Set<String> =
    if (raw.isBlank()) emptySet() else raw.split("\u001F").filter { it.isNotEmpty() }.toSet()

// =====================================================================
// Reading Studio Screen (Block 3)
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReadingStudioScreen(
    container: AppContainer,
    passageId: String,
    onBack: () -> Unit,
    onOpenPassage: (passageId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val repository = container.studyRepository
    val ttsManager = container.ttsManager
    val ttsStatus by ttsManager.status.collectAsState()
    val studyTimeTracker = remember { StudyTimeTracker() }
    val standalonePassagesFlow = remember(repository) {
        repository.observeStandaloneReadingPassages()
    }
    val allPassages by standalonePassagesFlow.collectAsState(initial = emptyList())
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    var activePassageId by rememberSaveable(passageId) { mutableStateOf(passageId) }
    var showPassagePicker by rememberSaveable { mutableStateOf(false) }
    var isLoading by remember(activePassageId) { mutableStateOf(activePassageId.isNotBlank()) }
    var detail by remember(activePassageId) { mutableStateOf<ReadingPassageDetail?>(null) }
    var hasApiKey by remember { mutableStateOf(false) }

    // Reading preferences
    var fontSizeSp by rememberSaveable { mutableIntStateOf(READING_DEFAULT_FONT_SP) }
    var fontScaleLoaded by rememberSaveable { mutableStateOf(false) }
    var splitModeName by rememberSaveable { mutableStateOf(ReadingSplitMode.BALANCED.name) }
    val splitMode = ReadingSplitMode.entries.firstOrNull { it.name == splitModeName }
        ?: ReadingSplitMode.BALANCED
    var isHighlightMode by rememberSaveable { mutableStateOf(false) }
    var targetTimerMinutes by rememberSaveable(activePassageId) { mutableIntStateOf(8) }
    var timerPresetInitialized by rememberSaveable(activePassageId) { mutableStateOf(false) }
    var elapsedReadingSeconds by rememberSaveable(activePassageId) { mutableIntStateOf(0) }

    val passageHighlightsFlow = remember(repository, activePassageId) {
        repository.observePassageHighlights(activePassageId)
    }
    val userHighlightedTokens by passageHighlightsFlow.collectAsState(initial = emptySet())

    // Question session state (persisted across Dark Mode toggle & rotation)
    var currentQuestionIdx by rememberSaveable(activePassageId) { mutableIntStateOf(0) }
    var selectedOptionsEncoded by rememberSaveable(activePassageId) { mutableStateOf("") }
    var submittedIdsEncoded by rememberSaveable(activePassageId) { mutableStateOf("") }
    var savedToErrorIdsEncoded by rememberSaveable(activePassageId) { mutableStateOf("") }
    var highlightedEvidenceIdx by rememberSaveable(activePassageId) { mutableIntStateOf(-1) }
    var passageCompletedRecorded by rememberSaveable(activePassageId) { mutableStateOf(false) }
    var showSummary by rememberSaveable(activePassageId) { mutableStateOf(false) }
    var savedWordsSessionCount by rememberSaveable(activePassageId) { mutableIntStateOf(0) }
    var isSubmitting by remember { mutableStateOf(false) }
    val sessionStartMs by rememberSaveable(activePassageId) {
        mutableLongStateOf(System.currentTimeMillis())
    }

    val selectedOptionsMap = remember(selectedOptionsEncoded) { decodeIntMap(selectedOptionsEncoded) }
    val submittedIds = remember(submittedIdsEncoded) { decodeStringSet(submittedIdsEncoded) }
    val savedToErrorIds = remember(savedToErrorIdsEncoded) { decodeStringSet(savedToErrorIdsEncoded) }

    // Per-question BYOK AI Tutor state
    val aiExplanations = remember(activePassageId) { mutableStateMapOf<String, String>() }
    val aiErrors = remember(activePassageId) { mutableStateMapOf<String, String>() }
    var aiLoadingQuestionId by remember { mutableStateOf<String?>(null) }

    // Tap-to-lookup bottom sheet state
    var showLookupSheet by remember { mutableStateOf(false) }
    var tappedToken by remember { mutableStateOf("") }
    var tappedSentence by remember { mutableStateOf("") }
    var lookupLoading by remember { mutableStateOf(false) }
    var lookupResult by remember { mutableStateOf<ReadingWordLookupResult?>(null) }
    var selectedGlossaryIndex by remember { mutableIntStateOf(0) }
    var manualPos by remember { mutableStateOf("n") }
    var manualMeaningVi by remember { mutableStateOf("") }
    var manualIpa by remember { mutableStateOf("") }
    var saveFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var savingWord by remember { mutableStateOf(false) }
    var aiLookupLoading by remember { mutableStateOf(false) }
    var aiLookupAnalysis by remember { mutableStateOf<ExternalTextAnalysis?>(null) }
    var aiLookupError by remember { mutableStateOf<String?>(null) }
    var wordLookupJob by remember { mutableStateOf<Job?>(null) }
    var aiLookupJob by remember { mutableStateOf<Job?>(null) }
    var lookupSeq by remember { mutableIntStateOf(0) }

    val passageListState = rememberLazyListState()
    val questionScrollState = rememberScrollState()

    LaunchedEffect(Unit) {
        hasApiKey = withContext(Dispatchers.IO) {
            !container.secureKeyStore.loadApiKey().isNullOrBlank()
        }
        if (!fontScaleLoaded) {
            val profile = repository.getProfile()
            fontSizeSp = fontSizeSpFromScale(profile.fontScale)
            fontScaleLoaded = true
        }
    }

    LaunchedEffect(activePassageId) {
        if (activePassageId.isBlank()) {
            detail = null
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        detail = repository.getReadingPassageDetail(activePassageId)
        isLoading = false
    }

    val passage = detail?.passage
    val questions = detail?.questions.orEmpty()
    val currentQuestion = questions.getOrNull(currentQuestionIdx)

    LaunchedEffect(passage?.id, questions.size) {
        if (passage != null && !timerPresetInitialized) {
            targetTimerMinutes = when {
                questions.size >= 10 -> 12
                questions.size >= 8 -> 10
                else -> 8
            }
            timerPresetInitialized = true
        }
    }

    LaunchedEffect(activePassageId, isLoading, showPassagePicker, showSummary, passage != null) {
        while (!isLoading && !showPassagePicker && !showSummary && passage != null) {
            delay(1000L)
            elapsedReadingSeconds += 1
        }
    }

    BackHandler(enabled = showPassagePicker && passage != null) {
        showPassagePicker = false
    }
    val paragraphs = remember(passage?.paragraphsJson) {
        passage?.let { decodeReadingStringList(it.paragraphsJson) }.orEmpty()
    }
    val explicitSentences = remember(passage?.sentencesJson) {
        passage?.let { decodeReadingStringList(it.sentencesJson) }.orEmpty()
    }
    val paragraphBlocks = remember(paragraphs, explicitSentences) {
        buildReadingParagraphBlocks(paragraphs, explicitSentences)
    }

    val nextPassage = remember(allPassages, passage?.id, passage?.phase) {
        val currentId = passage?.id
        val currentPhase = passage?.phase
        allPassages.firstOrNull { it.id != currentId && !it.completed && it.phase == currentPhase }
            ?: allPassages.firstOrNull { it.id != currentId && !it.completed }
            ?: allPassages.firstOrNull { it.id != currentId && it.phase == currentPhase }
            ?: allPassages.firstOrNull { it.id != currentId }
    }

    fun updateFontSize(delta: Int) {
        val next = clampReadingFontSizeSp(fontSizeSp + delta)
        if (next != fontSizeSp) {
            fontSizeSp = next
            coroutineScope.launch {
                repository.updateProfile { it.copy(fontScale = next / READING_DEFAULT_FONT_SP.toFloat()) }
            }
        }
    }

    fun dismissLookupSheet() {
        lookupSeq++
        wordLookupJob?.cancel()
        wordLookupJob = null
        aiLookupJob?.cancel()
        aiLookupJob = null
        lookupLoading = false
        aiLookupLoading = false
        savingWord = false
        showLookupSheet = false
    }

    fun triggerWordLookup(token: String, enclosingSentence: String) {
        val reqToken = ++lookupSeq
        wordLookupJob?.cancel()
        aiLookupJob?.cancel()
        aiLookupJob = null

        tappedToken = token
        tappedSentence = enclosingSentence
        selectedGlossaryIndex = 0
        manualPos = "n"
        manualMeaningVi = ""
        manualIpa = ""
        saveFeedbackMessage = null
        savingWord = false
        aiLookupLoading = false
        aiLookupAnalysis = null
        aiLookupError = null
        lookupResult = null
        lookupLoading = true
        showLookupSheet = true

        wordLookupJob = coroutineScope.launch {
            try {
                val result = repository.lookupReadingWord(token)
                if (reqToken != lookupSeq) return@launch
                lookupResult = result
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (reqToken == lookupSeq) {
                    lookupLoading = false
                }
            }
        }
    }

    fun jumpToEvidence(sentenceIdx: Int) {
        val togglingOff = highlightedEvidenceIdx == sentenceIdx
        highlightedEvidenceIdx = if (togglingOff) -1 else sentenceIdx
        if (!togglingOff) {
            if (splitMode == ReadingSplitMode.QUESTION_FOCUS) {
                splitModeName = ReadingSplitMode.BALANCED.name
            }
            val targetParaIdx = findParagraphIndexForEvidence(paragraphBlocks, sentenceIdx)
            if (targetParaIdx != null) {
                coroutineScope.launch {
                    passageListState.animateScrollToItem(targetParaIdx)
                }
            }
        }
    }

    fun submitCurrentAnswer() {
        val q = currentQuestion ?: return
        val chosen = selectedOptionsMap[currentQuestionIdx] ?: return
        if (q.id in submittedIds || isSubmitting) return

        isSubmitting = true
        coroutineScope.launch {
            val studyMinutesDelta = studyTimeTracker.flushDeltaMinutes(
                isPomodoroFocusActive = container.pomodoroController.isFocusActive()
            )
            val outcome = repository.recordQuestionAnswer(
                question = q,
                selectedOptionIndex = chosen,
                markGrammarBlockDone = false,
                studyMinutesDelta = studyMinutesDelta
            )
            val updatedSubmitted = submittedIds + q.id
            submittedIdsEncoded = encodeStringSet(updatedSubmitted)
            if (!outcome.isCorrect) {
                savedToErrorIdsEncoded = encodeStringSet(savedToErrorIds + q.id)
            }
            // Leave highlightedEvidenceIdx untouched (-1) so the first tap on
            // "Xem bằng chứng trong bài đọc" reliably highlights, expands, and scrolls.

            if (passage != null && updatedSubmitted.size >= questions.size && !passageCompletedRecorded) {
                val trailingMinutes = studyTimeTracker.flushDeltaMinutes(
                    isPomodoroFocusActive = container.pomodoroController.isFocusActive()
                )
                repository.markReadingPassageCompleted(
                    passageId = passage.id,
                    studyMinutesDelta = trailingMinutes
                )
                passageCompletedRecorded = true
            }
            isSubmitting = false
        }
    }

    fun requestAiExplanationForQuestion(q: com.lexivact.app.data.local.QuestionEntity) {
        val chosen = selectedOptionsMap[currentQuestionIdx] ?: return
        val options = decodeReadingStringList(q.optionsJson)
        if (options.size != 4) return

        aiLoadingQuestionId = q.id
        aiErrors.remove(q.id)
        coroutineScope.launch {
            val apiKey = withContext(Dispatchers.IO) { container.secureKeyStore.loadApiKey() }
            if (apiKey.isNullOrBlank()) {
                hasApiKey = false
                aiErrors[q.id] = "Chưa cấu hình Gemini API key trong tab Kho & AI."
                aiLoadingQuestionId = null
                return@launch
            }
            try {
                container.geminiTutorClient.explainMistake(
                    apiKey = apiKey,
                    questionPrompt = q.prompt,
                    options = options,
                    correctIndex = q.correctIndex,
                    chosenIndex = chosen,
                    trapTag = q.trapTag
                ).onSuccess { explanation ->
                    aiExplanations[q.id] = explanation
                }.onFailure { err ->
                    aiErrors[q.id] = err.message ?: "Không thể tải giải thích từ Gia sư AI."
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
                            text = if (showPassagePicker) {
                                "Danh sách bài đọc (${allPassages.size})"
                            } else {
                                passage?.title ?: "Phòng đọc hiểu"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (showPassagePicker) {
                            Text(
                                text = "Bài đọc luyện tập độc lập (V-ACT & THPTQG)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (passage != null) {
                            Text(
                                text = if (isHighlightMode) {
                                    "${passage.cefrLevel} • Chạm từ để tô sáng / bỏ tô"
                                } else {
                                    "${passage.cefrLevel} • ${passage.textType} • ${passage.wordCount} từ • Chạm từ để tra"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (showPassagePicker && passage != null) {
                                showPassagePicker = false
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
                    if (allPassages.isNotEmpty()) {
                        IconButton(onClick = { showPassagePicker = !showPassagePicker }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.List,
                                contentDescription = "Danh sách bài đọc",
                                tint = if (showPassagePicker) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onBackground
                                }
                            )
                        }
                    }
                    if (passage != null && !showPassagePicker) {
                        IconButton(
                            onClick = { updateFontSize(-READING_FONT_STEP_SP) },
                            enabled = fontSizeSp > READING_MIN_FONT_SP
                        ) {
                            Text(
                                text = "A-",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (fontSizeSp > READING_MIN_FONT_SP) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )
                        }
                        IconButton(
                            onClick = { updateFontSize(READING_FONT_STEP_SP) },
                            enabled = fontSizeSp < READING_MAX_FONT_SP
                        ) {
                            Text(
                                text = "A+",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (fontSizeSp < READING_MAX_FONT_SP) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )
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
            if (!isLoading && !showPassagePicker && passage != null && questions.isNotEmpty() && !showSummary && currentQuestion != null) {
                val isSubmitted = currentQuestion.id in submittedIds
                val hasSelection = selectedOptionsMap[currentQuestionIdx] != null
                val allSubmitted = submittedIds.size >= questions.size

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        if (!isSubmitted) {
                            Button(
                                onClick = { submitCurrentAnswer() },
                                enabled = hasSelection && !isSubmitting,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Kiểm tra đáp án")
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val hasPrev = currentQuestionIdx > 0
                                if (hasPrev) {
                                    OutlinedButton(
                                        onClick = {
                                            currentQuestionIdx--
                                            highlightedEvidenceIdx = -1
                                            coroutineScope.launch { questionScrollState.scrollTo(0) }
                                        }
                                    ) {
                                        Text("Câu trước")
                                    }
                                }
                                Button(
                                    onClick = {
                                        if (allSubmitted) {
                                            showSummary = true
                                        } else if (currentQuestionIdx < questions.lastIndex) {
                                            currentQuestionIdx++
                                            highlightedEvidenceIdx = -1
                                            coroutineScope.launch { questionScrollState.scrollTo(0) }
                                        } else {
                                            val firstUnanswered = questions.indexOfFirst { it.id !in submittedIds }
                                            if (firstUnanswered >= 0) {
                                                currentQuestionIdx = firstUnanswered
                                                highlightedEvidenceIdx = -1
                                                coroutineScope.launch { questionScrollState.scrollTo(0) }
                                            } else {
                                                showSummary = true
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        if (allSubmitted) "Xem tổng kết bài đọc" else "Câu tiếp theo"
                                    )
                                    if (!allSubmitted) {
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
        }
    ) { innerPadding ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            showPassagePicker || passage == null -> {
                ReadingPassagePickerBody(
                    passages = allPassages,
                    missingId = if (showPassagePicker) "" else activePassageId,
                    currentPassageId = passage?.id,
                    onSelectPassage = { pickedId ->
                        showPassagePicker = false
                        if (pickedId != passage?.id) {
                            activePassageId = pickedId
                            onOpenPassage(pickedId)
                        }
                    },
                    onBack = {
                        if (showPassagePicker && passage != null) {
                            showPassagePicker = false
                        } else {
                            onBack()
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }

            showSummary -> {
                val correctCount = questions.countIndexed { idx, q ->
                    q.id in submittedIds && selectedOptionsMap[idx] == q.correctIndex
                }
                ReadingSummaryBody(
                    passageTitle = passage.title,
                    correctCount = correctCount,
                    totalCount = questions.size,
                    savedWordsCount = savedWordsSessionCount,
                    nextPassage = nextPassage,
                    onReviewPassage = { showSummary = false },
                    onNextPassage = { next ->
                        onOpenPassage(next.id)
                    },
                    onBack = onBack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }

            else -> {
                val ext = MaterialTheme.extendedColors
                val answeredCount = submittedIds.size

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (questions.isNotEmpty()) {
                        LinearProgressIndicator(
                            progress = { (answeredCount.toFloat() / questions.size.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }

                    // Compact split/highlight/timer toolbar
                    val timerAlert = computeReadingTimerAlert(elapsedReadingSeconds, targetTimerMinutes)
                    val timerBg = when (timerAlert) {
                        ReadingTimerAlertLevel.NORMAL -> MaterialTheme.colorScheme.surfaceVariant
                        ReadingTimerAlertLevel.WARNING -> ext.warningContainer
                        ReadingTimerAlertLevel.OVERRUN -> ext.errorContainer
                    }
                    val timerFg = when (timerAlert) {
                        ReadingTimerAlertLevel.NORMAL -> MaterialTheme.colorScheme.onSurfaceVariant
                        ReadingTimerAlertLevel.WARNING -> ext.onWarningContainer
                        ReadingTimerAlertLevel.OVERRUN -> ext.onErrorContainer
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ReadingSplitMode.entries.forEach { mode ->
                                        val selected = splitMode == mode
                                        FilterChip(
                                            selected = selected,
                                            onClick = { splitModeName = mode.name },
                                            label = {
                                                Text(
                                                    text = mode.label,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        targetTimerMinutes = when (targetTimerMinutes) {
                                            8 -> 10
                                            10 -> 12
                                            else -> 8
                                        }
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    color = timerBg
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Timer,
                                            contentDescription = "Đổi mốc thời gian đọc hiểu",
                                            tint = timerFg,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = formatReadingTimerLabel(elapsedReadingSeconds, targetTimerMinutes),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = timerFg
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = isHighlightMode,
                                        onClick = { isHighlightMode = !isHighlightMode },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.BorderColor,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = if (isHighlightMode) "Đang tô sáng" else "Tô sáng từ khóa",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    )
                                    if (userHighlightedTokens.isNotEmpty()) {
                                        TextButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    repository.clearPassageHighlights(passage.id)
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "Xóa tô (${userHighlightedTokens.size})",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${fontSizeSp}sp • 1.6x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Top Panel: Interactive Passage with Tap-to-Save, User Highlights & Evidence Highlighting
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(splitMode.passageWeight)
                    ) {
                        LazyColumn(
                            state = passageListState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(
                                items = paragraphBlocks,
                                key = { _, block -> block.paragraphIndex }
                            ) { _, block ->
                                InteractiveParagraphCard(
                                    block = block,
                                    fontSizeSp = fontSizeSp,
                                    highlightedSentenceIdx = highlightedEvidenceIdx.takeIf { it >= 0 },
                                    activeTappedToken = tappedToken.takeIf { showLookupSheet },
                                    userHighlightedTokenKeys = userHighlightedTokens,
                                    onWordTapped = { token, sentence, tokenKey ->
                                        if (isHighlightMode) {
                                            coroutineScope.launch {
                                                repository.togglePassageHighlight(passage.id, tokenKey)
                                            }
                                        } else {
                                            triggerWordLookup(token, sentence)
                                        }
                                    }
                                )
                            }
                            if (highlightedEvidenceIdx >= 0) {
                                item(key = "evidence_clear_hint") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Đang tô sáng câu bằng chứng #${highlightedEvidenceIdx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.onWarningContainer
                                        )
                                        TextButton(onClick = { highlightedEvidenceIdx = -1 }) {
                                            Text("Tắt tô sáng")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    // Bottom Panel: Question Carousel & Evidence / Trap Controls
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(splitMode.questionWeight)
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        if (questions.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Bài đọc này chưa có câu hỏi kèm theo.",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Bạn vẫn có thể chạm vào bất kỳ từ nào ở trên để tra cứu offline và lưu vào hàng đợi gõ SRS.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        coroutineScope.launch {
                                            val deltaMinutes = studyTimeTracker.flushDeltaMinutes(
                                                isPomodoroFocusActive = container.pomodoroController.isFocusActive()
                                            )
                                            repository.markReadingPassageCompleted(
                                                passageId = passage.id,
                                                studyMinutesDelta = deltaMinutes
                                            )
                                            passageCompletedRecorded = true
                                            showSummary = true
                                        }
                                    }
                                ) {
                                    Text("Đánh dấu hoàn thành bài đọc")
                                }
                            }
                        } else if (currentQuestion != null) {
                            val isSubmitted = currentQuestion.id in submittedIds
                            val options = remember(currentQuestion.optionsJson) {
                                decodeReadingStringList(currentQuestion.optionsJson)
                            }
                            val trapAlert = remember(currentQuestion.prompt, options) {
                                detectAbsoluteWordTraps(currentQuestion.prompt, options)
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(questionScrollState)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Question jump strip
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    itemsIndexed(questions) { idx, q ->
                                        val isCurrent = idx == currentQuestionIdx
                                        val isDone = q.id in submittedIds
                                        val isRight = isDone && selectedOptionsMap[idx] == q.correctIndex
                                        val bg = when {
                                            isCurrent -> MaterialTheme.colorScheme.primary
                                            isDone && isRight -> ext.correctContainer
                                            isDone && !isRight -> ext.errorContainer
                                            else -> MaterialTheme.colorScheme.surface
                                        }
                                        val fg = when {
                                            isCurrent -> contrastingInkOn(bg)
                                            isDone && isRight -> ext.onCorrectContainer
                                            isDone && !isRight -> ext.onErrorContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = bg,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isCurrent) bg else MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clickable {
                                                    if (currentQuestionIdx != idx) {
                                                        currentQuestionIdx = idx
                                                        highlightedEvidenceIdx = -1
                                                        coroutineScope.launch { questionScrollState.scrollTo(0) }
                                                    }
                                                }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = fg
                                                )
                                            }
                                        }
                                    }
                                }

                                // Absolute-word trap warning chip for NOT/TRUE/EXCEPT items
                                if (trapAlert != null) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = ext.warningContainer,
                                        border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.WarningAmber,
                                                contentDescription = null,
                                                tint = ext.warning,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Cảnh báo bẫy từ tuyệt đối (${trapAlert.absoluteWords.joinToString(", ")}) ở câu ${trapAlert.triggerKeywords.joinToString("/")}: đối chiếu kỹ từng chi tiết với đoạn văn.",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = ext.onWarningContainer,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                QuestionCardView(
                                    question = currentQuestion,
                                    selectedIndex = selectedOptionsMap[currentQuestionIdx],
                                    isSubmitted = isSubmitted,
                                    onSelectOption = { idx ->
                                        if (!isSubmitted) {
                                            val updated = selectedOptionsMap.toMutableMap()
                                            updated[currentQuestionIdx] = idx
                                            selectedOptionsEncoded = encodeIntMap(updated)
                                        }
                                    },
                                    linkedPassage = null,
                                    questionNumber = currentQuestionIdx + 1,
                                    totalQuestions = questions.size,
                                    showExplanations = isSubmitted,
                                    showSavedToErrorBadge = currentQuestion.id in savedToErrorIds,
                                    showAiTutorButton = hasApiKey && isSubmitted,
                                    aiTutorLoading = aiLoadingQuestionId == currentQuestion.id,
                                    aiTutorExplanation = aiExplanations[currentQuestion.id],
                                    aiTutorError = aiErrors[currentQuestion.id],
                                    onRequestAiExplanation = { requestAiExplanationForQuestion(currentQuestion) },
                                    extraFooterContent = {
                                        val evidenceIdx = currentQuestion.evidenceSentenceIdx
                                        if (evidenceIdx != null && evidenceIdx >= 0) {
                                            val isActiveEvidence = highlightedEvidenceIdx == evidenceIdx
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            OutlinedButton(
                                                onClick = { jumpToEvidence(evidenceIdx) },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.FindInPage,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    if (isActiveEvidence) {
                                                        "Đang tô sáng bằng chứng (nhấn để tắt)"
                                                    } else {
                                                        "Xem bằng chứng trong bài đọc"
                                                    }
                                                )
                                            }
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Tap-Any-Word Offline Lookup & Save Bottom Sheet
    if (showLookupSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { dismissLookupSheet() },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            WordLookupSheetContent(
                tappedToken = tappedToken,
                enclosingSentence = tappedSentence,
                loading = lookupLoading,
                lookupResult = lookupResult,
                selectedGlossaryIndex = selectedGlossaryIndex,
                onSelectGlossaryIndex = { selectedGlossaryIndex = it },
                manualPos = manualPos,
                onManualPosChange = { manualPos = it },
                manualMeaningVi = manualMeaningVi,
                onManualMeaningViChange = { manualMeaningVi = it },
                manualIpa = manualIpa,
                onManualIpaChange = { manualIpa = it },
                ttsStatus = ttsStatus,
                onSpeak = { text, slow -> ttsManager.speak(text, slow = slow) },
                onOpenTtsSettings = { ttsManager.openTtsSettings(context) },
                savingWord = savingWord,
                saveFeedbackMessage = saveFeedbackMessage,
                onSaveWord = { word, pos, ipa, meaningVi, cefr ->
                    if (savingWord || meaningVi.isBlank()) return@WordLookupSheetContent
                    val reqToken = lookupSeq
                    val sentenceSnapshot = tappedSentence
                    savingWord = true
                    saveFeedbackMessage = null
                    coroutineScope.launch {
                        repository.saveReadingWordToVocab(
                            word = word,
                            pos = pos,
                            ipa = ipa,
                            meaningVi = meaningVi,
                            contextSentence = sentenceSnapshot,
                            cefrLevel = cefr
                        )
                        savedWordsSessionCount++
                        if (reqToken != lookupSeq) return@launch
                        lookupResult = lookupResult?.copy(alreadySavedInVocab = true)
                        saveFeedbackMessage = "Đã lưu \"$word\" vào hàng đợi gõ SRS!"
                        savingWord = false
                    }
                },
                showAiLookupButton = hasApiKey,
                aiLookupLoading = aiLookupLoading,
                aiLookupAnalysis = aiLookupAnalysis,
                aiLookupError = aiLookupError,
                onRequestAiLookup = {
                    if (aiLookupLoading) return@WordLookupSheetContent
                    val reqToken = lookupSeq
                    val requestedWord = tappedToken
                    val requestedSentence = tappedSentence
                    val candidateSnapshot = lookupResult?.matchedCandidate
                    aiLookupJob?.cancel()
                    aiLookupLoading = true
                    aiLookupError = null
                    aiLookupJob = coroutineScope.launch {
                        try {
                            val apiKey = withContext(Dispatchers.IO) {
                                container.secureKeyStore.loadApiKey()
                            }
                            if (reqToken != lookupSeq) return@launch
                            if (apiKey.isNullOrBlank()) {
                                hasApiKey = false
                                aiLookupError = "Chưa cấu hình Gemini API key."
                                return@launch
                            }
                            val promptText = "Target word: $requestedWord\nSentence: $requestedSentence"
                            container.geminiTutorClient.analyzeExternalText(
                                apiKey = apiKey,
                                pastedText = promptText
                            ).onSuccess { analysis ->
                                if (reqToken != lookupSeq) return@onSuccess
                                aiLookupAnalysis = analysis
                                val matched = analysis.extractedVocab.firstOrNull {
                                    it.word.equals(requestedWord, ignoreCase = true) ||
                                        it.word.equals(candidateSnapshot, ignoreCase = true)
                                } ?: analysis.extractedVocab.firstOrNull()
                                if (matched != null && manualMeaningVi.isBlank()) {
                                    manualPos = matched.pos
                                    manualMeaningVi = matched.meaningVi
                                    manualIpa = matched.ipa
                                }
                            }.onFailure { err ->
                                if (reqToken != lookupSeq) return@onFailure
                                aiLookupError = err.message ?: "Không thể tra cứu bằng Gia sư AI."
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } finally {
                            if (reqToken == lookupSeq) {
                                aiLookupLoading = false
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun InteractiveParagraphCard(
    block: ReadingParagraphBlock,
    fontSizeSp: Int,
    highlightedSentenceIdx: Int?,
    activeTappedToken: String?,
    userHighlightedTokenKeys: Set<String>,
    onWordTapped: (token: String, enclosingSentence: String, tokenKey: String) -> Unit
) {
    val ext = MaterialTheme.extendedColors
    val normalTextColor = MaterialTheme.colorScheme.onSurface
    val highlightBg = ext.warningContainer
    val highlightFg = ext.onWarningContainer
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val userHighlightBg = if (isDarkSurface) Color(0xFF665300) else Color(0xFFFFF176)
    val userHighlightFg = if (isDarkSurface) Color(0xFFFFF8E1) else Color(0xFF1F1A00)
    val activeWordBg = MaterialTheme.colorScheme.primaryContainer
    val activeWordFg = MaterialTheme.colorScheme.onPrimaryContainer
    val hasHighlightedSentence = highlightedSentenceIdx != null &&
        block.sentences.any { it.globalIndex == highlightedSentenceIdx }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = if (hasHighlightedSentence) highlightBg.copy(alpha = 0.25f) else Color.Transparent,
                shape = MaterialTheme.shapes.small
            )
            .padding(vertical = 4.dp, horizontal = if (hasHighlightedSentence) 6.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = if (hasHighlightedSentence) ext.warning else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.padding(top = 3.dp)
        ) {
            Text(
                text = "[${block.paragraphIndex + 1}]",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (hasHighlightedSentence) {
                    contrastingInkOn(ext.warning)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        val annotated = remember(
            block,
            highlightedSentenceIdx,
            activeTappedToken,
            userHighlightedTokenKeys,
            normalTextColor,
            highlightBg,
            highlightFg,
            userHighlightBg,
            userHighlightFg,
            activeWordBg,
            activeWordFg
        ) {
            buildInteractiveParagraphText(
                block = block,
                highlightedSentenceIdx = highlightedSentenceIdx,
                activeTappedToken = activeTappedToken,
                userHighlightedTokenKeys = userHighlightedTokenKeys,
                normalColor = normalTextColor,
                highlightBg = highlightBg,
                highlightFg = highlightFg,
                userHighlightBg = userHighlightBg,
                userHighlightFg = userHighlightFg,
                activeWordBg = activeWordBg,
                activeWordFg = activeWordFg,
                onWordTapped = onWordTapped
            )
        }

        Text(
            text = annotated,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp * 1.6f).sp,
                color = normalTextColor
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

private fun buildInteractiveParagraphText(
    block: ReadingParagraphBlock,
    highlightedSentenceIdx: Int?,
    activeTappedToken: String?,
    userHighlightedTokenKeys: Set<String>,
    normalColor: Color,
    highlightBg: Color,
    highlightFg: Color,
    userHighlightBg: Color,
    userHighlightFg: Color,
    activeWordBg: Color,
    activeWordFg: Color,
    onWordTapped: (token: String, enclosingSentence: String, tokenKey: String) -> Unit
): AnnotatedString = buildAnnotatedString {
    val raw = block.rawText
    val spans = block.sentences

    if (spans.isEmpty()) {
        val fallbackSentences = raw.split(SENTENCE_SPLIT_REGEX).filter { it.isNotEmpty() }
        var cursor = 0
        fallbackSentences.forEachIndexed { idx, sent ->
            val found = raw.indexOf(sent, startIndex = cursor)
            if (found > cursor) {
                append(raw.substring(cursor, found))
            }
            appendClickableWords(
                sliceText = sent,
                enclosingSentence = sent,
                isEvidence = false,
                activeTappedToken = activeTappedToken,
                userHighlightedTokenKeys = userHighlightedTokenKeys,
                normalColor = normalColor,
                highlightBg = highlightBg,
                highlightFg = highlightFg,
                userHighlightBg = userHighlightBg,
                userHighlightFg = userHighlightFg,
                activeWordBg = activeWordBg,
                activeWordFg = activeWordFg,
                tagPrefix = "p${block.paragraphIndex}_f$idx",
                onWordTapped = onWordTapped
            )
            cursor = if (found >= 0) found + sent.length else cursor + sent.length
        }
        if (cursor < raw.length) {
            append(raw.substring(cursor))
        }
        return@buildAnnotatedString
    }

    var cursor = 0
    for (span in spans) {
        if (span.charRangeInParagraph.first > cursor) {
            val gap = raw.substring(cursor, span.charRangeInParagraph.first)
            appendClickableWords(
                sliceText = gap,
                enclosingSentence = gap.trim().ifEmpty { span.text },
                isEvidence = false,
                activeTappedToken = activeTappedToken,
                userHighlightedTokenKeys = userHighlightedTokenKeys,
                normalColor = normalColor,
                highlightBg = highlightBg,
                highlightFg = highlightFg,
                userHighlightBg = userHighlightBg,
                userHighlightFg = userHighlightFg,
                activeWordBg = activeWordBg,
                activeWordFg = activeWordFg,
                tagPrefix = "p${block.paragraphIndex}_gap${span.globalIndex}",
                onWordTapped = onWordTapped
            )
        }
        val slice = raw.substring(span.charRangeInParagraph)
        val isEvidence = highlightedSentenceIdx == span.globalIndex
        appendClickableWords(
            sliceText = slice,
            enclosingSentence = span.text,
            isEvidence = isEvidence,
            activeTappedToken = activeTappedToken,
            userHighlightedTokenKeys = userHighlightedTokenKeys,
            normalColor = normalColor,
            highlightBg = highlightBg,
            highlightFg = highlightFg,
            userHighlightBg = userHighlightBg,
            userHighlightFg = userHighlightFg,
            activeWordBg = activeWordBg,
            activeWordFg = activeWordFg,
            tagPrefix = "p${block.paragraphIndex}_s${span.globalIndex}",
            onWordTapped = onWordTapped
        )
        cursor = span.charRangeInParagraph.last + 1
    }
    if (cursor < raw.length) {
        val tail = raw.substring(cursor)
        appendClickableWords(
            sliceText = tail,
            enclosingSentence = tail.trim(),
            isEvidence = false,
            activeTappedToken = activeTappedToken,
            userHighlightedTokenKeys = userHighlightedTokenKeys,
            normalColor = normalColor,
            highlightBg = highlightBg,
            highlightFg = highlightFg,
            userHighlightBg = userHighlightBg,
            userHighlightFg = userHighlightFg,
            activeWordBg = activeWordBg,
            activeWordFg = activeWordFg,
            tagPrefix = "p${block.paragraphIndex}_tail",
            onWordTapped = onWordTapped
        )
    }
}

private fun AnnotatedString.Builder.appendClickableWords(
    sliceText: String,
    enclosingSentence: String,
    isEvidence: Boolean,
    activeTappedToken: String?,
    userHighlightedTokenKeys: Set<String>,
    normalColor: Color,
    highlightBg: Color,
    highlightFg: Color,
    userHighlightBg: Color,
    userHighlightFg: Color,
    activeWordBg: Color,
    activeWordFg: Color,
    tagPrefix: String,
    onWordTapped: (token: String, enclosingSentence: String, tokenKey: String) -> Unit
) {
    val tokens = tokenizeSentenceForTap(sliceText)
    tokens.forEachIndexed { idx, token ->
        val baseStyle = if (isEvidence) {
            SpanStyle(
                background = highlightBg,
                color = highlightFg,
                fontWeight = FontWeight.Medium,
                textDecoration = TextDecoration.None
            )
        } else {
            SpanStyle(
                color = normalColor,
                textDecoration = TextDecoration.None
            )
        }

        if (!token.isWord) {
            pushStyle(baseStyle)
            append(token.text)
            pop()
        } else {
            val tokenKey = "${tagPrefix}_w$idx"
            val isTapped = activeTappedToken != null && activeTappedToken.equals(token.text, ignoreCase = true)
            val isUserHighlighted = tokenKey in userHighlightedTokenKeys
            val wordStyle = when {
                isTapped -> SpanStyle(
                    background = activeWordBg,
                    color = activeWordFg,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline
                )
                isUserHighlighted -> SpanStyle(
                    background = userHighlightBg,
                    color = userHighlightFg,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.None
                )
                else -> baseStyle
            }
            val link = LinkAnnotation.Clickable(
                tag = tokenKey,
                styles = TextLinkStyles(style = wordStyle),
                linkInteractionListener = {
                    onWordTapped(token.text, enclosingSentence, tokenKey)
                }
            )
            pushLink(link)
            append(token.text)
            pop()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordLookupSheetContent(
    tappedToken: String,
    enclosingSentence: String,
    loading: Boolean,
    lookupResult: ReadingWordLookupResult?,
    selectedGlossaryIndex: Int,
    onSelectGlossaryIndex: (Int) -> Unit,
    manualPos: String,
    onManualPosChange: (String) -> Unit,
    manualMeaningVi: String,
    onManualMeaningViChange: (String) -> Unit,
    manualIpa: String,
    onManualIpaChange: (String) -> Unit,
    ttsStatus: TtsStatus,
    onSpeak: (String, Boolean) -> Unit,
    onOpenTtsSettings: () -> Unit,
    savingWord: Boolean,
    saveFeedbackMessage: String?,
    onSaveWord: (word: String, pos: String, ipa: String, meaningVi: String, cefr: String) -> Unit,
    showAiLookupButton: Boolean,
    aiLookupLoading: Boolean,
    aiLookupAnalysis: ExternalTextAnalysis?,
    aiLookupError: String?,
    onRequestAiLookup: () -> Unit
) {
    val ext = MaterialTheme.extendedColors
    val glossaryMatches: List<OfflineGlossaryEntity> = lookupResult?.glossaryMatches.orEmpty()
    val vocabMatch = lookupResult?.vocabMatch
    val displayLemma = lookupResult?.matchedCandidate?.takeIf { it.isNotBlank() } ?: tappedToken
    val activeGlossary = glossaryMatches.getOrNull(selectedGlossaryIndex) ?: glossaryMatches.firstOrNull()
    val hasOfflineMatch = activeGlossary != null || vocabMatch != null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header row: word + lemma + CEFR
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeGlossary?.lemma ?: vocabMatch?.word ?: displayLemma,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!tappedToken.equals(displayLemma, ignoreCase = true)) {
                    Text(
                        text = "Dạng trong bài: \"$tappedToken\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            val cefrBadge = activeGlossary?.cefrLevel?.takeIf { it.isNotBlank() }
                ?: vocabMatch?.cefrLevel?.takeIf { it.isNotBlank() }
            if (cefrBadge != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = cefrBadge,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // TTS controls
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = { onSpeak(activeGlossary?.lemma ?: vocabMatch?.word ?: tappedToken, false) },
                enabled = ttsStatus == TtsStatus.READY
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Nghe (1.0x)")
            }
            OutlinedButton(
                onClick = { onSpeak(activeGlossary?.lemma ?: vocabMatch?.word ?: tappedToken, true) },
                enabled = ttsStatus == TtsStatus.READY
            ) {
                Icon(
                    imageVector = Icons.Outlined.SlowMotionVideo,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Chậm (0.75x)")
            }
            if (ttsStatus == TtsStatus.MISSING_VOICE) {
                TextButton(onClick = onOpenTtsSettings) {
                    Text("Cài giọng EN offline")
                }
            }
        }

        // Enclosing context sentence
        if (enclosingSentence.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Câu ngữ cảnh (tự động gắn làm câu điền từ SRS)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = enclosingSentence,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
            return@Column
        }

        if (hasOfflineMatch) {
            if (glossaryMatches.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    glossaryMatches.forEachIndexed { idx, entry ->
                        FilterChip(
                            selected = idx == selectedGlossaryIndex,
                            onClick = { onSelectGlossaryIndex(idx) },
                            label = { Text(entry.pos) }
                        )
                    }
                }
            }

            val shownPos = activeGlossary?.pos ?: vocabMatch?.pos.orEmpty()
            val shownIpa = activeGlossary?.ipa?.takeIf { it.isNotBlank() } ?: vocabMatch?.ipa.orEmpty()
            val shownMeaning = activeGlossary?.meaningVi ?: vocabMatch?.meaningVi.orEmpty()
            val shownCefr = activeGlossary?.cefrLevel?.takeIf { it.isNotBlank() }
                ?: vocabMatch?.cefrLevel?.takeIf { it.isNotBlank() }
                ?: "B2"

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = shownPos,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (shownIpa.isNotBlank()) {
                            Text(
                                text = shownIpa,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = shownMeaning,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (lookupResult?.alreadySavedInVocab == true) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.correctContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkAdded,
                            contentDescription = null,
                            tint = ext.correct,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = saveFeedbackMessage ?: "Đã có trong kho từ / hàng đợi gõ SRS.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.onCorrectContainer
                        )
                    }
                }
            } else {
                Button(
                    onClick = {
                        onSaveWord(
                            activeGlossary?.lemma ?: vocabMatch?.word ?: displayLemma,
                            shownPos,
                            shownIpa,
                            shownMeaning,
                            shownCefr
                        )
                    },
                    enabled = !savingWord,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (savingWord) "Đang lưu..." else "Lưu vào hàng đợi gõ SRS")
                }
            }
        } else {
            // Quick-note fallback form when not in offline glossary/vocab
            Surface(
                shape = MaterialTheme.shapes.small,
                color = ext.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Chưa có trong từ điển offline. Bạn có thể ghi chú nhanh nghĩa tiếng Việt để lưu vào SRS.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.onWarningContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("n", "v", "adj", "adv", "phrase").forEach { posOption ->
                    FilterChip(
                        selected = manualPos == posOption,
                        onClick = { onManualPosChange(posOption) },
                        label = { Text(posOption) }
                    )
                }
            }

            OutlinedTextField(
                value = manualMeaningVi,
                onValueChange = onManualMeaningViChange,
                label = { Text("Nghĩa tiếng Việt") },
                placeholder = { Text("Ví dụ: giảm nhẹ, cải thiện") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = manualIpa,
                onValueChange = onManualIpaChange,
                label = { Text("IPA (tùy chọn)") },
                placeholder = { Text("/ˈmɪt.ɪ.ɡeɪt/") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (lookupResult?.alreadySavedInVocab == true && saveFeedbackMessage != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.correctContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = saveFeedbackMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.onCorrectContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Button(
                    onClick = {
                        onSaveWord(
                            displayLemma,
                            manualPos.ifBlank { "n/v" },
                            manualIpa,
                            manualMeaningVi.trim(),
                            "B2"
                        )
                    },
                    enabled = !savingWord && manualMeaningVi.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (savingWord) "Đang lưu..." else "Lưu vào hàng đợi gõ SRS")
                }
            }

            if (showAiLookupButton) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                OutlinedButton(
                    onClick = onRequestAiLookup,
                    enabled = !aiLookupLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (aiLookupLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Gia sư AI đang tra...")
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tra bằng Gia sư AI")
                    }
                }
            }

            if (aiLookupError != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = aiLookupError,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (aiLookupAnalysis != null) {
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
                            text = "Gợi ý từ Gia sư AI (BYOK)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = aiLookupAnalysis.summaryVi,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadingPassagePickerBody(
    passages: List<ReadingPassageEntity>,
    missingId: String,
    currentPassageId: String? = null,
    onSelectPassage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.extendedColors
    if (passages.isEmpty()) {
        Column(
            modifier = modifier.padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Chưa có bài đọc nào",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (missingId.isNotBlank()) {
                    "Không tìm thấy bài đọc \"$missingId\". Hãy nạp gói dữ liệu hoặc quay lại."
                } else {
                    "Hãy đồng bộ gói bài đọc hoặc nhập JSON từ tab Kho & AI."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onBack) {
                Text("Quay lại")
            }
        }
    } else {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Chọn bài đọc để bắt đầu",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (missingId.isNotBlank()) {
                        Text(
                            text = "Không tìm thấy bài \"$missingId\". Chọn một bài đọc có sẵn bên dưới:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(passages, key = { it.id }) { item ->
                val isCurrent = item.id == currentPassageId
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectPassage(item.id) },
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        width = if (isCurrent) 2.dp else 1.dp,
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (item.completed) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = ext.correctContainer
                                ) {
                                    Text(
                                        text = "Đã đọc",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = ext.onCorrectContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SmallTagChip(item.cefrLevel)
                            SmallTagChip(item.textType)
                            SmallTagChip(item.phase)
                            SmallTagChip("${item.wordCount} từ")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingSummaryBody(
    passageTitle: String,
    correctCount: Int,
    totalCount: Int,
    savedWordsCount: Int,
    nextPassage: ReadingPassageEntity?,
    onReviewPassage: () -> Unit,
    onNextPassage: (ReadingPassageEntity) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.extendedColors
    val pct = if (totalCount == 0) 100 else ((correctCount * 100f) / totalCount).roundToInt()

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
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = ext.correct,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "Hoàn thành Block 3!",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = passageTitle,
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
                        ReadingSummaryRow(
                            label = "Kết quả câu hỏi",
                            value = if (totalCount == 0) "Đọc tự do" else "$correctCount/$totalCount ($pct%)"
                        )
                        ReadingSummaryRow(
                            label = "Từ đã lưu vào SRS",
                            value = "$savedWordsCount từ"
                        )
                        ReadingSummaryRow(
                            label = "Tiến độ hôm nay",
                            value = "Đã xong Đọc hiểu"
                        )
                    }
                }
                if (nextPassage != null) {
                    Button(
                        onClick = { onNextPassage(nextPassage) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Bài tiếp theo: ${nextPassage.title}")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReviewPassage,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Xem lại bài")
                    }
                    if (nextPassage == null) {
                        Button(
                            onClick = onBack,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Về trang chủ")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onBack,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Quay lại")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingSummaryRow(label: String, value: String) {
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

@Composable
private fun SmallTagChip(text: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private inline fun <T> List<T>.countIndexed(predicate: (index: Int, T) -> Boolean): Int {
    var count = 0
    for (i in indices) {
        if (predicate(i, this[i])) count++
    }
    return count
}

private fun contrastingInkOn(background: Color): Color =
    if (background.luminance() > 0.20f) Color(0xFF0F172A) else Color.White

private fun decodeReadingStringList(rawJson: String): List<String> = try {
    PackValidator.json.decodeFromString<List<String>>(rawJson)
} catch (_: Exception) {
    emptyList()
}
