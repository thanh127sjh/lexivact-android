package com.lexivact.app.ui.grammar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewCarousel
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexivact.app.AppContainer
import com.lexivact.app.data.local.GrammarModuleEntity
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.domain.diagnostic.DiagnosticEngine
import com.lexivact.app.domain.diagnostic.MasteryTier
import com.lexivact.app.domain.diagnostic.RoadmapWeekPlan
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.QuestionType
import com.lexivact.app.domain.model.TrapRowDto
import com.lexivact.app.service.StudyTimeTracker
import com.lexivact.app.ui.theme.extendedColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val OptionLetters = listOf("A", "B", "C", "D")
private val OrderingLetters = listOf("a", "b", "c", "d", "e", "f", "g")
private val LeadingLetterPrefixRegex = Regex("^[a-gA-G][.)]\\s+")

private data class ThptDrillMeta(
    val type: QuestionType,
    val title: String,
    val description: String,
    val quotaLabel: String
)

private val ThptDrillCards = listOf(
    ThptDrillMeta(
        type = QuestionType.THPT_AD_CLOZE,
        title = "Đọc điền quảng cáo",
        description = "Điền từ/cụm từ trong văn bản quảng cáo theo cấu trúc đề minh họa QĐ 764.",
        quotaLabel = "6 câu / đề chuẩn"
    ),
    ThptDrillMeta(
        type = QuestionType.THPT_LEAFLET_CLOZE,
        title = "Đọc điền tờ rơi",
        description = "Luyện lượng từ, cụm động từ, liên từ và cấu trúc hướng dẫn cộng đồng.",
        quotaLabel = "6 câu / đề chuẩn"
    ),
    ThptDrillMeta(
        type = QuestionType.THPT_ORDERING,
        title = "Sắp xếp hội thoại & văn bản",
        description = "Đọc các thẻ câu a–e và chọn đúng trật tự mạch lạc trong 4 phương án A/B/C/D.",
        quotaLabel = "5 câu / đề chuẩn"
    ),
    ThptDrillMeta(
        type = QuestionType.THPT_CLAUSE_INSERT,
        title = "Chèn mệnh đề / câu",
        description = "Hoàn thiện liên kết đại từ, mệnh đề quan hệ và mạch ý trong đoạn văn.",
        quotaLabel = "5 câu / đề chuẩn"
    ),
    ThptDrillMeta(
        type = QuestionType.THPT_READING,
        title = "Đọc hiểu 10 câu (Pha 2)",
        description = "Luyện bài đọc học thuật 10 câu chuẩn đề THPTQG 2027 với tra từ chạm và bằng chứng câu.",
        quotaLabel = "10 câu / đề chuẩn"
    )
)

