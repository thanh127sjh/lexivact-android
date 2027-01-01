package com.lexivact.app.ui.pomodoro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AvTimer
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lexivact.app.service.PomodoroMode
import com.lexivact.app.service.PomodoroPreset
import com.lexivact.app.service.PomodoroSessionController
import com.lexivact.app.service.PomodoroStatus
import com.lexivact.app.service.PomodoroUiState
import com.lexivact.app.ui.theme.extendedColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PomodoroBottomSheet(
    controller: PomodoroSessionController,
    todayStudyMinutes: Int,
    targetStudyMinutes: Int,
    onAwardMinutes: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val state by controller.state.collectAsState()
    val ext = MaterialTheme.extendedColors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AvTimer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Đồng hồ Pomodoro",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Presets
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PomodoroPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = state.preset == preset,
                        onClick = { controller.selectPreset(preset) },
                        enabled = state.status != PomodoroStatus.RUNNING,
                        label = { Text(preset.label) }
                    )
                }
            }

            // Circular timer readout
            val modeLabel = when (state.mode) {
                PomodoroMode.FOCUS -> "Tập trung"
                PomodoroMode.SHORT_BREAK -> "Nghỉ ngắn"
                PomodoroMode.LONG_BREAK -> "Nghỉ dài"
            }
            val progress = if (state.totalModeSeconds > 0) {
                state.remainingSeconds.toFloat() / state.totalModeSeconds.toFloat()
            } else {
                0f
            }.coerceIn(0f, 1f)
            val ringColor = if (state.mode == PomodoroMode.FOCUS) {
                MaterialTheme.colorScheme.primary
            } else {
                ext.correct
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(164.dp)
            ) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(164.dp),
                    strokeWidth = 10.dp,
                    color = ringColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatCountdownMmSs(state.remainingSeconds),
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$modeLabel • Phiên ${state.completedFocusCycles % 4 + 1}/4",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Main action controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.status == PomodoroStatus.RUNNING) {
                    Button(
                        onClick = { controller.pause() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tạm dừng")
                    }
                } else {
                    Button(
                        onClick = { controller.startOrResume() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.status == PomodoroStatus.PAUSED) "Tiếp tục" else "Bắt đầu")
                    }
                }

                if (state.mode == PomodoroMode.FOCUS && state.status != PomodoroStatus.IDLE) {
                    val wholeMinutes = state.elapsedFocusSeconds / 60
                    OutlinedButton(
                        onClick = {
                            val earned = controller.finishFocusEarlyAndCollectMinutes()
                            if (earned > 0) onAwardMinutes(earned)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (wholeMinutes > 0) "Lưu ${wholeMinutes}p" else "Dừng")
                    }
                } else if (state.mode != PomodoroMode.FOCUS) {
                    OutlinedButton(
                        onClick = { controller.skipBreak() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Bỏ qua nghỉ")
                    }
                } else {
                    OutlinedButton(
                        onClick = { controller.reset() }
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Đặt lại")
                    }
                }
            }

            if (state.status != PomodoroStatus.IDLE && state.mode == PomodoroMode.FOCUS) {
                TextButton(onClick = { controller.reset() }) {
                    Text("Đặt lại phiên hiện tại (không lưu phút)")
                }
            }

            // Today's study minutes summary
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Thời gian học hôm nay",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$todayStudyMinutes/${targetStudyMinutes} phút",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = {
                            (todayStudyMinutes.toFloat() / targetStudyMinutes.coerceAtLeast(1).toFloat())
                                .coerceIn(0f, 1f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = if (todayStudyMinutes >= targetStudyMinutes) ext.correct else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = "Khi đang đếm phiên Tập trung, app tạm tắt tự cộng phút ở màn học để không bị tính trùng.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun MiniPomodoroFloatingBar(
    state: PomodoroUiState,
    onTogglePause: () -> Unit,
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isFocus = state.mode == PomodoroMode.FOCUS
    val containerColor = if (isFocus) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.extendedColors.correctContainer
    }
    val contentColor = if (isFocus) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.extendedColors.onCorrectContainer
    }
    val modeLabel = when (state.mode) {
        PomodoroMode.FOCUS -> "Tập trung"
        PomodoroMode.SHORT_BREAK -> "Nghỉ ngắn"
        PomodoroMode.LONG_BREAK -> "Nghỉ dài"
    }

    Surface(
        onClick = onOpenSheet,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AvTimer,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "${formatCountdownMmSs(state.remainingSeconds)} • $modeLabel",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = contentColor
                )
            }
            IconButton(onClick = onTogglePause) {
                Icon(
                    imageVector = if (state.status == PomodoroStatus.RUNNING) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (state.status == PomodoroStatus.RUNNING) "Tạm dừng" else "Tiếp tục",
                    tint = contentColor
                )
            }
        }
    }
}

fun formatCountdownMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
