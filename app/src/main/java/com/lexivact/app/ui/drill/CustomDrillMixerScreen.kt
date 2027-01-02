package com.lexivact.app.ui.drill

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lexivact.app.AppContainer
import com.lexivact.app.data.repository.CustomDrillFilter
import com.lexivact.app.domain.model.QuestionType

private data class MixerTypeOption(
    val type: QuestionType,
    val titleVi: String,
    val groupLabel: String
)

private data class MixerPreset(
    val title: String,
    val subtitle: String,
    val types: List<QuestionType>,
    val count: Int,
    val filter: CustomDrillFilter = CustomDrillFilter.ALL
)

private val MixerTypeOptions = listOf(
    MixerTypeOption(QuestionType.VACT_WORD_CHOICE, "Điền từ / Ngữ pháp (V-ACT)", "V-ACT"),
    MixerTypeOption(QuestionType.VACT_ERROR_ID, "Tìm lỗi sai (Error ID)", "V-ACT"),
    MixerTypeOption(QuestionType.VACT_CLOSEST_MEANING, "Câu đồng nghĩa (Closest)", "V-ACT"),
    MixerTypeOption(QuestionType.VACT_READING, "Đọc hiểu V-ACT", "V-ACT"),
    MixerTypeOption(QuestionType.THPT_AD_CLOZE, "Điền quảng cáo (Ad Cloze)", "THPTQG"),
    MixerTypeOption(QuestionType.THPT_LEAFLET_CLOZE, "Điền tờ rơi (Leaflet)", "THPTQG"),
    MixerTypeOption(QuestionType.THPT_ORDERING, "Sắp xếp hội thoại/đoạn", "THPTQG"),
    MixerTypeOption(QuestionType.THPT_CLAUSE_INSERT, "Điền cụm/mệnh đề", "THPTQG"),
    MixerTypeOption(QuestionType.THPT_READING, "Đọc hiểu THPTQG", "THPTQG")
)

