package com.lexivact.app.data.local

import com.lexivact.app.domain.model.PackValidator
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull

@Serializable
data class FullBackupV1(
    val backupSchemaVersion: Int = BackupManager.SUPPORTED_BACKUP_SCHEMA_VERSION,
    val appVersionName: String = "1.0.0",
    val exportedAtEpochMs: Long = 0L,
    val userProfile: UserProfileEntity? = null,
    val customVocab: List<VocabItemEntity> = emptyList(),
    val vocabSrsStates: List<VocabSrsStateEntity> = emptyList(),
    val grammarProgress: List<GrammarModuleEntity> = emptyList(),
    val readingPassages: List<ReadingPassageEntity> = emptyList(),
    val customQuestions: List<QuestionEntity> = emptyList(),
    val errorLogs: List<ErrorLogEntity> = emptyList(),
    val customMockExams: List<MockExamEntity> = emptyList(),
    val mockAttempts: List<MockAttemptEntity> = emptyList(),
    val dailyStudyLogs: List<DailyStudyLogEntity> = emptyList(),
    val diagnosticSnapshots: List<DiagnosticSnapshotEntity> = emptyList(),
    val readingHighlights: List<ReadingHighlightEntity> = emptyList()
)

class BackupManager {

    fun serialize(backup: FullBackupV1): String {
        val error = validate(backup)
        if (error != null) {
            throw IllegalArgumentException(error)
        }
        return PackValidator.json.encodeToString(backup)
    }

    fun deserialize(raw: String): Result<FullBackupV1> {
        val cleaned = raw.removePrefix("\uFEFF").trim()
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Nội dung bản sao lưu JSON trống."))
        }
        val element = try {
            PackValidator.json.parseToJsonElement(cleaned)
        } catch (e: SerializationException) {
            return Result.failure(
                IllegalArgumentException("Bản sao lưu JSON không hợp lệ hoặc bị hỏng: ${e.message}")
            )
        } catch (e: IllegalArgumentException) {
            return Result.failure(
                IllegalArgumentException("Bản sao lưu JSON không hợp lệ: ${e.message}")
            )
        }

        val jsonObject = element as? JsonObject
            ?: return Result.failure(
                IllegalArgumentException("Bản sao lưu JSON phải là một đối tượng (JSON object).")
            )

        val versionElement = jsonObject["backupSchemaVersion"]
            ?: return Result.failure(
                IllegalArgumentException("Bản sao lưu JSON thiếu trường bắt buộc 'backupSchemaVersion'.")
            )
        val versionPrimitive = versionElement as? JsonPrimitive
        val parsedVersion = if (versionPrimitive != null && !versionPrimitive.isString) {
            versionPrimitive.intOrNull
        } else {
            null
        } ?: return Result.failure(
            IllegalArgumentException("Trường 'backupSchemaVersion' trong bản sao lưu không hợp lệ.")
        )
        if (parsedVersion != SUPPORTED_BACKUP_SCHEMA_VERSION) {
            return Result.failure(
                IllegalArgumentException(
                    "Phiên bản sao lưu không được hỗ trợ: $parsedVersion (chỉ hỗ trợ phiên bản $SUPPORTED_BACKUP_SCHEMA_VERSION)."
                )
            )
        }

        if (!jsonObject.containsKey("userProfile")) {
            return Result.failure(
                IllegalArgumentException("Bản sao lưu JSON thiếu trường bắt buộc 'userProfile'.")
            )
        }

        val backup = try {
            PackValidator.json.decodeFromJsonElement<FullBackupV1>(jsonObject)
        } catch (e: SerializationException) {
            return Result.failure(
                IllegalArgumentException("Bản sao lưu JSON không hợp lệ hoặc bị hỏng: ${e.message}")
            )
        } catch (e: IllegalArgumentException) {
            return Result.failure(
                IllegalArgumentException("Bản sao lưu JSON không hợp lệ: ${e.message}")
            )
        }

        val error = validate(backup)
        return if (error != null) {
            Result.failure(IllegalArgumentException(error))
        } else {
            Result.success(backup)
        }
    }

    private fun validate(backup: FullBackupV1): String? {
        if (backup.backupSchemaVersion != SUPPORTED_BACKUP_SCHEMA_VERSION) {
            return "Phiên bản sao lưu không được hỗ trợ: ${backup.backupSchemaVersion} (chỉ hỗ trợ phiên bản $SUPPORTED_BACKUP_SCHEMA_VERSION)."
        }
        if (backup.userProfile != null && backup.userProfile.id != 1) {
            return "Hồ sơ người học trong bản sao lưu có id không hợp lệ (${backup.userProfile.id})."
        }

        checkUnique(backup.customVocab.map { it.id }, "customVocab.id")?.let { return it }
        checkUnique(backup.vocabSrsStates.map { it.vocabId }, "vocabSrsStates.vocabId")?.let { return it }
        checkUnique(backup.grammarProgress.map { it.id }, "grammarProgress.id")?.let { return it }
        checkUnique(backup.readingPassages.map { it.id }, "readingPassages.id")?.let { return it }
        checkUnique(backup.customQuestions.map { it.id }, "customQuestions.id")?.let { return it }
        checkUnique(backup.errorLogs.map { it.questionId }, "errorLogs.questionId")?.let { return it }
        checkUnique(backup.customMockExams.map { it.id }, "customMockExams.id")?.let { return it }
        checkUnique(backup.mockAttempts.map { it.id }, "mockAttempts.id")?.let { return it }
        checkUnique(backup.dailyStudyLogs.map { it.epochDay.toString() }, "dailyStudyLogs.epochDay")?.let { return it }
        checkUnique(backup.diagnosticSnapshots.map { it.id }, "diagnosticSnapshots.id")?.let { return it }
        checkUnique(backup.readingHighlights.map { it.passageId }, "readingHighlights.passageId")?.let { return it }

        for (state in backup.vocabSrsStates) {
            if (state.easeFactor <= 0.0 || !state.easeFactor.isFinite()) {
                return "Thẻ SRS '${state.vocabId}' có easeFactor không hợp lệ (${state.easeFactor})."
            }
        }
        for (question in backup.customQuestions) {
            if (question.correctIndex !in 0..3) {
                return "Câu hỏi '${question.id}' có correctIndex = ${question.correctIndex} nằm ngoài phạm vi 0..3."
            }
        }
        for (error in backup.errorLogs) {
            if (error.stage !in 0..3) {
                return "Mục sổ lỗi '${error.questionId}' có stage không hợp lệ (${error.stage})."
            }
        }
        return null
    }

    private fun checkUnique(values: List<String>, fieldName: String): String? {
        val seen = mutableSetOf<String>()
        for (value in values) {
            if (value.isBlank()) {
                return "Phát hiện giá trị trống trong $fieldName."
            }
            if (!seen.add(value)) {
                return "Phát hiện trùng khóa '$value' trong $fieldName."
            }
        }
        return null
    }

    companion object {
        const val SUPPORTED_BACKUP_SCHEMA_VERSION = 1
    }
}
