package com.lexivact.app.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lexivact.app.data.local.ContentSources
import com.lexivact.app.data.local.VocabItemEntity
import com.lexivact.app.data.repository.ManualVocabInput
import com.lexivact.app.domain.model.PackValidator

@Composable
fun VocabEditorDialog(
    initialItem: VocabItemEntity?,
    errorMessage: String?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (ManualVocabInput) -> Unit
) {
    val initialCollocations = remember(initialItem?.collocationsJson) {
        if (initialItem?.collocationsJson.isNullOrBlank()) ""
        else try {
            PackValidator.json.decodeFromString<List<String>>(initialItem!!.collocationsJson)
                .joinToString(", ")
        } catch (_: Exception) {
            ""
        }
    }

    var word by remember(initialItem?.id) { mutableStateOf(initialItem?.word.orEmpty()) }
    var pos by remember(initialItem?.id) { mutableStateOf(initialItem?.pos?.ifBlank { "n" } ?: "n") }
    var ipa by remember(initialItem?.id) { mutableStateOf(initialItem?.ipa.orEmpty()) }
    var meaningVi by remember(initialItem?.id) { mutableStateOf(initialItem?.meaningVi.orEmpty()) }
    var theme by remember(initialItem?.id) { mutableStateOf(initialItem?.theme?.ifBlank { "Tự thêm" } ?: "Tự thêm") }
    var cefrLevel by remember(initialItem?.id) { mutableStateOf(initialItem?.cefrLevel?.ifBlank { "B2" } ?: "B2") }
    var clozeSentence by remember(initialItem?.id) { mutableStateOf(initialItem?.clozeSentence.orEmpty()) }
    var clozeAnswer by remember(initialItem?.id) { mutableStateOf(initialItem?.clozeAnswer.orEmpty()) }
    var exampleVi by remember(initialItem?.id) { mutableStateOf(initialItem?.exampleVi.orEmpty()) }
    var collocationsText by remember(initialItem?.id) { mutableStateOf(initialCollocations) }
    var spellingTrapNote by remember(initialItem?.id) { mutableStateOf(initialItem?.spellingTrapNote.orEmpty()) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(if (initialItem == null) "Thêm từ vựng mới" else "Chỉnh sửa thẻ từ vựng")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (initialItem?.source == ContentSources.SEED) {
                    Text(
                        text = "Thẻ gốc khi chỉnh sửa sẽ chuyển sang 'Tự thêm' để các bản cập nhật sau không ghi đè ghi chú riêng của bạn.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = word,
                    onValueChange = { word = it },
                    label = { Text("Từ tiếng Anh *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = pos,
                        onValueChange = { pos = it },
                        label = { Text("Từ loại *") },
                        placeholder = { Text("n / v / adj") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = ipa,
                        onValueChange = { ipa = it },
                        label = { Text("Phiên âm IPA") },
                        placeholder = { Text("/.../") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                }

                OutlinedTextField(
                    value = meaningVi,
                    onValueChange = { meaningVi = it },
                    label = { Text("Nghĩa tiếng Việt *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("B1", "B1+", "B2", "B2+", "C1").forEach { level ->
                        FilterChip(
                            selected = cefrLevel == level,
                            onClick = { cefrLevel = level },
                            label = { Text(level) }
                        )
                    }
                }

                OutlinedTextField(
                    value = theme,
                    onValueChange = { theme = it },
                    label = { Text("Chủ đề") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = clozeSentence,
                    onValueChange = { clozeSentence = it },
                    label = { Text("Câu ví dụ / Cloze (dùng ____ cho chỗ trống)") },
                    supportingText = { Text("Nếu bỏ trống hoặc chưa gõ ____, app tự tạo chỗ trống chuẩn.") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = clozeAnswer,
                    onValueChange = { clozeAnswer = it },
                    label = { Text("Đáp án điền vào ____ (mặc định là từ chính)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = exampleVi,
                    onValueChange = { exampleVi = it },
                    label = { Text("Dịch nghĩa câu ví dụ") },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = collocationsText,
                    onValueChange = { collocationsText = it },
                    label = { Text("Collocations (ngăn cách bởi dấu phẩy)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = spellingTrapNote,
                    onValueChange = { spellingTrapNote = it },
                    label = { Text("Ghi chú riêng / Bẫy chính tả") },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving && word.isNotBlank() && pos.isNotBlank() && meaningVi.isNotBlank(),
                onClick = {
                    val collocs = collocationsText
                        .split(',')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    onSave(
                        ManualVocabInput(
                            id = initialItem?.id,
                            word = word,
                            pos = pos,
                            ipa = ipa,
                            meaningVi = meaningVi,
                            theme = theme,
                            cefrLevel = cefrLevel,
                            clozeSentence = clozeSentence,
                            clozeAnswer = clozeAnswer,
                            exampleVi = exampleVi,
                            collocations = collocs,
                            spellingTrapNote = spellingTrapNote
                        )
                    )
                }
            ) {
                Text(if (isSaving) "Đang lưu..." else "Lưu thẻ")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSaving,
                onClick = onDismiss
            ) {
                Text("Hủy")
            }
        }
    )
}
