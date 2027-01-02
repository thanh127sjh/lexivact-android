package com.lexivact.app.ui.vocab

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lexivact.app.data.repository.VocabStudyCard
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.srs.SrsGrade
import com.lexivact.app.service.OfflineTtsManager
import com.lexivact.app.service.TtsStatus
import com.lexivact.app.ui.theme.extendedColors
import kotlinx.coroutines.delay

enum class VocabStudyMode(val labelVi: String) {
    DEEP_TYPING("Gõ sâu"),
    QUICK_FLASHCARD("Lật thẻ"),
    HANDS_FREE_TTS("Nghe thụ động")
}

@Composable
fun QuickFlashcardPane(
    card: VocabStudyCard,
    isFlipped: Boolean,
    ttsStatus: TtsStatus,
    isSaving: Boolean,
    onFlip: () -> Unit,
    onSpeak: (text: String, slow: Boolean) -> Unit,
    onOpenTtsSettings: () -> Unit,
    onRate: (SrsGrade) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.extendedColors
    val item = card.item
    val fullExample = item.clozeSentence.replace(PackValidator.CLOZE_PLACEHOLDER, item.clozeAnswer)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (ttsStatus == TtsStatus.MISSING_VOICE) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = ext.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Thiếu gói giọng đọc tiếng Anh offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.onWarningContainer,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = onOpenTtsSettings) {
                        Text("Cài đặt TTS")
                    }
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onFlip() },
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                width = 1.5.dp,
                color = if (isFlipped) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = if (card.isNew) "Từ mới • ${item.cefrLevel}" else "Ôn SRS • ${item.cefrLevel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = item.theme,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = item.word,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = buildString {
                        append("(${item.pos})")
                        if (item.ipa.isNotBlank()) append("  ${item.ipa}")
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSpeak(item.word, false) },
                        enabled = ttsStatus == TtsStatus.READY
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nghe 1.0x")
                    }
                    OutlinedButton(
                        onClick = { onSpeak(item.word, true) },
                        enabled = ttsStatus == TtsStatus.READY
                    ) {
                        Text("0.75x")
                    }
                }

                if (!isFlipped) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = item.clozeSentence,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flip,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Chạm vào thẻ để lật xem nghĩa & ví dụ",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = item.meaningVi,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = fullExample,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (item.exampleVi.isNotBlank()) {
                                Text(
                                    text = item.exampleVi,
                                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (item.spellingTrapNote.isNotBlank()) {
                                Text(
                                    text = "Mẹo chính tả: ${item.spellingTrapNote}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.onWarningContainer
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { onSpeak(fullExample, false) },
                        enabled = ttsStatus == TtsStatus.READY
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nghe câu ví dụ")
                    }
                }
            }
        }

        if (!isFlipped) {
            Button(
                onClick = onFlip,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Lật thẻ xem đáp án")
            }
        } else {
            Text(
                text = "Đánh giá mức nhớ để cập nhật lịch SRS:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlashcardRatingButton(
                    label = "Quên",
                    containerColor = ext.errorContainer,
                    contentColor = ext.onErrorContainer,
                    enabled = !isSaving,
                    onClick = { onRate(SrsGrade.AGAIN) },
                    modifier = Modifier.weight(1f)
                )
                FlashcardRatingButton(
                    label = "Khó",
                    containerColor = ext.warningContainer,
                    contentColor = ext.onWarningContainer,
                    enabled = !isSaving,
                    onClick = { onRate(SrsGrade.HARD) },
                    modifier = Modifier.weight(1f)
                )
                FlashcardRatingButton(
                    label = "Tốt",
                    containerColor = ext.correctContainer,
                    contentColor = ext.onCorrectContainer,
                    enabled = !isSaving,
                    onClick = { onRate(SrsGrade.GOOD) },
                    modifier = Modifier.weight(1f)
                )
                FlashcardRatingButton(
                    label = "Dễ",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    enabled = !isSaving,
                    onClick = { onRate(SrsGrade.EASY) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun FlashcardRatingButton(
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
fun HandsFreeTtsPane(
    cards: List<VocabStudyCard>,
    ttsManager: OfflineTtsManager,
    onOpenTtsSettings: () -> Unit,
    onCardCompleted: (cardsListenedCount: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ttsStatus by ttsManager.status.collectAsState()
    val viAvailable by ttsManager.vietnameseAvailable.collectAsState()
    val ext = MaterialTheme.extendedColors

    var currentIndex by rememberSaveable { mutableIntStateOf(0) }
    var isPlaying by rememberSaveable { mutableStateOf(false) }
    var slowSpeech by rememberSaveable { mutableStateOf(false) }
    var repeatWordTwice by rememberSaveable { mutableStateOf(true) }
    var speakExample by rememberSaveable { mutableStateOf(true) }
    var speakVietnamese by rememberSaveable { mutableStateOf(true) }
    var activePhaseLabel by rememberSaveable { mutableStateOf("Sẵn sàng phát") }
    var cardsListened by rememberSaveable { mutableIntStateOf(0) }

    val safeIndex = if (cards.isEmpty()) 0 else currentIndex.coerceIn(0, cards.lastIndex)
    val currentCard = cards.getOrNull(safeIndex)

    // Keep screen awake ONLY while hands-free playback is active, and stop TTS cleanly on dispose.
    DisposableEffect(isPlaying, context) {
        val window = (context as? Activity)?.window
        if (isPlaying) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            ttsManager.stop()
        }
    }

    LaunchedEffect(isPlaying, safeIndex, slowSpeech, repeatWordTwice, speakExample, speakVietnamese, ttsStatus) {
        if (!isPlaying || currentCard == null || ttsStatus != TtsStatus.READY) {
            if (!isPlaying) {
                ttsManager.stop()
                activePhaseLabel = "Đang tạm dừng"
            }
            return@LaunchedEffect
        }

        val item = currentCard.item
        val rate = if (slowSpeech) 0.75f else 1.0f
        val fullExample = item.clozeSentence.replace(PackValidator.CLOZE_PLACEHOLDER, item.clozeAnswer)

        activePhaseLabel = "Đang phát từ tiếng Anh..."
        val ok1 = ttsManager.speakAndAwait(item.word, useVietnamese = false, rate = rate)
        if (!ok1 || !isPlaying) return@LaunchedEffect
        delay(650L)

        if (repeatWordTwice) {
            activePhaseLabel = "Lặp lại phát âm (chậm hơn)..."
            val ok2 = ttsManager.speakAndAwait(item.word, useVietnamese = false, rate = 0.75f)
            if (!ok2 || !isPlaying) return@LaunchedEffect
            delay(650L)
        }

        if (speakVietnamese && viAvailable && item.meaningVi.isNotBlank()) {
            activePhaseLabel = "Đang đọc nghĩa tiếng Việt..."
            ttsManager.speakAndAwait(item.meaningVi, useVietnamese = true, rate = 1.0f)
            if (!isPlaying) return@LaunchedEffect
            delay(700L)
        }

        if (speakExample && fullExample.isNotBlank()) {
            activePhaseLabel = "Đang đọc câu ví dụ..."
            ttsManager.speakAndAwait(fullExample, useVietnamese = false, rate = rate)
            if (!isPlaying) return@LaunchedEffect
            delay(1000L)
        } else {
            delay(900L)
        }

        if (!isPlaying) return@LaunchedEffect
        cardsListened += 1
        onCardCompleted(cardsListened)

        if (safeIndex < cards.lastIndex) {
            currentIndex = safeIndex + 1
        } else {
            currentIndex = 0
            isPlaying = false
            activePhaseLabel = "Đã nghe hết ${cards.size} thẻ hôm nay!"
        }
    }

    if (currentCard == null) {
        Box(
            modifier = modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Không có thẻ từ nào trong hàng đợi hôm nay để nghe thụ động.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val item = currentCard.item
    val fullExample = item.clozeSentence.replace(PackValidator.CLOZE_PLACEHOLDER, item.clozeAnswer)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (ttsStatus != TtsStatus.READY) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = ext.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (ttsStatus == TtsStatus.MISSING_VOICE) {
                            "Cần cài gói giọng nói tiếng Anh trong Cài đặt TTS của máy để dùng Nghe thụ động."
                        } else {
                            "Đang khởi tạo bộ đọc giọng nói ngoại tuyến..."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.onWarningContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (ttsStatus == TtsStatus.MISSING_VOICE) {
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = onOpenTtsSettings) {
                            Text("Mở TTS")
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Headphones,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Thẻ ${safeIndex + 1}/${cards.size} • $activePhaseLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text(
                    text = item.word,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "(${item.pos}) ${item.ipa}".trim(),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = item.meaningVi,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = fullExample,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (item.exampleVi.isNotBlank()) {
                    Text(
                        text = item.exampleVi,
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            ttsManager.stop()
                            currentIndex = if (safeIndex > 0) safeIndex - 1 else cards.lastIndex
                        }
                    ) {
                        Icon(Icons.Outlined.SkipPrevious, contentDescription = "Thẻ trước", modifier = Modifier.size(30.dp))
                    }

                    Button(
                        onClick = { isPlaying = !isPlaying },
                        enabled = ttsStatus == TtsStatus.READY,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (isPlaying) "Tạm dừng" else "Phát tự động"
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isPlaying) "Tạm dừng" else "Phát tự động")
                    }

                    IconButton(
                        onClick = {
                            ttsManager.stop()
                            currentIndex = (safeIndex + 1) % cards.size
                        }
                    ) {
                        Icon(Icons.Outlined.SkipNext, contentDescription = "Thẻ tiếp theo", modifier = Modifier.size(30.dp))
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
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Tùy chỉnh nghe thụ động",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !slowSpeech,
                        onClick = { slowSpeech = false },
                        label = { Text("Tốc độ 1.0x") }
                    )
                    FilterChip(
                        selected = slowSpeech,
                        onClick = { slowSpeech = true },
                        label = { Text("Chậm 0.75x") }
                    )
                }
                ToggleRow(
                    title = "Lặp lại từ tiếng Anh 2 lần",
                    checked = repeatWordTwice,
                    onCheckedChange = { repeatWordTwice = it }
                )
                ToggleRow(
                    title = "Đọc cả câu ví dụ tiếng Anh",
                    checked = speakExample,
                    onCheckedChange = { speakExample = it }
                )
                ToggleRow(
                    title = if (viAvailable) {
                        "Đọc nghĩa tiếng Việt (TTS máy)"
                    } else {
                        "Đọc nghĩa tiếng Việt (máy chưa cài giọng VI — hiển thị trên màn hình)"
                    },
                    checked = speakVietnamese && viAvailable,
                    enabled = viAvailable,
                    onCheckedChange = { speakVietnamese = it }
                )
                Text(
                    text = "Đã nghe $cardsListened lượt thẻ • Chế độ nghe giúp giữ chuỗi học khi đang di chuyển và không làm giảm lịch SRS.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}