private val QuickMixerPresets = listOf(
    MixerPreset(
        title = "10 câu Error ID",
        subtitle = "Săn bẫy tìm lỗi sai V-ACT",
        types = listOf(QuestionType.VACT_ERROR_ID),
        count = 10
    ),
    MixerPreset(
        title = "10 câu Closest Meaning",
        subtitle = "Viết lại & đồng nghĩa V-ACT",
        types = listOf(QuestionType.VACT_CLOSEST_MEANING),
        count = 10
    ),
    MixerPreset(
        title = "15 câu Mix V-ACT",
        subtitle = "Trộn đều 3 dạng trắc nghiệm câu đơn",
        types = listOf(
            QuestionType.VACT_WORD_CHOICE,
            QuestionType.VACT_ERROR_ID,
            QuestionType.VACT_CLOSEST_MEANING
        ),
        count = 15
    ),
    MixerPreset(
        title = "15 câu Mix THPTQG",
        subtitle = "Quảng cáo + Tờ rơi + Sắp xếp + Chèn mệnh đề",
        types = listOf(
            QuestionType.THPT_AD_CLOZE,
            QuestionType.THPT_LEAFLET_CLOZE,
            QuestionType.THPT_ORDERING,
            QuestionType.THPT_CLAUSE_INSERT
        ),
        count = 15
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomDrillMixerScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onStartMixedDrill: (typesCsv: String, count: Int, filter: CustomDrillFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    var countsByType by remember { mutableStateOf<Map<QuestionType, Int>>(emptyMap()) }
    var activeErrorCount by remember { mutableIntStateOf(0) }
    var selectedCount by rememberSaveable { mutableIntStateOf(10) }
    var selectedFilterName by rememberSaveable { mutableStateOf(CustomDrillFilter.ALL.name) }
    var selectedTypesCsv by rememberSaveable {
        mutableStateOf("${QuestionType.VACT_ERROR_ID.name},${QuestionType.VACT_CLOSEST_MEANING.name}")
    }
    val selectedTypes = remember(selectedTypesCsv) {
        selectedTypesCsv
            .split(',')
            .mapNotNull { token -> QuestionType.entries.firstOrNull { it.name == token.trim() } }
            .distinct()
    }

    fun setSelectedTypes(types: List<QuestionType>) {
        selectedTypesCsv = types.distinct().joinToString(",") { it.name }
    }

    val selectedFilter = CustomDrillFilter.entries.firstOrNull { it.name == selectedFilterName }
        ?: CustomDrillFilter.ALL

    LaunchedEffect(container.studyRepository) {
        countsByType = container.studyRepository.getStandaloneQuestionCountsByType()
        activeErrorCount = container.studyRepository.getUnresolvedErrorsForExport().size
    }

    val availableInSelection = remember(countsByType, selectedTypes) {
        selectedTypes.sumOf { countsByType[it] ?: 0 }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Luyện trộn theo dạng câu hỏi",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Độc lập với chuyên đề • Không trùng câu đề thi thử",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val effectiveMax = availableInSelection.coerceAtMost(selectedCount)
                    Button(
                        onClick = {
                            val csv = selectedTypes.joinToString(",") { it.name }
                            onStartMixedDrill(csv, selectedCount, selectedFilter)
                        },
                        enabled = selectedTypes.isNotEmpty() && availableInSelection > 0,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (selectedTypes.isEmpty()) {
                                "Chọn ít nhất 1 dạng câu hỏi"
                            } else {
                                "Bắt đầu luyện ($effectiveMax câu)"
                            }
                        )
                    }
                    Text(
                        text = "Kho khớp lựa chọn hiện có $availableInSelection câu thực hành độc lập.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Chế độ bấm nhanh",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    QuickMixerPresets.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { preset ->
                                Card(
                                    onClick = {
                                        val csv = preset.types.joinToString(",") { it.name }
                                        onStartMixedDrill(csv, preset.count, preset.filter)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = preset.title,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = preset.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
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
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Tự trộn dạng câu hỏi",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        listOf("V-ACT", "THPTQG").forEach { group ->
                            Text(
                                text = "Nhóm $group",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MixerTypeOptions.filter { it.groupLabel == group }.forEach { opt ->
                                    val count = countsByType[opt.type] ?: 0
                                    val isSelected = opt.type in selectedTypes
                                    FilterChip(
                                        selected = isSelected,
                                        enabled = count > 0,
                                        onClick = {
                                            if (isSelected) {
                                                setSelectedTypes(selectedTypes.filter { it != opt.type })
                                            } else {
                                                setSelectedTypes(selectedTypes + opt.type)
                                            }
                                        },
                                        leadingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Outlined.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        label = { Text("${opt.titleVi} ($count)") }
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    setSelectedTypes(
                                        listOf(
                                            QuestionType.VACT_WORD_CHOICE,
                                            QuestionType.VACT_ERROR_ID,
                                            QuestionType.VACT_CLOSEST_MEANING
                                        )
                                    )
                                }
                            ) {
                                Text("Chọn V-ACT")
                            }
                            OutlinedButton(
                                onClick = {
                                    setSelectedTypes(
                                        listOf(
                                            QuestionType.THPT_AD_CLOZE,
                                            QuestionType.THPT_LEAFLET_CLOZE,
                                            QuestionType.THPT_ORDERING,
                                            QuestionType.THPT_CLAUSE_INSERT
                                        )
                                    )
                                }
                            ) {
                                Text("Chọn THPTQG")
                            }
                        }
                    }
                }
            }

            item {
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
                        Text(
                            text = "Số lượng câu hỏi",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 15, 20).forEach { n ->
                                FilterChip(
                                    selected = selectedCount == n,
                                    onClick = { selectedCount = n },
                                    label = { Text("$n câu") }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Ưu tiên nguồn câu hỏi",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedFilter == CustomDrillFilter.ALL,
                                onClick = { selectedFilterName = CustomDrillFilter.ALL.name },
                                label = { Text("Trộn ngẫu nhiên") }
                            )
                            FilterChip(
                                selected = selectedFilter == CustomDrillFilter.UNSEEN_FIRST,
                                onClick = { selectedFilterName = CustomDrillFilter.UNSEEN_FIRST.name },
                                label = { Text("Ưu tiên câu chưa sai") }
                            )
                            FilterChip(
                                selected = selectedFilter == CustomDrillFilter.MISTAKES_ONLY,
                                onClick = { selectedFilterName = CustomDrillFilter.MISTAKES_ONLY.name },
                                label = { Text("Chỉ câu từng sai ($activeErrorCount)") }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