// =====================================================================
// 1. Grammar Roadmap Screen (Phase 1 12-week + 16 modules + Phase 2 Hub)
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrammarRoadmapScreen(
    container: AppContainer,
    onOpenGrammarLesson: (moduleId: String) -> Unit,
    onOpenThptDrill: (questionType: String) -> Unit,
    onOpenReadingStudio: (passageId: String) -> Unit = {},
    onOpenDiagnosticRetake: () -> Unit = {},
    onOpenCustomMixer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val repository = container.studyRepository
    val profileFlow = remember(repository) { repository.observeProfile() }
    val modulesFlow = remember(repository) { repository.observeGrammarModules() }
    val profile by profileFlow.collectAsState(initial = null)
    val modules by modulesFlow.collectAsState(initial = emptyList())

    var selectedViewPhaseName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedViewPhase = selectedViewPhaseName?.let { name ->
        ExamPhase.entries.firstOrNull { it.name == name }
    }
    val activePhase = selectedViewPhase ?: if (profile?.currentPhase == ExamPhase.THPTQG.name) {
        ExamPhase.THPTQG
    } else {
        ExamPhase.VACT
    }

    var thptCounts by remember { mutableStateOf<Map<QuestionType, Int>>(emptyMap()) }
    var thptReadingPassageId by remember { mutableStateOf("thpt_drill_read_01") }
    LaunchedEffect(repository) {
        thptCounts = repository.getStandaloneQuestionCountsByType()
        val standaloneThptPassage = repository.getStandaloneReadingPassages(ExamPhase.THPTQG).firstOrNull()
        if (standaloneThptPassage != null) {
            thptReadingPassageId = standaloneThptPassage.id
        }
    }

    val modulesById = remember(modules) { modules.associateBy { it.id } }
    val tierMap = remember(modules) {
        modules.associate { it.id to parseMasteryTier(it.masteryTier) }
    }
    val orderedByPriorityIds = remember(modules) {
        val gaps = modules.filter { parseMasteryTier(it.masteryTier) == MasteryTier.GAP }.map { it.id }
        val rusty = modules.filter { parseMasteryTier(it.masteryTier) == MasteryTier.RUSTY }.map { it.id }
        val solid = modules.filter { parseMasteryTier(it.masteryTier) == MasteryTier.SOLID }.map { it.id }
        gaps + rusty + solid
    }
    val roadmapWeeks = remember(orderedByPriorityIds, tierMap) {
        DiagnosticEngine.buildTwelveWeekRoadmap(orderedByPriorityIds, tierMap)
    }
    val masteredCount = remember(modules) { modules.count { it.mastered } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Lộ trình & Chuyên đề",
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (modules.isNotEmpty() && activePhase == ExamPhase.VACT) {
                            Text(
                                text = "Đã vững $masteredCount/${modules.size} chuyên đề ngữ pháp",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = activePhase == ExamPhase.VACT,
                            onClick = { selectedViewPhaseName = ExamPhase.VACT.name },
                            label = { Text("Pha 1: V-ACT (12 tuần)") }
                        )
                        FilterChip(
                            selected = activePhase == ExamPhase.THPTQG,
                            onClick = { selectedViewPhaseName = ExamPhase.THPTQG.name },
                            label = { Text("Pha 2: THPTQG QĐ 764") }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onOpenCustomMixer,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Luyện trộn theo dạng")
                        }
                        OutlinedButton(
                            onClick = onOpenDiagnosticRetake,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Chẩn đoán 28 câu")
                        }
                    }
                }
            }

            if (activePhase == ExamPhase.VACT) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Bản đồ 12 tuần thích ứng",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(end = 8.dp)
                        ) {
                            items(roadmapWeeks, key = { it.weekNumber }) { week ->
                                RoadmapWeekCard(
                                    week = week,
                                    modulesById = modulesById,
                                    onOpenModule = onOpenGrammarLesson
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Danh sách chuyên đề (${modules.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Chạm để học 5 phút",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (modules.isEmpty()) {
                    item {
                        EmptyInfoCard(
                            title = "Chưa có dữ liệu chuyên đề",
                            body = "Hãy kiểm tra gói học liệu offline hoặc nhập gói LexiVactPackV1 trong tab Kho & AI."
                        )
                    }
                } else {
                    items(modules, key = { it.id }) { module ->
                        GrammarModuleListCard(
                            module = module,
                            onClick = { onOpenGrammarLesson(module.id) }
                        )
                    }
                }
            } else {
                item {
                    ThptPhaseBannerCard()
                }

                items(ThptDrillCards, key = { it.type.name }) { meta ->
                    val count = thptCounts[meta.type] ?: 0
                    ThptDrillLauncherCard(
                        meta = meta,
                        availableCount = count,
                        onStart = {
                            if (meta.type == QuestionType.THPT_READING) {
                                onOpenReadingStudio(thptReadingPassageId)
                            } else {
                                onOpenThptDrill(meta.type.name)
                            }
                        }
                    )
                }

                if (modules.isNotEmpty()) {
                    item {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = "Ôn lại chuyên đề nền tảng (${modules.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(modules, key = { "thpt_${it.id}" }) { module ->
                        GrammarModuleListCard(
                            module = module,
                            onClick = { onOpenGrammarLesson(module.id) }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun RoadmapWeekCard(
    week: RoadmapWeekPlan,
    modulesById: Map<String, GrammarModuleEntity>,
    onOpenModule: (String) -> Unit
) {
    val firstModuleId = week.focusModuleIds.firstOrNull()
    Card(
        modifier = Modifier
            .width(232.dp)
            .clickable(enabled = firstModuleId != null) {
                if (firstModuleId != null) onOpenModule(firstModuleId)
            },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Tuần ${week.weekNumber}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "${week.readingCount} bài đọc",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = week.phaseTitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (week.focusModuleIds.isEmpty()) {
                Text(
                    text = "Tổng ôn tốc độ, sửa lỗi 1–3–7 và thi thử.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                val names = week.focusModuleIds.take(3).map { id ->
                    modulesById[id]?.title ?: id
                }
                Text(
                    text = names.joinToString(" • ") +
                        if (week.focusModuleIds.size > 3) " +${week.focusModuleIds.size - 3}" else "",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (week.hasMiniMock) {
                    ToneChip(
                        text = "Mini-Mock",
                        containerColor = MaterialTheme.extendedColors.warningContainer,
                        contentColor = MaterialTheme.extendedColors.onWarningContainer
                    )
                }
                if (week.hasFullMock) {
                    ToneChip(
                        text = "Full-Mock 30 câu",
                        containerColor = MaterialTheme.extendedColors.correctContainer,
                        contentColor = MaterialTheme.extendedColors.onCorrectContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun GrammarModuleListCard(
    module: GrammarModuleEntity,
    onClick: () -> Unit
) {
    val tier = parseMasteryTier(module.masteryTier)
    val ext = MaterialTheme.extendedColors
    val (tierLabel, tierBg, tierFg) = when (tier) {
        MasteryTier.SOLID -> Triple("Vững", ext.correctContainer, ext.onCorrectContainer)
        MasteryTier.RUSTY -> Triple("Gỉ nền", ext.warningContainer, ext.onWarningContainer)
        MasteryTier.GAP -> Triple("Hổng ưu tiên", ext.errorContainer, ext.onErrorContainer)
    }

    val masteryPercent = when {
        module.practiceTotal > 0 -> ((module.practiceCorrect * 100f) / module.practiceTotal).roundToInt().coerceIn(0, 100)
        module.mastered -> 100
        else -> 0
    }
    val masteryFraction = masteryPercent / 100f
    val progressLabel = when {
        module.practiceTotal > 0 -> "$masteryPercent% (${module.practiceCorrect}/${module.practiceTotal})"
        module.mastered -> "100% (chẩn đoán)"
        else -> "Chưa luyện"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${module.orderIndex}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Text(
                    text = module.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                ToneChip(text = tierLabel, containerColor = tierBg, contentColor = tierFg)
            }

            Text(
                text = module.coreIdeaVi,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LinearProgressIndicator(
                    progress = { masteryFraction },
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = when {
                        masteryPercent >= 80 -> ext.correct
                        masteryPercent >= 50 -> ext.warning
                        else -> MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Text(
                    text = progressLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ThptPhaseBannerCard() {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Cầu nối THPTQG 2027 (Quyết định 764/QĐ-BGDĐT)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "Luyện riêng 5 dạng đề mới hoàn toàn trắc nghiệm A/B/C/D, không chứa câu hỏi phát âm hay trọng âm cô lập.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun ThptDrillLauncherCard(
    meta: ThptDrillMeta,
    availableCount: Int,
    onStart: () -> Unit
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
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = meta.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                ToneChip(
                    text = meta.quotaLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = meta.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (availableCount > 0) "Sẵn sàng: $availableCount câu" else "Chưa có câu hỏi nạp sẵn",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (availableCount > 0) {
                        MaterialTheme.extendedColors.correct
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Button(
                    onClick = onStart,
                    enabled = availableCount > 0,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Luyện ngay")
                }
            }
        }
    }
}

// =====================================================================
// 2. Grammar 5-Min Micro-Lesson Screen (6-Column Trap Matrix)
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrammarMicroLessonScreen(
    container: AppContainer,
    moduleId: String,
    onBack: () -> Unit,
    onStartDrill: (moduleId: String, difficulty: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var module by remember(moduleId) { mutableStateOf<GrammarModuleEntity?>(null) }
    var starterCount by remember(moduleId) { mutableIntStateOf(0) }
    var advancedCount by remember(moduleId) { mutableIntStateOf(0) }
    var isLoading by remember(moduleId) { mutableStateOf(true) }
    var swipeMode by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(moduleId) {
        isLoading = true
        try {
            module = container.database.grammarModuleDao().getById(moduleId)
            starterCount = container.studyRepository.getQuestionsForModule(moduleId, "STARTER").size
            advancedCount = container.studyRepository.getQuestionsForModule(moduleId, "ADVANCED").size
        } finally {
            isLoading = false
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = module?.title ?: "Bài học 5 phút",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
        },
        bottomBar = {
            val loaded = module
            if (loaded != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val starterLabelCount = if (starterCount > 0) starterCount else loaded.starterQuestionCount
                        val advancedLabelCount = if (advancedCount > 0) advancedCount else loaded.advancedQuestionCount
                        Button(
                            onClick = { onStartDrill(loaded.id, "STARTER") },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "Luyện khởi động ($starterLabelCount câu)",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { onStartDrill(loaded.id, "ADVANCED") },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "Nâng cao ($advancedLabelCount câu)",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
                    CircularProgressIndicator()
                }
            }

            module == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyInfoCard(
                        title = "Không tìm thấy chuyên đề",
                        body = "Chuyên đề '$moduleId' chưa có trong cơ sở dữ liệu."
                    )
                }
            }

            else -> {
                val loaded = module!!
                val formulas = remember(loaded.formulaAndSignalsJson) {
                    decodeStringList(loaded.formulaAndSignalsJson)
                }
                val trapRows = remember(loaded.trapMatrixJson) {
                    decodeTrapRows(loaded.trapMatrixJson)
                }
                val tier = parseMasteryTier(loaded.masteryTier)
                val ext = MaterialTheme.extendedColors
                val (tierText, tierBg, tierFg) = when (tier) {
                    MasteryTier.SOLID -> Triple("Vững", ext.correctContainer, ext.onCorrectContainer)
                    MasteryTier.RUSTY -> Triple("Gỉ nền", ext.warningContainer, ext.onWarningContainer)
                    MasteryTier.GAP -> Triple("Hổng ưu tiên", ext.errorContainer, ext.onErrorContainer)
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ToneChip(
                            text = "Chuyên đề #${loaded.orderIndex}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        ToneChip(text = tierText, containerColor = tierBg, contentColor = tierFg)
                        if (loaded.practiceTotal > 0) {
                            val pct = ((loaded.practiceCorrect * 100f) / loaded.practiceTotal).roundToInt()
                            ToneChip(
                                text = "Chính xác $pct%",
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Core idea card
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lightbulb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Ý cốt lõi (đọc nhanh 1 phút)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = loaded.coreIdeaVi,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Formulas & Signals card
                    if (formulas.isNotEmpty()) {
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
                                Text(
                                    text = "Công thức & Dấu hiệu nhận diện",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                formulas.forEach { bullet ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = "•",
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = bullet,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 6-Column Trap Matrix
                    if (trapRows.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ma trận bẫy 6 cột (${trapRows.size} bẫy)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            TextButton(onClick = { swipeMode = !swipeMode }) {
                                Icon(
                                    imageVector = if (swipeMode) Icons.Outlined.ViewAgenda else Icons.Outlined.ViewCarousel,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (swipeMode) "Xem tất cả" else "Vuốt thẻ")
                            }
                        }

                        if (swipeMode) {
                            val pagerState = rememberPagerState(pageCount = { trapRows.size })
                            HorizontalPager(
                                state = pagerState,
                                contentPadding = PaddingValues(end = if (trapRows.size > 1) 18.dp else 0.dp),
                                pageSpacing = 10.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) { page ->
                                TrapMatrixSixColCard(
                                    index = page + 1,
                                    total = trapRows.size,
                                    row = trapRows[page],
                                    initiallyExpanded = true
                                )
                            }
                            if (trapRows.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    repeat(trapRows.size) { dotIdx ->
                                        val isActive = dotIdx == pagerState.currentPage
                                        Box(
                                            modifier = Modifier
                                                .padding(horizontal = 3.dp)
                                                .size(if (isActive) 8.dp else 6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isActive) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.outlineVariant
                                                )
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Vuốt ngang (${pagerState.currentPage + 1}/${trapRows.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            trapRows.forEachIndexed { idx, row ->
                                TrapMatrixSixColCard(
                                    index = idx + 1,
                                    total = trapRows.size,
                                    row = row,
                                    initiallyExpanded = idx == 0
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun TrapMatrixSixColCard(
    index: Int,
    total: Int,
    row: TrapRowDto,
    initiallyExpanded: Boolean
) {
    var expanded by remember(index, row.signal) { mutableStateOf(initiallyExpanded) }
    val ext = MaterialTheme.extendedColors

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    ToneChip(
                        text = "Bẫy $index/$total",
                        containerColor = ext.warningContainer,
                        contentColor = ext.onWarningContainer
                    )
                    Text(
                        text = row.signal,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (expanded) 3 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Thu gọn" else "Mở rộng",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TrapColumnBlock("1. Dấu hiệu", row.signal, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface)
                    TrapColumnBlock("2. Hay nhầm", row.commonMistake, ext.errorContainer, ext.onErrorContainer)
                    TrapColumnBlock("3. Lý do", row.reason, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface)
                    TrapColumnBlock("4. Quy tắc đúng", row.rule, ext.correctContainer, ext.onCorrectContainer)
                    TrapColumnBlock("5. Ví dụ đối chiếu", row.contrastExample, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    TrapColumnBlock("6. Câu tự kiểm tra", row.selfCheck, ext.warningContainer, ext.onWarningContainer)
                }
            }
        }
    }
}

@Composable
private fun TrapColumnBlock(
    label: String,
    value: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = contentColor.copy(alpha = 0.85f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor
            )
        }
    }
}

// =====================================================================
// 3. Question Drill Screen (Grammar Modules & THPTQG Format Drills)
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionDrillScreen(
    container: AppContainer,
    moduleId: String,
    difficulty: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    customTypesCsv: String? = null,
    customCount: Int = 10,
    customFilterName: String = com.lexivact.app.data.repository.CustomDrillFilter.ALL.name,
    customSeed: Long = 0L
) {
    val scope = rememberCoroutineScope()
    val studyTimeTracker = remember { StudyTimeTracker() }
    var hasApiKey by remember { mutableStateOf(false) }
    val matchedTypeDrill = remember(moduleId) {
        QuestionType.entries.firstOrNull { it.name == moduleId }
    }
    val customTypes = remember(customTypesCsv) {
        customTypesCsv
            ?.split(',')
            ?.mapNotNull { token -> QuestionType.entries.firstOrNull { it.name == token.trim() } }
            ?.toSet()
            .orEmpty()
    }
    val customFilter = remember(customFilterName) {
        com.lexivact.app.data.repository.CustomDrillFilter.entries
            .firstOrNull { it.name == customFilterName }
            ?: com.lexivact.app.data.repository.CustomDrillFilter.ALL
    }
    val isCustomMixerMode = customTypes.isNotEmpty()

    LaunchedEffect(Unit) {
        hasApiKey = try {
            withContext(Dispatchers.IO) {
                !container.secureKeyStore.loadApiKey().isNullOrBlank()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            false
        }
    }

    var mixSessionSeed by rememberSaveable(customTypesCsv, customCount, customFilterName, customSeed) {
        mutableLongStateOf(if (customSeed != 0L) customSeed else System.currentTimeMillis())
    }

    var isLoading by remember(moduleId, difficulty, customTypesCsv, customCount, customFilterName, mixSessionSeed) { mutableStateOf(true) }
    var screenTitle by remember(moduleId, customTypesCsv) { mutableStateOf("Luyện tập") }
    var questions by remember(moduleId, difficulty, customTypesCsv, customCount, customFilterName, mixSessionSeed) { mutableStateOf<List<QuestionEntity>>(emptyList()) }
    var passagesById by remember(moduleId, difficulty, customTypesCsv, customCount, customFilterName, mixSessionSeed) { mutableStateOf<Map<String, ReadingPassageEntity>>(emptyMap()) }

    val drillKey = if (isCustomMixerMode) {
        "MIX|$customTypesCsv|$customCount|$customFilterName|$mixSessionSeed"
    } else {
        "$moduleId|$difficulty"
    }
    var lastLoadedKey by rememberSaveable { mutableStateOf("") }
    var currentIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedOption by rememberSaveable { mutableStateOf<Int?>(null) }
    var isSubmitted by rememberSaveable { mutableStateOf(false) }
    var savedToError by rememberSaveable { mutableStateOf(false) }
    var correctCount by rememberSaveable { mutableIntStateOf(0) }
    var wrongLoggedCount by rememberSaveable { mutableIntStateOf(0) }
    var sessionFinished by rememberSaveable { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val aiExplanations = remember { mutableStateMapOf<String, String>() }
    val aiErrors = remember { mutableStateMapOf<String, String>() }
    var aiLoadingQuestionId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(moduleId, difficulty, customTypesCsv, customCount, customFilterName, mixSessionSeed) {
        isLoading = true
        try {
            val loadedQuestions = if (isCustomMixerMode) {
                screenTitle = if (customTypes.size == 1) {
                    val onlyType = customTypes.single()
                    "Luyện riêng: ${questionTypeLabel(onlyType)}"
                } else {
                    "Luyện trộn (${customTypes.size} dạng • $customCount câu)"
                }
                container.studyRepository.buildCustomMixedDrill(
                    types = customTypes,
                    count = customCount,
                    filter = customFilter,
                    seed = mixSessionSeed
                )
            } else if (matchedTypeDrill != null) {
                screenTitle = ThptDrillCards.firstOrNull { it.type == matchedTypeDrill }?.title
                    ?: matchedTypeDrill.name
                container.studyRepository.getStandaloneQuestionsByType(matchedTypeDrill)
            } else {
                val mod = container.database.grammarModuleDao().getById(moduleId)
                screenTitle = mod?.title ?: "Luyện tập ngữ pháp"
                val filtered = container.studyRepository.getQuestionsForModule(
                    moduleId = moduleId,
                    difficulty = difficulty.takeIf { it.isNotBlank() && it != "ALL" }
                )
                if (filtered.isNotEmpty()) {
                    filtered
                } else {
                    container.studyRepository.getQuestionsForModule(moduleId, null)
                }
            }

            questions = loadedQuestions
            val passageIds = loadedQuestions.mapNotNull { it.passageId }.distinct()
            if (passageIds.isNotEmpty()) {
                val map = mutableMapOf<String, ReadingPassageEntity>()
                for (pid in passageIds) {
                    container.database.readingPassageDao().getById(pid)?.let { map[pid] = it }
                }
                passagesById = map
            } else {
                passagesById = emptyMap()
            }

            if (lastLoadedKey != drillKey) {
                currentIndex = 0
                selectedOption = null
                isSubmitted = false
                savedToError = false
                correctCount = 0
                wrongLoggedCount = 0
                sessionFinished = false
                lastLoadedKey = drillKey
            } else if (loadedQuestions.isNotEmpty()) {
                currentIndex = currentIndex.coerceIn(0, loadedQuestions.lastIndex)
            }
        } finally {
            isLoading = false
        }
    }

    val currentQuestion = questions.getOrNull(currentIndex)

    fun submitCurrentAnswer() {
        val question = currentQuestion ?: return
        val chosen = selectedOption ?: return
        if (isSubmitted || isSubmitting) return
        val isLast = currentIndex >= questions.lastIndex

        isSubmitting = true
        scope.launch {
            try {
                val studyMinutesDelta = studyTimeTracker.flushDeltaMinutes(
                    isPomodoroFocusActive = container.pomodoroController.isFocusActive()
                )
                val outcome = container.studyRepository.recordQuestionAnswer(
                    question = question,
                    selectedOptionIndex = chosen,
                    markGrammarBlockDone = isLast,
                    studyMinutesDelta = studyMinutesDelta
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

    fun requestAiExplanation(question: QuestionEntity) {
        val chosen = selectedOption ?: return
        val options = decodeStringList(question.optionsJson)
        aiLoadingQuestionId = question.id
        aiErrors.remove(question.id)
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
                    hasApiKey = false
                    aiErrors[question.id] = "Chưa cấu hình Gemini API key trong tab Kho & AI."
                    return@launch
                }
                val result = container.geminiTutorClient.explainMistake(
                    apiKey = apiKey,
                    questionPrompt = question.prompt,
                    options = options,
                    correctIndex = question.correctIndex,
                    chosenIndex = chosen,
                    trapTag = question.trapTag
                )
                result.onSuccess { text ->
                    aiExplanations[question.id] = text
                }.onFailure { err ->
                    aiErrors[question.id] = err.message ?: "Không thể lấy giải thích từ Gia sư AI."
                }
            } catch (ce: CancellationException) {
                throw ce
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
                            text = screenTitle,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (questions.isNotEmpty() && !sessionFinished) {
                            val modeSubtitle = if (isCustomMixerMode) {
                                when (customFilter) {
                                    com.lexivact.app.data.repository.CustomDrillFilter.ALL -> "Trộn ngẫu nhiên"
                                    com.lexivact.app.data.repository.CustomDrillFilter.UNSEEN_FIRST -> "Ưu tiên chưa sai"
                                    com.lexivact.app.data.repository.CustomDrillFilter.MISTAKES_ONLY -> "Chỉ câu từng sai"
                                }
                            } else {
                                difficultyDisplayLabel(difficulty)
                            }
                            Text(
                                text = "Câu ${currentIndex + 1}/${questions.size} • $modeSubtitle",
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
        },
        bottomBar = {
            if (!isLoading && currentQuestion != null && !sessionFinished) {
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
                                onClick = { submitCurrentAnswer() },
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
                                        sessionFinished = true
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
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (!isLoading && questions.isNotEmpty() && !sessionFinished) {
                LinearProgressIndicator(
                    progress = {
                        ((currentIndex + if (isSubmitted) 1 else 0).toFloat() / questions.size.toFloat())
                            .coerceIn(0f, 1f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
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

                questions.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyInfoCard(
                            title = "Chưa có câu hỏi",
                            body = "Không tìm thấy câu hỏi cho bộ luyện tập này. Hãy nạp thêm gói nội dung hoặc thử chuyên đề khác.",
                            buttonLabel = "Quay lại",
                            onButtonClick = onBack
                        )
                    }
                }

                sessionFinished -> {
                    DrillSummaryCard(
                        title = screenTitle,
                        correctCount = correctCount,
                        totalCount = questions.size,
                        wrongLoggedCount = wrongLoggedCount,
                        onRetry = {
                            if (isCustomMixerMode) {
                                mixSessionSeed += 1L
                            }
                            currentIndex = 0
                            selectedOption = null
                            isSubmitted = false
                            savedToError = false
                            correctCount = 0
                            wrongLoggedCount = 0
                            sessionFinished = false
                        },
                        onDone = onBack
                    )
                }

                currentQuestion != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                            showSavedToErrorBadge = savedToError,
                            showAiTutorButton = hasApiKey && isSubmitted,
                            aiTutorLoading = aiLoadingQuestionId == currentQuestion.id,
                            aiTutorExplanation = aiExplanations[currentQuestion.id],
                            aiTutorError = aiErrors[currentQuestion.id],
                            onRequestAiExplanation = { requestAiExplanation(currentQuestion) }
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DrillSummaryCard(
    title: String,
    correctCount: Int,
    totalCount: Int,
    wrongLoggedCount: Int,
    onRetry: () -> Unit,
    onDone: () -> Unit
) {
    val pct = if (totalCount == 0) 0 else ((correctCount * 100f) / totalCount).roundToInt()
    val mastered = DiagnosticEngine.isModuleMastered(correctCount, totalCount)
    val ext = MaterialTheme.extendedColors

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
                    tint = if (mastered) ext.correct else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = if (mastered) "Đạt chuẩn Vững!" else "Hoàn thành lượt luyện!",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = title,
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
                        SummaryPair("Số câu đúng", "$correctCount/$totalCount ($pct%)")
                        SummaryPair("Lưu vào Sổ lỗi 1–3–7", "$wrongLoggedCount câu")
                        SummaryPair(
                            "Trạng thái chuyên đề",
                            if (mastered) "Đạt ≥80%" else "Cần ôn lại câu sai"
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Replay,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Luyện lại")
                    }
                    Button(
                        onClick = onDone,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Hoàn tất")
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryPair(label: String, value: String) {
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

// =====================================================================
// 4. Reusable Multi-Format Question Card Renderer (Tasks 11, 12, 13)
// =====================================================================

/**
 * Reusable question renderer supporting all V-ACT and THPTQG QĐ 764 formats.
 * Reused across [QuestionDrillScreen], Error Notebook (Task 12), and Mock Exam (Task 13).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionCardView(
    question: QuestionEntity,
    selectedIndex: Int?,
    isSubmitted: Boolean,
    onSelectOption: (Int) -> Unit,
    modifier: Modifier = Modifier,
    linkedPassage: ReadingPassageEntity? = null,
    questionNumber: Int? = null,
    totalQuestions: Int? = null,
    showExplanations: Boolean = isSubmitted,
    showSavedToErrorBadge: Boolean = false,
    showAiTutorButton: Boolean = false,
    aiTutorLoading: Boolean = false,
    aiTutorExplanation: String? = null,
    aiTutorError: String? = null,
    onRequestAiExplanation: (() -> Unit)? = null,
    extraFooterContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val qType = remember(question.type) {
        QuestionType.entries.firstOrNull { it.name == question.type } ?: QuestionType.VACT_WORD_CHOICE
    }
    val segments = remember(question.segmentsJson) { decodeStringList(question.segmentsJson) }
    val options = remember(question.optionsJson) { decodeStringList(question.optionsJson) }
    val explanations = remember(question.optionExplanationsJson) {
        decodeStringList(question.optionExplanationsJson)
    }
    val isCorrect = isSubmitted && selectedIndex == question.correctIndex
    val ext = MaterialTheme.extendedColors

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Metadata badges
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (questionNumber != null) {
                ToneChip(
                    text = if (totalQuestions != null) "Câu $questionNumber/$totalQuestions" else "Câu $questionNumber",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            ToneChip(
                text = questionTypeLabel(qType),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (question.sourceLabel.isNotBlank()) {
                ToneChip(
                    text = question.sourceLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Linked passage box for THPTQG Ad/Leaflet Cloze, Clause Insert, or Reading
        if (linkedPassage != null) {
            LinkedPassageCard(passage = linkedPassage)
        }

        // Prompt card customized per QuestionType
        when (qType) {
            QuestionType.VACT_ERROR_ID -> {
                ErrorIdPromptCard(
                    prompt = question.prompt,
                    segments = segments,
                    selectedIndex = selectedIndex,
                    correctIndex = question.correctIndex,
                    isSubmitted = isSubmitted,
                    onTapSegment = { idx ->
                        if (!isSubmitted) onSelectOption(idx)
                    }
                )
            }

            QuestionType.VACT_CLOSEST_MEANING -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Câu gốc (chọn câu gần nghĩa nhất):",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = question.prompt,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = 24.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            QuestionType.THPT_ORDERING -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = question.prompt,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        segments.forEachIndexed { idx, rawSegment ->
                            val letter = OrderingLetters.getOrElse(idx) { "${idx + 1}" }
                            val cleaned = rawSegment.trim().replaceFirst(LeadingLetterPrefixRegex, "")
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = letter,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Text(
                                        text = cleaned,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // VACT_WORD_CHOICE, THPT_AD_CLOZE, THPT_LEAFLET_CLOZE, THPT_CLAUSE_INSERT, VACT_READING, THPT_READING
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = buildStyledPromptWithBlanks(
                            prompt = question.prompt,
                            blankColor = MaterialTheme.colorScheme.primary
                        ),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 16.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        // 4-Choice A/B/C/D options
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { idx, optText ->
                val isSelected = selectedIndex == idx
                val isRightOption = idx == question.correctIndex
                val bgColor = when {
                    isSubmitted && isRightOption -> ext.correctContainer
                    isSubmitted && isSelected && !isRightOption -> ext.errorContainer
                    isSelected -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surface
                }
                val borderColor = when {
                    isSubmitted && isRightOption -> ext.correct
                    isSubmitted && isSelected && !isRightOption -> ext.error
                    isSelected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                val textColor = when {
                    isSubmitted && isRightOption -> ext.onCorrectContainer
                    isSubmitted && isSelected && !isRightOption -> ext.onErrorContainer
                    isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = bgColor,
                    border = BorderStroke(if (isSelected || (isSubmitted && isRightOption)) 1.5.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isSubmitted) { onSelectOption(idx) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(
                                    color = if (isSelected || (isSubmitted && isRightOption)) borderColor
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = OptionLetters.getOrElse(idx) { "${idx + 1}" },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (isSelected || (isSubmitted && isRightOption)) {
                                    contrastingInkOn(borderColor)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(
                            text = optText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSubmitted && isRightOption) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Đáp án đúng",
                                tint = ext.correct,
                                modifier = Modifier.size(20.dp)
                            )
                        } else if (isSubmitted && isSelected && !isRightOption) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Đáp án sai",
                                tint = ext.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Post-submit review & explanations
        if (isSubmitted && showExplanations) {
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
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (isCorrect) ext.correctContainer else ext.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isCorrect) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = if (isCorrect) ext.correct else ext.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isCorrect) {
                                    "Chính xác! Đáp án đúng là ${OptionLetters.getOrElse(question.correctIndex) { "" }}"
                                } else {
                                    "Chưa đúng • Đáp án đúng là ${OptionLetters.getOrElse(question.correctIndex) { "" }}"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isCorrect) ext.onCorrectContainer else ext.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ToneChip(
                            text = "Bẫy: ${friendlyTrapLabel(question.trapTag)}",
                            containerColor = ext.warningContainer,
                            contentColor = ext.onWarningContainer
                        )
                        if (!isCorrect && showSavedToErrorBadge) {
                            ToneChip(
                                text = "Đã lưu vào Sổ lỗi 1-3-7",
                                containerColor = ext.errorContainer,
                                contentColor = ext.onErrorContainer
                            )
                        }
                    }

                    // Special logic-flip contrast callout for VACT_CLOSEST_MEANING
                    if (qType == QuestionType.VACT_CLOSEST_MEANING) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Soi bẫy đảo logic",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Đối chiếu chủ thể, phủ định, động từ khuyết thiếu và thì giữa câu gốc với phương án nhiễu (${friendlyTrapLabel(question.trapTag)}).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    // All 4 option explanations
                    if (explanations.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Giải thích chi tiết cả 4 phương án",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        explanations.forEachIndexed { idx, expText ->
                            val isRight = idx == question.correctIndex
                            val isChosenWrong = selectedIndex == idx && !isRight
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = when {
                                    isRight -> ext.correctContainer
                                    isChosenWrong -> ext.errorContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                            append("${OptionLetters.getOrElse(idx) { "${idx + 1}" }}. ")
                                        }
                                        append(expText)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when {
                                        isRight -> ext.onCorrectContainer
                                        isChosenWrong -> ext.onErrorContainer
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    // Optional BYOK Gemini Tutor button (shown only if key exists)
                    if (showAiTutorButton && onRequestAiExplanation != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        if (aiTutorExplanation == null) {
                            OutlinedButton(
                                onClick = onRequestAiExplanation,
                                enabled = !aiTutorLoading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (aiTutorLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Gia sư AI đang phân tích...")
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Hỏi Gia sư AI giải thích sâu")
                                }
                            }
                        }
                        if (aiTutorError != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = ext.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiTutorError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        if (aiTutorExplanation != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Gia sư AI (BYOK)",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Text(
                                        text = aiTutorExplanation,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }

                    extraFooterContent?.invoke(this)
                }
            }
        }
    }
}

@Composable
private fun LinkedPassageCard(passage: ReadingPassageEntity) {
    val paragraphs = remember(passage.paragraphsJson) { decodeStringList(passage.paragraphsJson) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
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
                Text(
                    text = passage.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                ToneChip(
                    text = "${passage.textType} • ${passage.cefrLevel}",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            paragraphs.forEach { para ->
                Text(
                    text = buildStyledPromptWithBlanks(para, MaterialTheme.colorScheme.primary),
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ErrorIdPromptCard(
    prompt: String,
    segments: List<String>,
    selectedIndex: Int?,
    correctIndex: Int,
    isSubmitted: Boolean,
    onTapSegment: (Int) -> Unit
) {
    val ext = MaterialTheme.extendedColors
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val defaultUnderline = MaterialTheme.colorScheme.secondary

    val matchResult = remember(prompt, segments) {
        findSequentialSegmentRanges(prompt, segments)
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
                text = "Chạm trực tiếp vào cụm gạch chân (A/B/C/D) sai hoặc chọn nút bên dưới:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (matchResult != null) {
                val annotatedSentence = buildAnnotatedString {
                    var cursor = 0
                    matchResult.forEach { (segIdx, range) ->
                        if (range.first > cursor) {
                            append(prompt.substring(cursor, range.first))
                        }
                        val segText = prompt.substring(range.first, range.last + 1)
                        val isSelected = selectedIndex == segIdx
                        val isRight = segIdx == correctIndex

                        val spanBg = when {
                            isSubmitted && isRight -> ext.correctContainer
                            isSubmitted && isSelected && !isRight -> ext.errorContainer
                            isSelected -> primaryContainer
                            else -> Color.Transparent
                        }
                        val spanFg = when {
                            isSubmitted && isRight -> ext.onCorrectContainer
                            isSubmitted && isSelected && !isRight -> ext.onErrorContainer
                            isSelected -> onPrimaryContainer
                            else -> defaultUnderline
                        }
                        val style = SpanStyle(
                            color = spanFg,
                            background = spanBg,
                            fontWeight = FontWeight.Bold,
                            textDecoration = TextDecoration.Underline
                        )
                        val link = LinkAnnotation.Clickable(
                            tag = "error_seg_$segIdx",
                            styles = TextLinkStyles(style = style),
                            linkInteractionListener = {
                                if (!isSubmitted) onTapSegment(segIdx)
                            }
                        )
                        withLink(link) {
                            append("(${OptionLetters[segIdx]}) $segText")
                        }
                        cursor = range.last + 1
                    }
                    if (cursor < prompt.length) {
                        append(prompt.substring(cursor))
                    }
                }
                Text(
                    text = annotatedSentence,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        lineHeight = 27.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        lineHeight = 26.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (segments.size == 4) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        segments.forEachIndexed { idx, seg ->
                            val isSelected = selectedIndex == idx
                            val isRight = idx == correctIndex
                            val borderColor = when {
                                isSubmitted && isRight -> ext.correct
                                isSubmitted && isSelected && !isRight -> ext.error
                                isSelected -> primary
                                else -> MaterialTheme.colorScheme.outline
                            }
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = when {
                                    isSubmitted && isRight -> ext.correctContainer
                                    isSubmitted && isSelected && !isRight -> ext.errorContainer
                                    isSelected -> primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier
                                    .border(1.dp, borderColor, MaterialTheme.shapes.small)
                                    .clickable(enabled = !isSubmitted) { onTapSegment(idx) }
                            ) {
                                Text(
                                    text = "(${OptionLetters[idx]}) $seg",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = TextDecoration.Underline
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
private fun ToneChip(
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
private fun EmptyInfoCard(
    title: String,
    body: String,
    buttonLabel: String? = null,
    onButtonClick: (() -> Unit)? = null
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
            if (buttonLabel != null && onButtonClick != null) {
                Button(
                    onClick = onButtonClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(buttonLabel)
                }
            }
        }
    }
}

internal fun findSequentialSegmentRanges(
    prompt: String,
    segments: List<String>
): List<Pair<Int, IntRange>>? {
    if (segments.size != 4) return null
    val results = mutableListOf<Pair<Int, IntRange>>()
    var searchFrom = 0
    for ((idx, seg) in segments.withIndex()) {
        val needle = seg.trim()
        if (needle.isEmpty()) return null
        val startsWithWordChar = needle.first().isLetterOrDigit() || needle.first() == '\''
        val endsWithWordChar = needle.last().isLetterOrDigit() || needle.last() == '\''
        val matchedRange = if (startsWithWordChar || endsWithWordChar) {
            val prefix = if (startsWithWordChar) "(?<![A-Za-z0-9'])" else ""
            val suffix = if (endsWithWordChar) "(?![A-Za-z0-9'])" else ""
            val regex = Regex(prefix + Regex.escape(needle) + suffix, RegexOption.IGNORE_CASE)
            regex.find(prompt, startIndex = searchFrom)?.range
        } else {
            val start = prompt.indexOf(needle, startIndex = searchFrom, ignoreCase = true)
            if (start == -1) null else start until (start + needle.length)
        }
        if (matchedRange == null) return null
        results.add(idx to matchedRange)
        searchFrom = matchedRange.last + 1
    }
    return results
}

private fun contrastingInkOn(background: Color): Color =
    if (background.luminance() > 0.20f) Color(0xFF0F172A) else Color.White

private fun difficultyDisplayLabel(difficulty: String): String = when (difficulty.uppercase()) {
    "ALL" -> "Tất cả"
    "STARTER" -> "Khởi động"
    "ADVANCED" -> "Nâng cao"
    else -> difficulty
}

private fun buildStyledPromptWithBlanks(prompt: String, blankColor: Color): AnnotatedString {
    val blankRegex = Regex("_{3,}|\\(\\d+\\)\\s*_{2,}")
    val matches = blankRegex.findAll(prompt).toList()
    if (matches.isEmpty()) return AnnotatedString(prompt)
    return buildAnnotatedString {
        var cursor = 0
        matches.forEach { m ->
            if (m.range.first > cursor) {
                append(prompt.substring(cursor, m.range.first))
            }
            withStyle(
                SpanStyle(
                    color = blankColor,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                )
            ) {
                append("  ${m.value}  ")
            }
            cursor = m.range.last + 1
        }
        if (cursor < prompt.length) {
            append(prompt.substring(cursor))
        }
    }
}

private fun questionTypeLabel(type: QuestionType): String = when (type) {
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

private fun friendlyTrapLabel(trapTag: String): String = when (trapTag.uppercase()) {
    "SUBJECT_VERB_AGREEMENT" -> "Hòa hợp S–V"
    "WORD_FORM" -> "Từ loại"
    "COLLOCATION" -> "Cụm từ cố định"
    "TENSE_SEQUENCE" -> "Phối thì"
    "LOGIC_FLIP" -> "Đảo logic câu"
    "NEGATION_FLIP" -> "Bẫy phủ định"
    "MODAL_SHIFT" -> "Lệch động từ khuyết thiếu"
    "PASSIVE_ACTIVE" -> "Chủ động ↔ Bị động"
    "DISCOURSE_COHESION" -> "Liên kết mạch văn"
    "QUANTIFIER" -> "Lượng từ"
    "PREPOSITION" -> "Giới từ"
    "RELATIVE_CLAUSE" -> "Mệnh đề quan hệ"
    "CONJUNCTION" -> "Liên từ"
    "VOCAB_IN_CONTEXT" -> "Nghĩa từ theo ngữ cảnh"
    else -> trapTag
}

private fun parseMasteryTier(raw: String): MasteryTier =
    MasteryTier.entries.firstOrNull { it.name == raw } ?: MasteryTier.RUSTY

private fun decodeStringList(rawJson: String): List<String> = try {
    PackValidator.json.decodeFromString<List<String>>(rawJson)
} catch (_: Exception) {
    emptyList()
}

private fun decodeTrapRows(rawJson: String): List<TrapRowDto> = try {
    PackValidator.json.decodeFromString<List<TrapRowDto>>(rawJson)
} catch (_: Exception) {
    emptyList()
}
