package com.lexivact.app.data.remote

import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.LexiVactPackV1
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.VocabSeedDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

interface GeminiHttpTransport {
    suspend fun postJson(
        url: String,
        bodyJson: String,
        headers: Map<String, String> = emptyMap()
    ): Result<String>
}

class OkHttpGeminiHttpTransport(
    private val client: OkHttpClient = defaultClient()
) : GeminiHttpTransport {

    override suspend fun postJson(
        url: String,
        bodyJson: String,
        headers: Map<String, String>
    ): Result<String> = withContext(Dispatchers.IO) {
        val parsedUrl = url.toHttpUrlOrNull()
            ?: return@withContext Result.failure(
                IllegalArgumentException("Địa chỉ Gemini API không hợp lệ.")
            )
        if (parsedUrl.scheme != "https" || parsedUrl.host != ALLOWED_HOST) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "Chỉ cho phép kết nối HTTPS tới $ALLOWED_HOST."
                )
            )
        }

        val requestBuilder = Request.Builder()
            .url(parsedUrl)
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
        for ((name, value) in headers) {
            requestBuilder.header(name, value)
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = extractApiErrorMessage(rawBody)
                    val suffix = if (detail.isNullOrBlank()) "" else ": $detail"
                    return@withContext Result.failure(
                        IOException("Gemini API trả về mã lỗi HTTP ${response.code}$suffix")
                    )
                }
                Result.success(rawBody)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.failure(
                IOException("Không thể kết nối tới Gemini API: ${e.message ?: "lỗi mạng"}")
            )
        }
    }

    private fun extractApiErrorMessage(rawBody: String): String? {
        if (rawBody.isBlank()) return null
        return try {
            val root = Json.parseToJsonElement(rawBody) as? JsonObject ?: return null
            val errorObj = root["error"] as? JsonObject
            val objMessage = (errorObj?.get("message") as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.contentOrNull
            val strError = (root["error"] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.contentOrNull
            (objMessage ?: strError)?.trim()?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val ALLOWED_HOST = "generativelanguage.googleapis.com"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }
}

@Serializable
data class SentenceBreakdownDto(
    val sentence: String,
    val structureVi: String,
    val keyVocabularyNoteVi: String = ""
)

@Serializable
data class ExternalTextAnalysis(
    val summaryVi: String,
    val sentenceBreakdowns: List<SentenceBreakdownDto> = emptyList(),
    val extractedVocab: List<VocabSeedDto> = emptyList()
)

/**
 * Optional BYOK Gemini REST client. Never executes background or unsolicited
 * requests: every call requires an explicit user-supplied API key and runs
 * only when invoked by user action.
 */
class GeminiTutorClient(
    private val httpTransport: GeminiHttpTransport = OkHttpGeminiHttpTransport(),
    private val modelName: String = DEFAULT_MODEL,
    private val modelNameProvider: (() -> String)? = null
) {
    private val normalizedFallbackModel: String = normalizeModelName(modelName)
        ?: throw IllegalArgumentException("Tên model Gemini không hợp lệ: '$modelName'.")

    private val envelopeJson = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    suspend fun explainMistake(
        apiKey: String,
        questionPrompt: String,
        options: List<String>,
        correctIndex: Int,
        chosenIndex: Int,
        trapTag: String
    ): Result<String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalArgumentException(MISSING_API_KEY_ERROR))
        }
        if (questionPrompt.isBlank()) {
            return Result.failure(IllegalArgumentException("Nội dung câu hỏi trống."))
        }
        if (options.size != 4 || correctIndex !in 0..3 || chosenIndex !in 0..3) {
            return Result.failure(
                IllegalArgumentException("Dữ liệu phương án hoặc chỉ số đáp án không hợp lệ.")
            )
        }

        val labels = listOf("A", "B", "C", "D")
        val optionsBlock = options.mapIndexed { idx, opt -> "${labels[idx]}. $opt" }.joinToString("\n")
        val prompt = """
            Bạn là gia sư tiếng Anh ôn thi V-ACT và THPTQG 2027 tại Việt Nam.
            Hãy giải thích ngắn gọn, rõ ràng bằng tiếng Việt (tối đa 160 từ) vì sao đáp án đúng là ${labels[correctIndex]} và vì sao người học chọn nhầm ${labels[chosenIndex]}.

            Câu hỏi: $questionPrompt
            $optionsBlock
            Đáp án đúng: ${labels[correctIndex]}
            Người học chọn: ${labels[chosenIndex]}
            Nhãn bẫy: $trapTag

            Trình bày gồm 3 ý ngắn: (1) Lỗi bẫy mắc phải, (2) Quy tắc cốt lõi, (3) Một mẹo nhớ nhanh.
        """.trimIndent()

        return invokeGenerateContent(
            apiKey = cleanKey,
            prompt = prompt,
            responseMimeType = null,
            temperature = 0.2
        )
    }

    suspend fun analyzeExternalText(
        apiKey: String,
        pastedText: String
    ): Result<ExternalTextAnalysis> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalArgumentException(MISSING_API_KEY_ERROR))
        }
        if (pastedText.isBlank()) {
            return Result.failure(IllegalArgumentException("Vui lòng dán đoạn văn tiếng Anh cần phân tích."))
        }

        val prompt = """
            Bạn là gia sư tiếng Anh học thuật Việt Nam. Phân tích đoạn văn sau và trả về DUY NHẤT một đối tượng JSON hợp lệ (không thêm chữ ngoài JSON).

            Cấu trúc JSON bắt buộc:
            {
              "summaryVi": "Tóm tắt ý chính bằng tiếng Việt",
              "sentenceBreakdowns": [
                {
                  "sentence": "Câu gốc tiếng Anh",
                  "structureVi": "Phân tích S-V-O, mệnh đề, từ nối bằng tiếng Việt",
                  "keyVocabularyNoteVi": "Ghi chú từ vựng quan trọng bằng tiếng Việt"
                }
              ],
              "extractedVocab": [
                {
                  "id": "ai_vocab_<lemma>_<pos>",
                  "word": "lemma",
                  "pos": "n/v/adj/adv",
                  "ipa": "/.../",
                  "meaningVi": "nghĩa tiếng Việt ngắn gọn",
                  "theme": "Chủ đề",
                  "cefrLevel": "B2",
                  "wordFamily": [],
                  "collocations": [],
                  "synonyms": [],
                  "antonyms": [],
                  "clozeSentence": "Câu ví dụ có đúng chỗ trống ____",
                  "clozeAnswer": "lemma",
                  "exampleVi": "Bản dịch câu ví dụ",
                  "spellingTrapNote": ""
                }
              ]
            }

            Quy tắc: Mọi mục trong extractedVocab phải có clozeSentence chứa '${PackValidator.CLOZE_PLACEHOLDER}' và id không trùng nhau. Chọn 3-8 từ B1-C1 hữu ích nhất.

            Đoạn văn:
            $pastedText
        """.trimIndent()

        val rawText = invokeGenerateContent(
            apiKey = cleanKey,
            prompt = prompt,
            responseMimeType = JSON_MIME_TYPE,
            temperature = 0.2
        ).getOrElse { return Result.failure(it) }

        val cleaned = PackValidator.stripMarkdownFences(rawText)
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Gemini trả về nội dung phân tích trống."))
        }

        val analysis = try {
            envelopeJson.decodeFromString<ExternalTextAnalysis>(cleaned)
        } catch (e: SerializationException) {
            return Result.failure(
                IllegalArgumentException("JSON phân tích từ Gemini không hợp lệ: ${e.message}")
            )
        } catch (e: IllegalArgumentException) {
            return Result.failure(
                IllegalArgumentException("JSON phân tích từ Gemini không hợp lệ: ${e.message}")
            )
        }

        val validationError = validateAnalysis(analysis)
        return if (validationError != null) {
            Result.failure(IllegalArgumentException(validationError))
        } else {
            Result.success(analysis)
        }
    }

    suspend fun generateMistakeDrill(
        apiKey: String,
        topTrapTags: List<String>,
        phase: ExamPhase,
        count: Int = 6
    ): Result<LexiVactPackV1> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalArgumentException(MISSING_API_KEY_ERROR))
        }
        if (count !in 1..20) {
            return Result.failure(
                IllegalArgumentException("Số câu luyện tập AI phải nằm trong khoảng 1..20 (nhận $count).")
            )
        }

        val trapList = topTrapTags.filter { it.isNotBlank() }.ifEmpty { listOf("GENERAL_ERROR") }
        val allowedTypes = when (phase) {
            ExamPhase.VACT -> "VACT_WORD_CHOICE, VACT_ERROR_ID, VACT_CLOSEST_MEANING"
            ExamPhase.THPTQG -> "THPT_AD_CLOZE, THPT_LEAFLET_CLOZE, THPT_ORDERING, THPT_CLAUSE_INSERT"
            ExamPhase.SHARED -> "VACT_WORD_CHOICE, VACT_ERROR_ID, THPT_ORDERING"
        }

        val prompt = """
            Tạo đúng $count câu hỏi tiếng Anh luyện lỗi sai cho giai đoạn ${phase.name}, tập trung vào các nhãn bẫy: ${trapList.joinToString(", ")}.
            TUYỆT ĐỐI không tạo câu hỏi phát âm hoặc trọng âm cô lập.
            Chỉ dùng các dạng câu hỏi: $allowedTypes.

            Trả về DUY NHẤT một đối tượng JSON theo đúng chuẩn LexiVactPackV1:
            - schemaVersion: 1
            - packId: chuỗi duy nhất dạng "ai_drill_..."
            - title: tiêu đề tiếng Việt ngắn gọn
            - phase: "${phase.name}"
            - vocab: []
            - grammarModules: []
            - passages: []
            - mockExams: []
            - questions: mảng gồm đúng $count phần tử, mỗi phần tử có:
              id, type, phase, moduleId (null), passageId (null), difficulty ("STARTER" hoặc "ADVANCED"),
              prompt, segments (nếu THPT_ORDERING thì bắt buộc >= 3 đoạn; nếu VACT_ERROR_ID để 4 cụm hoặc []),
              options (đúng 4 chuỗi không trống), correctIndex (số nguyên 0..3),
              optionExplanations (đúng 4 giải thích tiếng Việt không trống),
              trapTag, evidenceSentenceIdx (null), sourceLabel ("AI Drill").
            Không thêm bất kỳ trường ngoài schema nào.
        """.trimIndent()

        val rawText = invokeGenerateContent(
            apiKey = cleanKey,
            prompt = prompt,
            responseMimeType = JSON_MIME_TYPE,
            temperature = 0.3
        ).getOrElse { return Result.failure(it) }

        val stripped = PackValidator.stripMarkdownFences(rawText)
        val validated = PackValidator.parseAndValidate(stripped).getOrElse { return Result.failure(it) }
        if (validated.questions.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Gemini không tạo được câu hỏi luyện tập nào (danh sách questions rỗng).")
            )
        }
        return Result.success(validated)
    }

    internal fun resolveModelName(): String {
        val raw = modelNameProvider?.invoke()
        if (raw.isNullOrBlank()) {
            return normalizedFallbackModel
        }
        return normalizeModelName(raw)
            ?: throw IllegalArgumentException("Tên model Gemini không hợp lệ: '$raw'.")
    }

    internal fun buildEndpointUrl(resolvedModel: String = resolveModelName()): String =
        "$BASE_URL/$resolvedModel:generateContent"

    private suspend fun invokeGenerateContent(
        apiKey: String,
        prompt: String,
        responseMimeType: String?,
        temperature: Double
    ): Result<String> {
        val endpointUrl = try {
            buildEndpointUrl()
        } catch (e: IllegalArgumentException) {
            return Result.failure(e)
        }

        val bodyJson = buildJsonObject {
            put(
                "contents",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put(
                                "parts",
                                buildJsonArray {
                                    add(buildJsonObject { put("text", prompt) })
                                }
                            )
                        }
                    )
                }
            )
            put(
                "generationConfig",
                buildJsonObject {
                    put("temperature", temperature)
                    if (responseMimeType != null) {
                        put("responseMimeType", responseMimeType)
                    }
                }
            )
        }.toString()

        val headers = mapOf(API_KEY_HEADER to apiKey)
        val rawResponse = httpTransport.postJson(
            url = endpointUrl,
            bodyJson = bodyJson,
            headers = headers
        ).getOrElse { error ->
            if (error is CancellationException) throw error
            return Result.failure(sanitizeKeyFromError(error, apiKey))
        }

        return extractCandidateText(rawResponse, apiKey)
    }

    private fun extractCandidateText(rawResponse: String, apiKey: String): Result<String> {
        if (rawResponse.isBlank()) {
            return Result.failure(IllegalArgumentException("Phản hồi từ Gemini API trống."))
        }
        return runCatching {
            val root = envelopeJson.parseToJsonElement(rawResponse) as? JsonObject
                ?: return@runCatching Result.failure(
                    IllegalArgumentException("Phản hồi từ Gemini API phải là đối tượng JSON.")
                )

            val errorElement = root["error"]
            val apiError = when (errorElement) {
                is JsonObject -> (errorElement["message"] as? JsonPrimitive)
                    ?.takeIf { it.isString }
                    ?.contentOrNull
                    ?: errorElement.toString()
                is JsonPrimitive -> errorElement.takeIf { it.isString }?.contentOrNull
                else -> null
            }?.trim()?.takeIf { it.isNotEmpty() }
            if (apiError != null) {
                return@runCatching Result.failure(
                    sanitizeKeyFromError(IOException("Lỗi từ Gemini API: $apiError"), apiKey)
                )
            }

            val candidates = root["candidates"] as? JsonArray
            if (candidates.isNullOrEmpty()) {
                val promptFeedback = root["promptFeedback"] as? JsonObject
                val blockReason = (promptFeedback?.get("blockReason") as? JsonPrimitive)
                    ?.takeIf { it.isString }
                    ?.contentOrNull
                val reasonText = if (!blockReason.isNullOrBlank()) {
                    " (lý do: $blockReason)"
                } else {
                    ""
                }
                return@runCatching Result.failure(
                    IllegalArgumentException("Gemini không trả về kết quả hợp lệ$reasonText.")
                )
            }

            val firstCandidate = candidates.firstOrNull() as? JsonObject
                ?: return@runCatching Result.failure(
                    IllegalArgumentException("Phản hồi từ Gemini API có phần tử candidates không hợp lệ.")
                )
            val contentObj = firstCandidate["content"] as? JsonObject
            val parts = contentObj?.get("parts") as? JsonArray
            if (parts.isNullOrEmpty()) {
                return@runCatching Result.failure(
                    IllegalArgumentException("Gemini trả về nội dung rỗng.")
                )
            }

            val text = parts
                .mapNotNull { part ->
                    val partObj = part as? JsonObject ?: return@mapNotNull null
                    val isThought = (partObj["thought"] as? JsonPrimitive)?.booleanOrNull == true
                    if (isThought) return@mapNotNull null
                    (partObj["text"] as? JsonPrimitive)
                        ?.takeIf { it.isString }
                        ?.contentOrNull
                }
                .joinToString("\n")
                .trim()
            if (text.isEmpty()) {
                return@runCatching Result.failure(
                    IllegalArgumentException("Gemini không trả về văn bản.")
                )
            }
            Result.success(text)
        }.getOrElse { error ->
            Result.failure(
                sanitizeKeyFromError(
                    IllegalArgumentException(
                        "Phản hồi từ Gemini API không đúng định dạng JSON: ${error.message ?: "lỗi phân tích"}"
                    ),
                    apiKey
                )
            )
        }
    }

    private fun validateAnalysis(analysis: ExternalTextAnalysis): String? {
        if (analysis.summaryVi.isBlank()) {
            return "Kết quả phân tích thiếu trường summaryVi."
        }
        val seenIds = mutableSetOf<String>()
        for (vocab in analysis.extractedVocab) {
            if (vocab.id.isBlank()) {
                return "Từ vựng trích xuất từ AI bị trống id."
            }
            if (!seenIds.add(vocab.id)) {
                return "Từ vựng trích xuất từ AI bị trùng id '${vocab.id}'."
            }
            if (vocab.word.isBlank() || vocab.pos.isBlank() || vocab.meaningVi.isBlank()) {
                return "Từ vựng '${vocab.id}' từ AI thiếu word, pos hoặc meaningVi."
            }
            if (!vocab.clozeSentence.contains(PackValidator.CLOZE_PLACEHOLDER)) {
                return "Từ vựng '${vocab.id}' có clozeSentence thiếu chỗ trống '${PackValidator.CLOZE_PLACEHOLDER}'."
            }
            if (vocab.clozeAnswer.isBlank() || vocab.clozeAnswer.contains(PackValidator.CLOZE_PLACEHOLDER)) {
                return "Từ vựng '${vocab.id}' có clozeAnswer không hợp lệ."
            }
        }
        return null
    }

    private fun sanitizeKeyFromError(error: Throwable, apiKey: String): Throwable {
        val message = error.message ?: return error
        if (apiKey.isEmpty() || !message.contains(apiKey)) return error
        val redacted = message.replace(apiKey, "[REDACTED]")
        return if (error is IllegalArgumentException) {
            IllegalArgumentException(redacted)
        } else {
            IOException(redacted)
        }
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        const val MISSING_API_KEY_ERROR = "Chưa nhập Gemini API key"
        private const val API_KEY_HEADER = "x-goog-api-key"
        private const val JSON_MIME_TYPE = "application/json"
        private val MODEL_NAME_REGEX = Regex("^[a-zA-Z0-9._-]+$")

        fun normalizeModelName(raw: String): String? {
            val cleaned = raw.trim().removePrefix("models/").trim()
            return cleaned.takeIf { it.isNotEmpty() && MODEL_NAME_REGEX.matches(it) }
        }
    }
}
