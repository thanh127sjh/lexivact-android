package com.lexivact.app.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lexivact.app.AppContainer
import com.lexivact.app.data.local.DiagnosticSnapshotEntity
import com.lexivact.app.domain.analytics.HeatmapDayCell
import com.lexivact.app.domain.analytics.PacingStatus
import com.lexivact.app.domain.analytics.QuestionTypeAnalytics
import com.lexivact.app.domain.analytics.StudyAnalyticsEngine
import com.lexivact.app.domain.analytics.TopTrapStat
import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.ui.home.formatEpochDayShort
import com.lexivact.app.ui.theme.extendedColors
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val HeatmapDayFormatter = DateTimeFormatter.ofPattern("dd/MM")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnalyticsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenErrorNotebook: () -> Unit,
    onOpenDiagnosticRetake: () -> Unit,
    modifier: Modifier = Modifier
) {
    val repository = container.studyRepository
    val dashboardFlow = remember(repository) { repository.observeDashboard() }
    val logsFlow = remember(repository) { repository.observeAllDailyLogs() }
    val attemptsFlow = remember(repository) { repository.observeAllMockAttempts() }
    val errorsFlow = remember(repository) { repository.observeAllErrors() }
    val snapshotsFlow = remember(repository) { repository.observeDiagnosticSnapshots() }

    val dashboard by dashboardFlow.collectAsState(initial = null)
    val dailyLogs by logsFlow.collectAsState(initial = emptyList())
    val attempts by attemptsFlow.collectAsState(initial = emptyList())
    val allErrors by errorsFlow.collectAsState(initial = emptyList())
    val snapshots by snapshotsFlow.collectAsState(initial = emptyList())

    val todayEpochDay = dashboard?.todayEpochDay ?: remember {
        LocalDate.now(ZoneId.systemDefault()).toEpochDay()
    }
    var selectedPhaseName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedPhase = remember(selectedPhaseName, dashboard?.profile?.currentPhase) {
        val raw = selectedPhaseName ?: dashboard?.profile?.currentPhase
        if (raw == ExamPhase.THPTQG.name) ExamPhase.THPTQG else ExamPhase.VACT
    }

    val heatmapCells = remember(dailyLogs, todayEpochDay) {
        StudyAnalyticsEngine.buildNinetyDayHeatmap(dailyLogs, todayEpochDay)
    }
    var selectedCellIndex by rememberSaveable { mutableIntStateOf(-1) }
    val activeCell = remember(heatmapCells, selectedCellIndex) {
        heatmapCells.getOrNull(selectedCellIndex) ?: heatmapCells.lastOrNull()
    }

    val typeAnalytics = remember(attempts, selectedPhase) {
        StudyAnalyticsEngine.aggregateMockTypeAnalytics(attempts, selectedPhase)
    }
    val topTraps = remember(allErrors) {
        StudyAnalyticsEngine.computeTopTraps(allErrors, limit = 5)
    }

    val totalMinutes90 = remember(heatmapCells) { heatmapCells.sumOf { it.studyMinutes } }
    val activeDays90 = remember(heatmapCells) { heatmapCells.count { it.intensityLevel > 0 } }
    val ext = MaterialTheme.extendedColors

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Thống kê & Tiến độ", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Phân tích 90 ngày ôn tập thực tế",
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Summary 2x2 Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AnalyticsStatCard(
                            label = "Tổng phút (91 ngày)",
                            value = "${totalMinutes90}p",
                            subtext = "Mục tiêu ${dashboard?.profile?.dailyStudyMinutesTarget ?: 90}p/ngày",
                            icon = Icons.Outlined.Assessment,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        AnalyticsStatCard(
                            label = "Số ngày có học",
                            value = "$activeDays90/91",
                            subtext = "Chuỗi dài nhất: ${dashboard?.profile?.longestStreak ?: 0}",
                            icon = Icons.Outlined.LocalFireDepartment,
                            tint = ext.warning,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AnalyticsStatCard(
                            label = "Dự đoán V-ACT",
                            value = "${dashboard?.predictedVactScore ?: 0}/30",
                            subtext = "Mốc mục tiêu 25+/30",
                            icon = Icons.Outlined.TrackChanges,
                            tint = ext.correct,
                            modifier = Modifier.weight(1f)
                        )
                        AnalyticsStatCard(
                            label = "Số đề đã làm",
                            value = "${attempts.size}",
                            subtext = "Lỗi đang mở: ${dashboard?.activeErrorCount ?: 0}",
                            icon = Icons.Outlined.Speed,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 90-day Heatmap card
            item {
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
                            text = "Bản đồ nhiệt 90 ngày (13 tuần)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Chạm vào bất kỳ ô ngày nào để xem chi tiết số phút và khối học.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val levelColors = listOf(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                            ext.correct
                        )

                        HeatmapGridCanvas(
                            cells = heatmapCells,
                            selectedIndex = if (selectedCellIndex in heatmapCells.indices) selectedCellIndex else heatmapCells.lastIndex,
                            levelColors = levelColors,
                            selectionStrokeColor = MaterialTheme.colorScheme.onSurface,
                            onSelectIndex = { selectedCellIndex = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(148.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "13 tuần trước → Hôm nay",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("Ít", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                levelColors.forEach { c ->
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(c, RoundedCornerShape(2.dp))
                                    )
                                }
                                Text("Nhiều", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        activeCell?.let { cell ->
                            val dateStr = LocalDate.ofEpochDay(cell.epochDay).format(HeatmapDayFormatter)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "$dateStr • ${cell.studyMinutes} phút • ${cell.completedBlocks}/3 khối • ${cell.vocabTypedCount} từ gõ • ${cell.drillAnsweredCount} câu luyện",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Accuracy & Pacing section
            item {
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
                            text = "Tỷ lệ đúng & Tốc độ theo dạng câu",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedPhase == ExamPhase.VACT,
                                onClick = { selectedPhaseName = ExamPhase.VACT.name },
                                label = { Text("V-ACT") }
                            )
                            FilterChip(
                                selected = selectedPhase == ExamPhase.THPTQG,
                                onClick = { selectedPhaseName = ExamPhase.THPTQG.name },
                                label = { Text("THPTQG") }
                            )
                        }

                        if (typeAnalytics.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Chưa có dữ liệu thi thử cho giai đoạn ${if (selectedPhase == ExamPhase.VACT) "V-ACT" else "THPTQG"}. Hãy làm ít nhất 1 đề hoặc Mini-Mock để mở biểu đồ tốc độ.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            typeAnalytics.forEachIndexed { idx, row ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                QuestionTypeMetricRow(metric = row)
                            }
                        }
                    }
                }
            }

            // Top 5 Recurring Traps
            item {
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = ext.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Top 5 lỗi bẫy hay gặp",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (topTraps.isEmpty()) {
                            Text(
                                text = "Chưa ghi nhận lỗi sai đang mở — tiếp tục giữ phong độ!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                topTraps.forEach { stat ->
                                    TrapStatPill(stat = stat)
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenErrorNotebook,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Mở Sổ lỗi 1–3–7")
                        }
                    }
                }
            }

            // Diagnostic Snapshots History
            item {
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Lịch sử Chẩn đoán định kỳ",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (snapshots.isEmpty()) {
                            Text(
                                text = "Chưa có bản ghi lịch sử Chẩn đoán nào. Khi bạn thi lại 28 câu, kết quả sẽ được so sánh với mức nền hiện tại (${dashboard?.profile?.diagnosticBaselineOutOf30 ?: 0}/30).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            snapshots.forEachIndexed { idx, snap ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                SnapshotHistoryRow(snapshot = snap)
                            }
                        }

                        Button(
                            onClick = onOpenDiagnosticRetake,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Thi lại Chẩn đoán (28 câu)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsStatCard(
    label: String,
    value: String,
    subtext: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtext,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HeatmapGridCanvas(
    cells: List<HeatmapDayCell>,
    selectedIndex: Int,
    levelColors: List<Color>,
    selectionStrokeColor: Color,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = 7
    val cols = ((cells.size + rows - 1) / rows).coerceAtLeast(1)

    Canvas(
        modifier = modifier.pointerInput(cells, cols) {
            detectTapGestures { tapOffset ->
                val gapPx = 4.dp.toPx()
                val cellWidth = (size.width - gapPx * (cols - 1)) / cols.toFloat()
                val cellHeight = (size.height - gapPx * (rows - 1)) / rows.toFloat()
                val col = (tapOffset.x / (cellWidth + gapPx)).toInt().coerceIn(0, cols - 1)
                val row = (tapOffset.y / (cellHeight + gapPx)).toInt().coerceIn(0, rows - 1)
                val index = col * rows + row
                if (index in cells.indices) {
                    onSelectIndex(index)
                }
            }
        }
    ) {
        val gapPx = 4.dp.toPx()
        val cellWidth = (size.width - gapPx * (cols - 1)) / cols.toFloat()
        val cellHeight = (size.height - gapPx * (rows - 1)) / rows.toFloat()
        val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())

        cells.forEachIndexed { idx, cell ->
            val col = idx / rows
            val row = idx % rows
            val x = col * (cellWidth + gapPx)
            val y = row * (cellHeight + gapPx)
            val fillColor = levelColors.getOrElse(cell.intensityLevel.coerceIn(0, 4)) {
                levelColors.first()
            }
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(x, y),
                size = Size(cellWidth, cellHeight),
                cornerRadius = corner
            )
            if (idx == selectedIndex) {
                drawRoundRect(
                    color = selectionStrokeColor,
                    topLeft = Offset(x, y),
                    size = Size(cellWidth, cellHeight),
                    cornerRadius = corner,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun QuestionTypeMetricRow(metric: QuestionTypeAnalytics) {
    val ext = MaterialTheme.extendedColors
    val (statusLabel, statusBg, statusFg) = when (metric.pacingStatus) {
        PacingStatus.ON_PACE -> Triple("Đạt tốc độ", ext.correctContainer, ext.onCorrectContainer)
        PacingStatus.SLIGHTLY_SLOW -> Triple("Hơi chậm", ext.warningContainer, ext.onWarningContainer)
        PacingStatus.TOO_SLOW -> Triple("Quá giờ", ext.errorContainer, ext.onErrorContainer)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = metric.labelVi,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = statusBg
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = statusFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        LinearProgressIndicator(
            progress = { metric.avgAccuracyPercent / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            color = if (metric.avgAccuracyPercent >= 80) ext.correct else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Đúng TB: ${metric.avgAccuracyPercent}% (${metric.sampleAttempts} lượt)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${metric.avgSecondsPerQuestion}s/câu (chuẩn ≤${metric.targetSecondsPerQuestion}s)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TrapStatPill(stat: TopTrapStat) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.extendedColors.warningContainer
    ) {
        Text(
            text = "${stat.trapTag} (${stat.activeCount} câu • ${stat.totalWrongCount} lần sai)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.extendedColors.onWarningContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun SnapshotHistoryRow(snapshot: DiagnosticSnapshotEntity) {
    val ext = MaterialTheme.extendedColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "${if (snapshot.isInitial) "Đầu vào" else "Thi lại"} • ${formatEpochDayShort(snapshot.epochDay)}",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Vững: ${snapshot.solidCount} • Rỉ: ${snapshot.rustyCount} • Hổng: ${snapshot.gapCount}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = ext.correctContainer
        ) {
            Text(
                text = "${snapshot.estimatedBaselineOutOf30}/30",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = ext.onCorrectContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}
