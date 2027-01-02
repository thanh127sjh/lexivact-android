package com.lexivact.app.data.remote

import com.lexivact.app.domain.model.ExamPhase
import com.lexivact.app.domain.model.PackValidator
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private data class RecordedRequest(
    val url: String,
    val bodyJson: String,
    val headers: Map<String, String>
)

private class FakeGeminiHttpTransport(
    private val responder: (RecordedRequest) -> Result<String>
) : GeminiHttpTransport {
    val requests = mutableListOf<RecordedRequest>()

    override suspend fun postJson(
        url: String,
        bodyJson: String,
        headers: Map<String, String>
    ): Result<String> {
        val request = RecordedRequest(url = url, bodyJson = bodyJson, headers = headers)
        requests.add(request)
        return responder(request)
    }
}

class GeminiTutorClientTest {

    private fun wrapCandidateText(text: String): String {
        val escaped = PackValidator.json.encodeToString(
            kotlinx.serialization.serializer<String>(),
            text
        )
        return """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": $escaped }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
    }

    @Test
    fun blankApiKey_failsFastWithoutCallingTransport() = runTest {
        val transport = FakeGeminiHttpTransport {
            Result.success(wrapCandidateText("should not run"))
        }
        val client = GeminiTutorClient(transport)

        val explainResult = client.explainMistake(
            apiKey = "   ",
            questionPrompt = "The number of students ____ increased.",
            options = listOf("has", "have", "are", "were"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "SUBJECT_VERB_AGREEMENT"
        )
        val analyzeResult = client.analyzeExternalText(
            apiKey = "",
            pastedText = "Cities expand green corridors to mitigate heat."
        )
        val drillResult = client.generateMistakeDrill(
            apiKey = "\t\n",
            topTrapTags = listOf("SUBJECT_VERB_AGREEMENT"),
            phase = ExamPhase.VACT,
            count = 1
        )

        assertTrue(explainResult.isFailure)
        assertTrue(explainResult.exceptionOrNull()?.message.orEmpty().contains("Chưa nhập Gemini API key"))
        assertTrue(analyzeResult.isFailure)
        assertTrue(analyzeResult.exceptionOrNull()?.message.orEmpty().contains("Chưa nhập Gemini API key"))
        assertTrue(drillResult.isFailure)
        assertTrue(drillResult.exceptionOrNull()?.message.orEmpty().contains("Chưa nhập Gemini API key"))
        assertEquals(0, transport.requests.size)
    }

    @Test
    fun generateMistakeDrill_sendsJsonMimeTypeAndParsesMarkdownFencedPack() = runTest {
        val validPackJson = PackValidator.generateSamplePackJson()
        val fencedResponse = "```json\n$validPackJson\n```"
        val transport = FakeGeminiHttpTransport {
            Result.success(wrapCandidateText(fencedResponse))
        }
        val client = GeminiTutorClient(transport)

        val result = client.generateMistakeDrill(
            apiKey = "test-secret-key-123",
            topTrapTags = listOf("SUBJECT_VERB_AGREEMENT"),
            phase = ExamPhase.VACT,
            count = 3
        )

        assertTrue(result.isSuccess)
        val pack = result.getOrThrow()
        assertEquals("sample_lexivact_v1", pack.packId)
        assertEquals(3, pack.questions.size)

        assertEquals(1, transport.requests.size)
        val req = transport.requests.single()
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",
            req.url
        )
        assertFalse("API key must not be embedded in URL", req.url.contains("test-secret-key-123"))
        assertEquals("test-secret-key-123", req.headers["x-goog-api-key"])

        val body = PackValidator.json.parseToJsonElement(req.bodyJson).jsonObject
        val generationConfig = body["generationConfig"]?.jsonObject
        assertEquals(
            "application/json",
            generationConfig?.get("responseMimeType")?.jsonPrimitive?.content
        )
    }

    @Test
    fun generateMistakeDrill_rejectsMalformedJsonFromGemini() = runTest {
        val transport = FakeGeminiHttpTransport {
            Result.success(wrapCandidateText("```json\n{ not valid json \n```"))
        }
        val client = GeminiTutorClient(transport)

        val result = client.generateMistakeDrill(
            apiKey = "test-key",
            topTrapTags = listOf("TENSE"),
            phase = ExamPhase.VACT,
            count = 2
        )

        assertTrue(result.isFailure)
        val msg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected Vietnamese validation error, got: $msg", msg.contains("JSON không hợp lệ"))
    }

    @Test
    fun generateMistakeDrill_rejectsOutOfBoundsCorrectIndex() = runTest {
        val badPack = PackValidator.generateSamplePackJson().replace(
            "\"correctIndex\": 2",
            "\"correctIndex\": 4"
        )
        val transport = FakeGeminiHttpTransport {
            Result.success(wrapCandidateText("```json\n$badPack\n```"))
        }
        val client = GeminiTutorClient(transport)

        val result = client.generateMistakeDrill(
            apiKey = "test-key",
            topTrapTags = listOf("SUBJECT_VERB_AGREEMENT"),
            phase = ExamPhase.VACT,
            count = 3
        )

        assertTrue(result.isFailure)
        val msg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected correctIndex validation error, got: $msg", msg.contains("correctIndex"))
    }

    @Test
    fun analyzeExternalText_extractsExplanationAndStructuredVocab() = runTest {
        val analysisPayload = """
            ```json
            {
              "summaryVi": "Đoạn văn nói về việc mở rộng mảng xanh đô thị để giảm hiệu ứng đảo nhiệt.",
              "sentenceBreakdowns": [
                {
                  "sentence": "Cities expand shaded corridors to mitigate extreme heat.",
                  "structureVi": "S (Cities) + V (expand) + O (shaded corridors) + to-V chỉ mục đích.",
                  "keyVocabularyNoteVi": "mitigate (v): làm giảm nhẹ."
                }
              ],
              "extractedVocab": [
                {
                  "id": "ai_mitigate_001",
                  "word": "mitigate",
                  "pos": "v",
                  "ipa": "/ˈmɪt.ɪ.ɡeɪt/",
                  "meaningVi": "làm giảm nhẹ",
                  "theme": "Environment",
                  "cefrLevel": "C1",
                  "clozeSentence": "Green roofs help ____ urban heat islands.",
                  "clozeAnswer": "mitigate"
                }
              ]
            }
            ```
        """.trimIndent()
        val transport = FakeGeminiHttpTransport {
            Result.success(wrapCandidateText(analysisPayload))
        }
        val client = GeminiTutorClient(transport)

        val result = client.analyzeExternalText(
            apiKey = "test-key",
            pastedText = "Cities expand shaded corridors to mitigate extreme heat."
        )

        assertTrue(result.isSuccess)
        val analysis = result.getOrThrow()
        assertTrue(analysis.summaryVi.contains("mảng xanh đô thị"))
        assertEquals(1, analysis.sentenceBreakdowns.size)
        assertEquals(1, analysis.extractedVocab.size)
        assertEquals("mitigate", analysis.extractedVocab.single().word)
        assertTrue(analysis.extractedVocab.single().clozeSentence.contains(PackValidator.CLOZE_PLACEHOLDER))

        val reqBody = PackValidator.json.parseToJsonElement(transport.requests.single().bodyJson).jsonObject
        val responseMime = reqBody["generationConfig"]?.jsonObject?.get("responseMimeType")?.jsonPrimitive?.content
        assertEquals("application/json", responseMime)
    }

    @Test
    fun analyzeExternalText_rejectsVocabMissingClozePlaceholder() = runTest {
        val badAnalysis = """
            {
              "summaryVi": "Tóm tắt hợp lệ.",
              "sentenceBreakdowns": [],
              "extractedVocab": [
                {
                  "id": "ai_bad_1",
                  "word": "mitigate",
                  "pos": "v",
                  "meaningVi": "làm giảm nhẹ",
                  "clozeSentence": "No blank here.",
                  "clozeAnswer": "mitigate"
                }
              ]
            }
        """.trimIndent()
        val transport = FakeGeminiHttpTransport {
            Result.success(wrapCandidateText(badAnalysis))
        }
        val client = GeminiTutorClient(transport)

        val result = client.analyzeExternalText(
            apiKey = "test-key",
            pastedText = "Sample paragraph."
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("____"))
    }

    @Test
    fun explainMistake_returnsParsedTextAndDoesNotLeakKeyOnError() = runTest {
        val successTransport = FakeGeminiHttpTransport {
            Result.success(wrapCandidateText("Đáp án đúng là A vì 'The number of' là chủ ngữ số ít."))
        }
        val successClient = GeminiTutorClient(successTransport)
        val ok = successClient.explainMistake(
            apiKey = "secret-xyz",
            questionPrompt = "The number of buses ____ doubled.",
            options = listOf("has", "have", "are", "were"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "SUBJECT_VERB_AGREEMENT"
        )
        assertTrue(ok.isSuccess)
        assertTrue(ok.getOrThrow().contains("The number of"))
        val sentBody = PackValidator.json.parseToJsonElement(successTransport.requests.single().bodyJson).jsonObject
        val promptText = sentBody["contents"]?.jsonArray?.get(0)?.jsonObject
            ?.get("parts")?.jsonArray?.get(0)?.jsonObject
            ?.get("text")?.jsonPrimitive?.content.orEmpty()
        assertTrue(promptText.contains("SUBJECT_VERB_AGREEMENT"))

        val errorTransport = FakeGeminiHttpTransport {
            Result.failure(IOException("HTTP 403 Forbidden"))
        }
        val failClient = GeminiTutorClient(errorTransport)
        val fail = failClient.explainMistake(
            apiKey = "secret-xyz",
            questionPrompt = "Prompt",
            options = listOf("a", "b", "c", "d"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "TAG"
        )
        assertTrue(fail.isFailure)
        assertFalse(fail.exceptionOrNull()?.message.orEmpty().contains("secret-xyz"))
    }

    @Test
    fun malformedEnvelopes_returnFailureWithoutUncaughtExceptions() = runTest {
        val malformedEnvelopes = listOf(
            """{"error": "bad request"}""",
            """{"candidates": [null]}""",
            """{"candidates": [{"content": {"parts": [{"text": null}]}}]}""",
            """{"candidates": [{"content": {"parts": ["not-an-object"]}}]}""",
            """["unexpected-array"]"""
        )
        for (envelope in malformedEnvelopes) {
            val transport = FakeGeminiHttpTransport { Result.success(envelope) }
            val client = GeminiTutorClient(transport)
            val result = client.explainMistake(
                apiKey = "top-secret-key",
                questionPrompt = "Prompt",
                options = listOf("a", "b", "c", "d"),
                correctIndex = 0,
                chosenIndex = 1,
                trapTag = "TAG"
            )
            assertTrue("Expected failure for envelope: $envelope", result.isFailure)
            assertFalse(
                "Error message must not leak key for envelope: $envelope",
                result.exceptionOrNull()?.message.orEmpty().contains("top-secret-key")
            )
        }
    }

    @Test
    fun sanitizeKeyFromError_redactsApiKeyInTransportAndApiErrors() = runTest {
        val secretKey = "AIzaSy-secret-token-999"

        val transportFail = FakeGeminiHttpTransport {
            Result.failure(IOException("Request failed with key $secretKey at proxy"))
        }
        val transportClient = GeminiTutorClient(transportFail)
        val transportRes = transportClient.explainMistake(
            apiKey = secretKey,
            questionPrompt = "Prompt",
            options = listOf("a", "b", "c", "d"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "TAG"
        )
        assertTrue(transportRes.isFailure)
        val transportMsg = transportRes.exceptionOrNull()?.message.orEmpty()
        assertFalse("Transport error leaked key: $transportMsg", transportMsg.contains(secretKey))
        assertTrue("Expected [REDACTED] in transport error: $transportMsg", transportMsg.contains("[REDACTED]"))

        val apiErrorEnvelope = """{"error": {"message": "API key not valid: $secretKey"}}"""
        val apiFail = FakeGeminiHttpTransport { Result.success(apiErrorEnvelope) }
        val apiClient = GeminiTutorClient(apiFail)
        val apiRes = apiClient.explainMistake(
            apiKey = secretKey,
            questionPrompt = "Prompt",
            options = listOf("a", "b", "c", "d"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "TAG"
        )
        assertTrue(apiRes.isFailure)
        val apiMsg = apiRes.exceptionOrNull()?.message.orEmpty()
        assertFalse("API error leaked key: $apiMsg", apiMsg.contains(secretKey))
        assertTrue("Expected [REDACTED] in API error: $apiMsg", apiMsg.contains("[REDACTED]"))

        val stringApiErrorEnvelope = """{"error": "Rejected key $secretKey"}"""
        val stringApiFail = FakeGeminiHttpTransport { Result.success(stringApiErrorEnvelope) }
        val stringApiClient = GeminiTutorClient(stringApiFail)
        val stringApiRes = stringApiClient.explainMistake(
            apiKey = secretKey,
            questionPrompt = "Prompt",
            options = listOf("a", "b", "c", "d"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "TAG"
        )
        assertTrue(stringApiRes.isFailure)
        val stringApiMsg = stringApiRes.exceptionOrNull()?.message.orEmpty()
        assertFalse("String API error leaked key: $stringApiMsg", stringApiMsg.contains(secretKey))
        assertTrue("Expected [REDACTED] in string API error: $stringApiMsg", stringApiMsg.contains("[REDACTED]"))
    }

    @Test
    fun okHttpDefaultClient_disablesHttpAndSslRedirects() {
        val client = OkHttpGeminiHttpTransport.defaultClient()
        assertFalse("HTTP redirects must be disabled when sending API key headers", client.followRedirects)
        assertFalse("HTTPS redirects must be disabled when sending API key headers", client.followSslRedirects)
    }

    @Test
    fun extractCandidateText_skipsGemini25ThoughtPartsForTextAndJson() = runTest {
        val validPackJson = PackValidator.generateSamplePackJson()
        val escapedPack = PackValidator.json.encodeToString(
            kotlinx.serialization.serializer<String>(),
            validPackJson
        )
        val envelopeWithThought = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "Internal chain-of-thought reasoning that would break JSON parsing.", "thought": true },
                      { "text": $escapedPack, "thought": false }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val client = GeminiTutorClient(FakeGeminiHttpTransport { Result.success(envelopeWithThought) })
        val drillResult = client.generateMistakeDrill(
            apiKey = "test-key",
            topTrapTags = listOf("SUBJECT_VERB_AGREEMENT"),
            phase = ExamPhase.VACT,
            count = 3
        )
        assertTrue("Expected thought part to be ignored cleanly: ${drillResult.exceptionOrNull()}", drillResult.isSuccess)
        assertEquals(3, drillResult.getOrThrow().questions.size)

        val thoughtOnlyEnvelope = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "Only thinking tokens", "thought": true }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        val thoughtOnlyClient = GeminiTutorClient(FakeGeminiHttpTransport { Result.success(thoughtOnlyEnvelope) })
        val thoughtOnlyResult = thoughtOnlyClient.explainMistake(
            apiKey = "test-key",
            questionPrompt = "Prompt",
            options = listOf("a", "b", "c", "d"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "TAG"
        )
        assertTrue(thoughtOnlyResult.isFailure)
    }

    @Test
    fun generateMistakeDrill_rejectsEmptyQuestionsArray() = runTest {
        val emptyQuestionsPack = """
            {
              "schemaVersion": 1,
              "packId": "ai_empty_drill",
              "title": "Empty Drill",
              "phase": "VACT",
              "vocab": [],
              "grammarModules": [],
              "passages": [],
              "questions": [],
              "mockExams": []
            }
        """.trimIndent()
        val client = GeminiTutorClient(FakeGeminiHttpTransport { Result.success(wrapCandidateText(emptyQuestionsPack)) })
        val result = client.generateMistakeDrill(
            apiKey = "test-key",
            topTrapTags = listOf("TENSE"),
            phase = ExamPhase.VACT,
            count = 6
        )
        assertTrue("Empty questions pack must be rejected", result.isFailure)
        val msg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected Vietnamese empty-questions error, got: $msg", msg.contains("rỗng"))
    }

    @Test
    fun normalizeModelName_stripsModelsPrefixAndRejectsInvalidNames() {
        assertEquals("gemini-3.5-flash-lite", GeminiTutorClient.normalizeModelName("gemini-3.5-flash-lite"))
        assertEquals("gemini-3.5-flash-lite", GeminiTutorClient.normalizeModelName("  models/gemini-3.5-flash-lite  "))
        assertEquals("gemini-2.5-pro.1_test", GeminiTutorClient.normalizeModelName("models/gemini-2.5-pro.1_test"))
        assertEquals(null, GeminiTutorClient.normalizeModelName(""))
        assertEquals(null, GeminiTutorClient.normalizeModelName("   "))
        assertEquals(null, GeminiTutorClient.normalizeModelName("models/"))
        assertEquals(null, GeminiTutorClient.normalizeModelName("../other-endpoint"))
        assertEquals(null, GeminiTutorClient.normalizeModelName("gemini?key=abc"))
        assertEquals(null, GeminiTutorClient.normalizeModelName("gemini flash"))
    }

    @Test
    fun modelNameProvider_routesDynamicallyFallsBackOnBlankAndRejectsInvalidWithoutHttpCall() = runTest {
        var currentModel = "  models/gemini-3.5-flash-preview  "
        val transport = FakeGeminiHttpTransport {
            Result.success(wrapCandidateText("Giải thích ngắn gọn."))
        }
        val client = GeminiTutorClient(
            httpTransport = transport,
            modelNameProvider = { currentModel }
        )

        val customResult = client.explainMistake(
            apiKey = "test-key",
            questionPrompt = "Q",
            options = listOf("a", "b", "c", "d"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "TENSE"
        )
        assertTrue(customResult.isSuccess)
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-preview:generateContent",
            transport.requests.last().url
        )

        currentModel = "   "
        val fallbackResult = client.explainMistake(
            apiKey = "test-key",
            questionPrompt = "Q",
            options = listOf("a", "b", "c", "d"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "TENSE"
        )
        assertTrue(fallbackResult.isSuccess)
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",
            transport.requests.last().url
        )

        val requestCountBeforeInvalid = transport.requests.size
        currentModel = "../evil"
        val invalidResult = client.explainMistake(
            apiKey = "test-key",
            questionPrompt = "Q",
            options = listOf("a", "b", "c", "d"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "TENSE"
        )
        assertTrue(invalidResult.isFailure)
        assertTrue(invalidResult.exceptionOrNull()?.message.orEmpty().contains("không hợp lệ"))
        assertEquals(requestCountBeforeInvalid, transport.requests.size)
    }

    @Test
    fun interactionsApiMode_postsToInteractionsEndpointAndParsesStepsAndOutputs() = runTest {
        val stepsResponse = """
            {
              "id": "interactions_001",
              "status": "completed",
              "model": "gemini-3.5-flash-lite",
              "steps": [
                {
                  "step_type": "model_output",
                  "content": [
                    { "type": "thought", "text": "hidden reasoning" },
                    { "type": "text", "text": "Đáp án đúng là A theo hòa hợp chủ ngữ." }
                  ]
                }
              ]
            }
        """.trimIndent()

        val transport = FakeGeminiHttpTransport { Result.success(stepsResponse) }
        val client = GeminiTutorClient(
            httpTransport = transport,
            apiModeProvider = { GeminiApiMode.INTERACTIONS }
        )

        val res = client.explainMistake(
            apiKey = "secret-interactions-key",
            questionPrompt = "The number of buses ____ doubled.",
            options = listOf("has", "have", "are", "were"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "SUBJECT_VERB_AGREEMENT"
        )
        assertTrue("Expected success: ${res.exceptionOrNull()}", res.isSuccess)
        assertEquals("Đáp án đúng là A theo hòa hợp chủ ngữ.", res.getOrThrow())

        val req = transport.requests.single()
        assertEquals(GeminiTutorClient.INTERACTIONS_URL, req.url)
        assertEquals("secret-interactions-key", req.headers["x-goog-api-key"])
        val reqBody = PackValidator.json.parseToJsonElement(req.bodyJson).jsonObject
        assertEquals("gemini-3.5-flash-lite", reqBody["model"]?.jsonPrimitive?.content)
        assertTrue(reqBody["input"]?.jsonPrimitive?.content.orEmpty().contains("SUBJECT_VERB_AGREEMENT"))

        // Also verify outputs[] fallback format
        val outputsResponse = """
            {
              "id": "interactions_002",
              "outputs": [
                { "type": "text", "text": "Phản hồi qua outputs." }
              ]
            }
        """.trimIndent()
        val outputsClient = GeminiTutorClient(
            httpTransport = FakeGeminiHttpTransport { Result.success(outputsResponse) },
            apiModeProvider = { GeminiApiMode.INTERACTIONS }
        )
        val outRes = outputsClient.explainMistake(
            apiKey = "key",
            questionPrompt = "Q",
            options = listOf("a", "b", "c", "d"),
            correctIndex = 0,
            chosenIndex = 1,
            trapTag = "TENSE"
        )
        assertTrue(outRes.isSuccess)
        assertEquals("Phản hồi qua outputs.", outRes.getOrThrow())
    }

    @Test
    fun analyzeExamImage_sendsMultimodalPayloadAndValidatesVocabInBothApiModes() = runTest {
        val visionJson = """
            ```json
            {
              "transcribedExcerpt": "14. The committee (A) have reached (B) a unanimous decision...",
              "explanationVi": "Đáp án sai là A (have reached -> has reached) vì 'The committee' đóng vai trò tập thể thống nhất.",
              "keyTakeawayVi": "Danh từ tập hợp đi với hành động thống nhất chia động từ số ít.",
              "extractedVocab": [
                {
                  "id": "ai_scan_unanimous_adj",
                  "word": "unanimous",
                  "pos": "adj",
                  "ipa": "/juːˈnæn.ɪ.məs/",
                  "meaningVi": "nhất trí, đồng lòng",
                  "theme": "Đề giấy",
                  "cefrLevel": "C1",
                  "clozeSentence": "The jury reached a ____ verdict after three hours.",
                  "clozeAnswer": "unanimous",
                  "exampleVi": "Bồi thẩm đoàn đạt được phán quyết nhất trí sau ba giờ."
                }
              ]
            }
            ```
        """.trimIndent()

        // 1. Standard generateContent multimodal inline_data
        val gcTransport = FakeGeminiHttpTransport { Result.success(wrapCandidateText(visionJson)) }
        val gcClient = GeminiTutorClient(gcTransport)
        val gcResult = gcClient.analyzeExamImage(
            apiKey = "vision-key-1",
            imageBase64 = "ZmFrZV9qcGVnX2J5dGVz",
            mimeType = "image/jpeg",
            userNote = "Giải thích câu 14"
        )
        assertTrue("Expected Vision generateContent success: ${gcResult.exceptionOrNull()}", gcResult.isSuccess)
        val gcParsed = gcResult.getOrThrow()
        assertTrue(gcParsed.explanationVi.contains("has reached"))
        assertEquals(1, gcParsed.extractedVocab.size)
        assertEquals("unanimous", gcParsed.extractedVocab.single().word)

        val gcBody = PackValidator.json.parseToJsonElement(gcTransport.requests.single().bodyJson).jsonObject
        val parts = gcBody["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray
        assertEquals(2, parts.size)
        assertEquals("image/jpeg", parts[1].jsonObject["inline_data"]!!.jsonObject["mime_type"]!!.jsonPrimitive.content)
        assertEquals("ZmFrZV9qcGVnX2J5dGVz", parts[1].jsonObject["inline_data"]!!.jsonObject["data"]!!.jsonPrimitive.content)

        // 2. Interactions API multimodal input array
        val escapedVision = PackValidator.json.encodeToString(kotlinx.serialization.serializer<String>(), visionJson)
        val intEnvelope = """{"steps":[{"step_type":"model_output","content":[{"type":"text","text":$escapedVision}]}]}"""
        val intTransport = FakeGeminiHttpTransport { Result.success(intEnvelope) }
        val intClient = GeminiTutorClient(
            httpTransport = intTransport,
            apiModeProvider = { GeminiApiMode.INTERACTIONS }
        )
        val intResult = intClient.analyzeExamImage(
            apiKey = "vision-key-2",
            imageBase64 = "ZmFrZV9qcGVnX2J5dGVz",
            mimeType = "image/jpeg"
        )
        assertTrue("Expected Vision Interactions success: ${intResult.exceptionOrNull()}", intResult.isSuccess)
        val intBody = PackValidator.json.parseToJsonElement(intTransport.requests.single().bodyJson).jsonObject
        val inputArr = intBody["input"]!!.jsonArray
        assertEquals("image", inputArr[1].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("ZmFrZV9qcGVnX2J5dGVz", inputArr[1].jsonObject["data"]!!.jsonPrimitive.content)

        // 3. Rejects unsupported MIME type & blank image without network call
        val badMime = gcClient.analyzeExamImage(apiKey = "k", imageBase64 = "abc", mimeType = "application/pdf")
        assertTrue(badMime.isFailure)
        val emptyImg = gcClient.analyzeExamImage(apiKey = "k", imageBase64 = "  ", mimeType = "image/jpeg")
        assertTrue(emptyImg.isFailure)
        assertEquals(1, gcTransport.requests.size)
    }

    @Test
    fun suggestedModels_containsDefaultModelAndValidNormalizedIds() {
        assertTrue(GeminiTutorClient.SUGGESTED_MODELS.any { it.id == GeminiTutorClient.DEFAULT_MODEL })
        for (preset in GeminiTutorClient.SUGGESTED_MODELS) {
            assertEquals(preset.id, GeminiTutorClient.normalizeModelName(preset.id))
            assertTrue(preset.labelVi.isNotBlank())
        }
    }
}
