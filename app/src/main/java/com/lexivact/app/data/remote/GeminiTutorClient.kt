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

enum class GeminiApiMode {
    GENERATE_CONTENT,
    INTERACTIONS
}

data class GeminiModelPreset(
    val id: String,
    val labelVi: String,
    val descriptionVi: String
)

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

@Serializable
data class ExamImageAnalysis(
    val transcribedExcerpt: String = "",
    val explanationVi: String,
    val keyTakeawayVi: String = "",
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
    private val modelNameProvider: (() -> String)? = null,
    private val apiModeProvider: (() -> GeminiApiMode)? = null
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

    suspend fun analyzeExamImage(
        apiKey: String,
        imageBase64: String,
        mimeType: String = "image/jpeg",
        userNote: String = ""
    ): Result<ExamImageAnalysis> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalArgumentException(MISSING_API_KEY_ERROR))
        }
        val cleanBase64 = imageBase64.trim()
        if (cleanBase64.isEmpty()) {
            return Result.failure(IllegalArgumentException("Dữ liệu ảnh đề trống."))
        }
        val normalizedMime = mimeType.trim().lowercase()
        if (normalizedMime !in SUPPORTED_IMAGE_MIME_TYPES) {
            return Result.failure(
                IllegalArgumentException("Định dạng ảnh chưa hỗ trợ ($mimeType). Hãy dùng JPEG, PNG hoặc WEBP.")
            )
        }

        val noteLine = userNote.trim().takeIf { it.isNotEmpty() }
            ?.let { "Yêu cầu thêm từ học sinh: $it" }
            ?: "Yêu cầu thêm từ học sinh: Đọc câu hỏi/bài đọc chính trong ảnh, giải thích đáp án đúng và các bẫy hay nhầm."

        val prompt = """
            Bạn là gia sư tiếng Anh ôn thi V-ACT và THPTQG 2027 tại Việt Nam.
            Hãy đọc nội dung tiếng Anh trong ảnh đề giấy đính kèm và trả về DUY NHẤT một đối tượng JSON hợp lệ (không thêm văn bản ngoài JSON).

            $noteLine

            Cấu trúc JSON bắt buộc:
            {
              "transcribedExcerpt": "Trích ngắn nội dung câu hỏi hoặc đoạn chính đọc được từ ảnh (tối đa 350 ký tự)",
              "explanationVi": "Giải thích chi tiết bằng tiếng Việt: đáp án đúng, phân tích loại trừ phương án nhiễu và bẫy ngữ pháp/từ vựng",
              "keyTakeawayVi": "Một quy tắc cốt lõi hoặc mẹo nhớ nhanh bằng tiếng Việt",
              "extractedVocab": [
                {
                  "id": "ai_scan_<lemma>_<pos>",
                  "word": "lemma",
                  "pos": "n/v/adj/adv",
                  "ipa": "/.../",
                  "meaningVi": "nghĩa tiếng Việt ngắn gọn",
                  "theme": "Đề giấy",
                  "cefrLevel": "B2",
                  "wordFamily": [],
                  "collocations": [],
                  "synonyms": [],
                  "antonyms": [],
                  "clozeSentence": "Câu ví dụ có đúng chỗ trống ____",
                  "clozeAnswer": "lemma",
                  "exampleVi": "Bản dịch tiếng Việt",
                  "spellingTrapNote": ""
                }
              ]
            }

            Quy tắc: Chọn 2-8 từ vựng B1-C1 quan trọng nhất xuất hiện trong ảnh (có thể để [] nếu ảnh chỉ là câu ngữ pháp ngắn không có từ mới). Mọi mục trong extractedVocab phải có clozeSentence chứa '${PackValidator.CLOZE_PLACEHOLDER}', clozeAnswer không rỗng và id không trùng nhau.
        """.trimIndent()

        val rawText = invokeGenerateContent(
            apiKey = cleanKey,
            prompt = prompt,
            responseMimeType = JSON_MIME_TYPE,
            temperature = 0.2,
            imageBase64 = cleanBase64,
            imageMimeType = normalizedMime
        ).getOrElse { return Result.failure(it) }

        val cleaned = PackValidator.stripMarkdownFences(rawText)
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Gemini trả về kết quả quét ảnh trống."))
        }

        val analysis = try {
            envelopeJson.decodeFromString<ExamImageAnalysis>(cleaned)
        } catch (e: SerializationException) {
            return Result.failure(
                IllegalArgumentException("JSON kết quả quét ảnh từ Gemini không hợp lệ: ${e.message}")
            )
        } catch (e: IllegalArgumentException) {
            return Result.failure(
                IllegalArgumentException("JSON kết quả quét ảnh từ Gemini không hợp lệ: ${e.message}")
            )
        }

        val validationError = validateExamImageAnalysis(analysis)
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

    internal fun resolveApiMode(): GeminiApiMode =
        apiModeProvider?.invoke() ?: GeminiApiMode.GENERATE_CONTENT

    internal fun buildEndpointUrl(
        resolvedModel: String = resolveModelName(),
        apiMode: GeminiApiMode = resolveApiMode()
    ): String = when (apiMode) {
        GeminiApiMode.GENERATE_CONTENT -> "$BASE_URL/$resolvedModel:generateContent"
        GeminiApiMode.INTERACTIONS -> INTERACTIONS_URL
    }

    private suspend fun invokeGenerateContent(
        apiKey: String,
        prompt: String,
        responseMimeType: String?,
        temperature: Double,
        imageBase64: String? = null,
        imageMimeType: String = "image/jpeg"
    ): Result<String> {
        val apiMode = resolveApiMode()
        val resolvedModel = try {
            resolveModelName()
        } catch (e: IllegalArgumentException) {
            return Result.failure(e)
        }
        val endpointUrl = buildEndpointUrl(resolvedModel, apiMode)

        val bodyJson = when (apiMode) {
            GeminiApiMode.GENERATE_CONTENT -> buildGenerateContentBody(
                prompt = prompt,
                responseMimeType = responseMimeType,
                temperature = temperature,
                imageBase64 = imageBase64,
                imageMimeType = imageMimeType
            )
            GeminiApiMode.INTERACTIONS -> buildInteractionsBody(
                resolvedModel = resolvedModel,
                prompt = prompt,
                temperature = temperature,
                imageBase64 = imageBase64,
                imageMimeType = imageMimeType
            )
        }

        val headers = mapOf(API_KEY_HEADER to apiKey)
        val rawResponse = httpTransport.postJson(
            url = endpointUrl,
            bodyJson = bodyJson,
            headers = headers
        ).getOrElse { error ->
            if (error is CancellationException) throw error
            return Result.failure(sanitizeKeyFromError(error, apiKey))
        }

        return when (apiMode) {
            GeminiApiMode.GENERATE_CONTENT -> extractCandidateText(rawResponse, apiKey)
            GeminiApiMode.INTERACTIONS -> extractInteractionText(rawResponse, apiKey)
        }
    }

    private fun buildGenerateContentBody(
        prompt: String,
        responseMimeType: String?,
        temperature: Double,
        imageBase64: String?,
        imageMimeType: String
    ): String = buildJsonObject {
        put(
            "contents",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put(
                            "parts",
                            buildJsonArray {
                                add(buildJsonObject { put("text", prompt) })
                                if (!imageBase64.isNullOrBlank()) {
                                    add(
                                        buildJsonObject {
                                            put(
                                                "inline_data",
                                                buildJsonObject {
                                                    put("mime_type", imageMimeType)
                                                    put("data", imageBase64)
                                                }
                                            )
                                        }
                                    )
                                }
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

    private fun buildInteractionsBody(
        resolvedModel: String,
        prompt: String,
        temperature: Double,
        imageBase64: String?,
        imageMimeType: String
    ): String = buildJsonObject {
        put("model", resolvedModel)
        if (imageBase64.isNullOrBlank()) {
            put("input", prompt)
        } else {
            put(
                "input",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("type", "text")
                            put("text", prompt)
                        }
                    )
                    add(
                        buildJsonObject {
                            put("type", "image")
                            put("mime_type", imageMimeType)
                            put("data", imageBase64)
                        }
                    )
                }
            )
        }
        put(
            "generation_config",
            buildJsonObject {
                put("temperature", temperature)
            }
        )
    }.toString()

    private fun extractInteractionText(rawResponse: String, apiKey: String): Result<String> {
        if (rawResponse.isBlank()) {
            return Result.failure(IllegalArgumentException("Phản hồi từ Gemini Interactions API trống."))
        }
        return runCatching {
            val root = envelopeJson.parseToJsonElement(rawResponse) as? JsonObject
                ?: return@runCatching Result.failure(
                    IllegalArgumentException("Phản hồi từ Gemini Interactions API phải là đối tượng JSON.")
                )

            extractRootApiError(root)?.let { apiError ->
                return@runCatching Result.failure(
                    sanitizeKeyFromError(IOException("Lỗi từ Gemini API: $apiError"), apiKey)
                )
            }

            // 1. Standard Interactions API steps[].content[]
            val texts = mutableListOf<String>()
            val steps = root["steps"] as? JsonArray
            if (!steps.isNullOrEmpty()) {
                for (stepEl in steps) {
                    val stepObj = stepEl as? JsonObject ?: continue
                    val content = stepObj["content"] as? JsonArray ?: continue
                    collectTextBlocks(content, texts)
                }
            }

            // 2. Fallback outputs[] array format
            if (texts.isEmpty()) {
                val outputs = root["outputs"] as? JsonArray
                if (!outputs.isNullOrEmpty()) {
                    collectTextBlocks(outputs, texts)
                }
            }

            // 3. Fallback generateContent candidates[] envelope
            if (texts.isEmpty() && root["candidates"] is JsonArray) {
                return@runCatching extractCandidateText(rawResponse, apiKey)
            }

            val joined = texts.joinToString("\n").trim()
            if (joined.isEmpty()) {
                return@runCatching Result.failure(
                    IllegalArgumentException("Gemini Interactions API không trả về văn bản.")
                )
            }
            Result.success(joined)
        }.getOrElse { error ->
            Result.failure(
                sanitizeKeyFromError(
                    IllegalArgumentException(
                        "Phản hồi từ Gemini Interactions API không đúng định dạng JSON: ${error.message ?: "lỗi phân tích"}"
                    ),
                    apiKey
                )
            )
        }
    }

    private fun collectTextBlocks(array: JsonArray, out: MutableList<String>) {
        for (el in array) {
            val obj = el as? JsonObject ?: continue
            val isThoughtFlag = (obj["thought"] as? JsonPrimitive)?.booleanOrNull == true
            val blockType = (obj["type"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            if (isThoughtFlag || blockType.equals("thought", ignoreCase = true)) continue
            val directText = (obj["text"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            if (!directText.isNullOrBlank()) {
                out += directText
            } else {
                val nested = obj["content"] as? JsonArray
                if (nested != null) {
                    collectTextBlocks(nested, out)
                }
            }
        }
    }

    private fun extractRootApiError(root: JsonObject): String? {
        val errorElement = root["error"]
        return when (errorElement) {
            is JsonObject -> (errorElement["message"] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.contentOrNull
                ?: errorElement.toString()
            is JsonPrimitive -> errorElement.takeIf { it.isString }?.contentOrNull
            else -> null
        }?.trim()?.takeIf { it.isNotEmpty() }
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
        return validateExtractedVocabList(analysis.extractedVocab)
    }

    private fun validateExamImageAnalysis(analysis: ExamImageAnalysis): String? {
        if (analysis.explanationVi.isBlank()) {
            return "Kết quả quét ảnh thiếu nội dung giải thích (explanationVi)."
        }
        return validateExtractedVocabList(analysis.extractedVocab)
    }

    private fun validateExtractedVocabList(vocabList: List<VocabSeedDto>): String? {
        val seenIds = mutableSetOf<String>()
        for (vocab in vocabList) {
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
        const val INTERACTIONS_URL = "https://generativelanguage.googleapis.com/v1beta/interactions"
        const val MISSING_API_KEY_ERROR = "Chưa nhập Gemini API key"
        private const val API_KEY_HEADER = "x-goog-api-key"
        private const val JSON_MIME_TYPE = "application/json"
        private val SUPPORTED_IMAGE_MIME_TYPES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
        private val MODEL_NAME_REGEX = Regex("^[a-zA-Z0-9._-]+$")

        val SUGGESTED_MODELS: List<GeminiModelPreset> = listOf(
            GeminiModelPreset(
                id = DEFAULT_MODEL,
                labelVi = "3.5 Flash Lite",
                descriptionVi = "Mặc định • Nhanh & tiết kiệm"
            ),
            GeminiModelPreset(
                id = "gemini-2.5-flash-lite",
                labelVi = "2.5 Flash Lite",
                descriptionVi = "Dự phòng nhẹ"
            ),
            GeminiModelPreset(
                id = "gemini-2.5-pro",
                labelVi = "2.5 Pro",
                descriptionVi = "Phân tích đề & ảnh sâu"
            )
        )

        fun normalizeModelName(raw: String): String? {
            val cleaned = raw.trim().removePrefix("models/").trim()
            return cleaned.takeIf { it.isNotEmpty() && MODEL_NAME_REGEX.matches(it) }
        }
    }
}
