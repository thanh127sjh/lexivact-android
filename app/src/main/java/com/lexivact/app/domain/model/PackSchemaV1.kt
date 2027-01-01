package com.lexivact.app.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class ExamPhase {
    VACT,
    THPTQG,
    SHARED
}

@Serializable
enum class QuestionType {
    VACT_WORD_CHOICE,
    VACT_ERROR_ID,
    VACT_CLOSEST_MEANING,
    VACT_READING,
    THPT_AD_CLOZE,
    THPT_LEAFLET_CLOZE,
    THPT_ORDERING,
    THPT_CLAUSE_INSERT,
    THPT_READING
}

@Serializable
data class VocabSeedDto(
    val id: String,
    val word: String,
    val pos: String,
    val ipa: String = "",
    val meaningVi: String,
    val theme: String = "General",
    val cefrLevel: String = "B1",
    val wordFamily: List<String> = emptyList(),
    val collocations: List<String> = emptyList(),
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList(),
    val clozeSentence: String,
    val clozeAnswer: String,
    val exampleVi: String = "",
    val spellingTrapNote: String = ""
)

@Serializable
data class TrapRowDto(
    val signal: String,
    val commonMistake: String,
    val reason: String,
    val rule: String,
    val contrastExample: String,
    val selfCheck: String
)

@Serializable
data class GrammarModuleSeedDto(
    val id: String,
    val orderIndex: Int,
    val title: String,
    val coreIdeaVi: String,
    val formulaAndSignals: List<String> = emptyList(),
    val trapMatrix: List<TrapRowDto> = emptyList(),
    val starterQuestionCount: Int = 12,
    val advancedQuestionCount: Int = 8,
    val phase: ExamPhase = ExamPhase.VACT
)

@Serializable
data class ReadingPassageSeedDto(
    val id: String,
    val title: String,
    val phase: ExamPhase = ExamPhase.VACT,
    val cefrLevel: String,
    val textType: String = "ARTICLE",
    val paragraphs: List<String>,
    val sentences: List<String> = emptyList(),
    val wordCount: Int = 0
) {
    /**
     * Returns explicit [sentences] when provided, otherwise splits [paragraphs]
     * deterministically on sentence-ending punctuation followed by whitespace.
     */
    fun resolvedSentences(): List<String> {
        if (sentences.isNotEmpty()) {
            return sentences
        }
        return paragraphs.flatMap { paragraph ->
            paragraph.trim()
                .split(SENTENCE_SPLIT_REGEX)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }
    }

    private companion object {
        val SENTENCE_SPLIT_REGEX = Regex("(?<=[.!?])\\s+")
    }
}

@Serializable
data class QuestionSeedDto(
    val id: String,
    val type: QuestionType,
    val phase: ExamPhase = ExamPhase.VACT,
    val moduleId: String? = null,
    val passageId: String? = null,
    val difficulty: String = "STARTER",
    val prompt: String,
    val segments: List<String> = emptyList(),
    val options: List<String>,
    val correctIndex: Int,
    val optionExplanations: List<String>,
    val trapTag: String,
    val evidenceSentenceIdx: Int? = null,
    val sourceLabel: String = ""
)

@Serializable
data class MockExamSeedDto(
    val id: String,
    val title: String,
    val phase: ExamPhase,
    val durationMinutes: Int,
    val questionIds: List<String>,
    val description: String = ""
)

@Serializable
data class GlossaryEntryDto(
    val lemma: String,
    val pos: String,
    val ipa: String,
    val meaningVi: String,
    val cefrLevel: String = ""
)

@Serializable
data class GlossaryPackV1(
    val schemaVersion: Int = 1,
    val license: String,
    val attribution: String,
    val entries: List<GlossaryEntryDto>
)

@Serializable
data class SeedPackRefDto(
    val packId: String,
    val fileName: String,
    val phase: ExamPhase = ExamPhase.SHARED,
    val sha256: String = ""
)

@Serializable
data class SeedManifestDto(
    val schemaVersion: Int = 1,
    val seedVersion: Int,
    val glossaryFile: String = "offline_glossary_v1.json",
    val packs: List<SeedPackRefDto> = emptyList()
)

@Serializable
data class LexiVactPackV1(
    val schemaVersion: Int = 1,
    val packId: String,
    val title: String,
    val phase: ExamPhase,
    val vocab: List<VocabSeedDto> = emptyList(),
    val grammarModules: List<GrammarModuleSeedDto> = emptyList(),
    val passages: List<ReadingPassageSeedDto> = emptyList(),
    val questions: List<QuestionSeedDto> = emptyList(),
    val mockExams: List<MockExamSeedDto> = emptyList()
)

object PackValidator {
    const val SUPPORTED_SCHEMA_VERSION = 1
    const val CLOZE_PLACEHOLDER = "____"

    val json: Json = Json {
        ignoreUnknownKeys = false
        encodeDefaults = true
        prettyPrint = true
        isLenient = false
    }

    fun stripMarkdownFences(raw: String): String {
        val cleaned = raw.removePrefix("\uFEFF").trim()
        if (!cleaned.startsWith("```")) return cleaned
        val firstNewline = cleaned.indexOf('\n')
        if (firstNewline == -1) return cleaned
        val afterOpening = cleaned.substring(firstNewline + 1)
        val closingIdx = afterOpening.lastIndexOf("```")
        if (closingIdx == -1) return cleaned
        return afterOpening.substring(0, closingIdx).trim()
    }

    fun parseAndValidate(rawJson: String): Result<LexiVactPackV1> {
        val cleaned = stripMarkdownFences(rawJson)
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Nội dung JSON trống."))
        }
        val pack = try {
            json.decodeFromString<LexiVactPackV1>(cleaned)
        } catch (e: SerializationException) {
            return Result.failure(
                IllegalArgumentException("JSON không hợp lệ hoặc thiếu trường bắt buộc: ${e.message}")
            )
        } catch (e: IllegalArgumentException) {
            return Result.failure(
                IllegalArgumentException("JSON không hợp lệ: ${e.message}")
            )
        }

        val error = validatePack(pack)
        return if (error != null) {
            Result.failure(IllegalArgumentException(error))
        } else {
            Result.success(pack)
        }
    }

    fun parseAndValidateGlossary(rawJson: String): Result<GlossaryPackV1> {
        val cleaned = stripMarkdownFences(rawJson)
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Nội dung JSON từ điển trống."))
        }
        val glossary = try {
            json.decodeFromString<GlossaryPackV1>(cleaned)
        } catch (e: SerializationException) {
            return Result.failure(
                IllegalArgumentException("JSON từ điển không hợp lệ hoặc thiếu trường bắt buộc: ${e.message}")
            )
        } catch (e: IllegalArgumentException) {
            return Result.failure(
                IllegalArgumentException("JSON từ điển không hợp lệ: ${e.message}")
            )
        }

        val error = validateGlossary(glossary)
        return if (error != null) {
            Result.failure(IllegalArgumentException(error))
        } else {
            Result.success(glossary)
        }
    }

    fun generateSamplePackJson(): String {
        val sample = LexiVactPackV1(
            schemaVersion = SUPPORTED_SCHEMA_VERSION,
            packId = "sample_lexivact_v1",
            title = "Gói mẫu LexiVACT v1",
            phase = ExamPhase.SHARED,
            vocab = listOf(
                VocabSeedDto(
                    id = "sample_v_001",
                    word = "measures",
                    pos = "n",
                    ipa = "/ˈmeʒ.əz/",
                    meaningVi = "biện pháp",
                    theme = "Environment & Climate",
                    cefrLevel = "B2",
                    wordFamily = listOf("measure (v/n)", "measurable (adj)"),
                    collocations = listOf("take urgent measures", "effective measures"),
                    synonyms = listOf("steps", "actions"),
                    antonyms = listOf("inaction"),
                    clozeSentence = "Governments must take urgent ____ to curb carbon emissions.",
                    clozeAnswer = "measures",
                    exampleVi = "Chính phủ phải thực hiện các biện pháp khẩn cấp để cắt giảm khí thải carbon.",
                    spellingTrapNote = "Dễ gõ dư chữ s thành meassures."
                )
            ),
            grammarModules = listOf(
                GrammarModuleSeedDto(
                    id = "sample_g_001",
                    orderIndex = 1,
                    title = "Hòa hợp chủ ngữ – động từ",
                    coreIdeaVi = "Động từ chia theo danh từ trung tâm của chủ ngữ, không chia theo danh từ đứng sau giới từ.",
                    formulaAndSignals = listOf(
                        "The number of + N số nhiều + V số ít",
                        "A number of + N số nhiều + V số nhiều"
                    ),
                    trapMatrix = listOf(
                        TrapRowDto(
                            signal = "The number of / A number of + N(pl)",
                            commonMistake = "Chia động từ số nhiều sau 'The number of'",
                            reason = "Nhầm danh từ số nhiều đứng sau 'of' là chủ ngữ chính",
                            rule = "'The number' là chủ ngữ số ít nên động từ chia số ít",
                            contrastExample = "The number of learners IS growing. / A number of learners ARE ready.",
                            selfCheck = "The number of electric buses ____ doubled. (has/have)"
                        )
                    ),
                    starterQuestionCount = 12,
                    advancedQuestionCount = 8,
                    phase = ExamPhase.VACT
                )
            ),
            passages = listOf(
                ReadingPassageSeedDto(
                    id = "sample_p_001",
                    title = "Urban Green Corridors",
                    phase = ExamPhase.VACT,
                    cefrLevel = "B2",
                    textType = "ARTICLE",
                    paragraphs = listOf(
                        "Cities across Southeast Asia are expanding tree-lined corridors. These shaded routes mitigate heat island effects during peak summer.",
                        "Local planners also combine rain gardens with permeable pavements. As a result, flash flooding decreases significantly."
                    ),
                    wordCount = 34
                )
            ),
            questions = listOf(
                QuestionSeedDto(
                    id = "sample_q_err_001",
                    type = QuestionType.VACT_ERROR_ID,
                    phase = ExamPhase.VACT,
                    moduleId = "sample_g_001",
                    difficulty = "STARTER",
                    prompt = "The number of students enrolling in online coding courses have risen sharply this year.",
                    segments = listOf("The number of", "enrolling in", "have risen", "this year"),
                    options = listOf("The number of", "enrolling in", "have risen", "this year"),
                    correctIndex = 2,
                    optionExplanations = listOf(
                        "Đúng ngữ pháp: cụm mở đầu chủ ngữ.",
                        "Đúng ngữ pháp: rút gọn mệnh đề quan hệ chủ động.",
                        "Sai: chủ ngữ là 'The number' nên phải sửa thành 'has risen'.",
                        "Đúng ngữ pháp: trạng ngữ thời gian phù hợp hiện tại hoàn thành."
                    ),
                    trapTag = "SUBJECT_VERB_AGREEMENT"
                ),
                QuestionSeedDto(
                    id = "sample_q_read_001",
                    type = QuestionType.VACT_READING,
                    phase = ExamPhase.VACT,
                    passageId = "sample_p_001",
                    difficulty = "STARTER",
                    prompt = "The word 'mitigate' in paragraph 1 is closest in meaning to:",
                    options = listOf("worsening", "reducing", "measuring", "ignoring"),
                    correctIndex = 1,
                    optionExplanations = listOf(
                        "Sai: mang nghĩa trái ngược (làm tệ hơn).",
                        "Đúng: mitigate = giảm nhẹ, tương đương reducing.",
                        "Sai: nghĩa là đo lường.",
                        "Sai: nghĩa là phớt lờ."
                    ),
                    trapTag = "VOCAB_IN_CONTEXT",
                    evidenceSentenceIdx = 1,
                    sourceLabel = "Đoạn 1 • Nghĩa từ trong bài"
                ),
                QuestionSeedDto(
                    id = "sample_q_ord_001",
                    type = QuestionType.THPT_ORDERING,
                    phase = ExamPhase.THPTQG,
                    difficulty = "STARTER",
                    prompt = "Mark the letter A, B, C, or D to indicate the best arrangement of utterances.",
                    segments = listOf(
                        "a. Hi Lan, have you read the climate notice?",
                        "b. Yes, the clean-up starts at 7 a.m. this Sunday.",
                        "c. Great, I will bring gloves and reusable bags."
                    ),
                    options = listOf("a-b-c", "b-a-c", "c-a-b", "a-c-b"),
                    correctIndex = 0,
                    optionExplanations = listOf(
                        "Đúng: a đặt câu hỏi, b trả lời trực tiếp, c chốt hành động.",
                        "Sai: b trả lời trước khi có câu hỏi mở đầu.",
                        "Sai: c phản hồi 'Great' khi chưa có thông tin giờ.",
                        "Sai: c chen vào trước lời giải thích b."
                    ),
                    trapTag = "DISCOURSE_COHESION"
                )
            ),
            mockExams = listOf(
                MockExamSeedDto(
                    id = "sample_mock_001",
                    title = "Đề mẫu LexiVACT",
                    phase = ExamPhase.VACT,
                    durationMinutes = 35,
                    questionIds = listOf("sample_q_err_001", "sample_q_read_001"),
                    description = "Đề mẫu minh họa cấu trúc LexiVactPackV1."
                )
            )
        )
        return json.encodeToString(sample)
    }

    private fun validatePack(pack: LexiVactPackV1): String? {
        if (pack.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            return "Phiên bản schema không được hỗ trợ: ${pack.schemaVersion} (chỉ hỗ trợ schemaVersion = 1)."
        }
        if (pack.packId.isBlank() || pack.title.isBlank()) {
            return "Thiếu packId hoặc title."
        }

        val vocabIds = mutableSetOf<String>()
        val vocabWordKeys = mutableSetOf<Pair<String, String>>()
        for (v in pack.vocab) {
            if (v.id.isBlank()) return "Có mục từ vựng bị trống id."
            if (!vocabIds.add(v.id)) return "Phát hiện trùng vocab.id: '${v.id}'."
            if (v.word.isBlank() || v.pos.isBlank() || v.ipa.isBlank() ||
                v.meaningVi.isBlank() || v.theme.isBlank() || v.cefrLevel.isBlank()
            ) {
                return "Từ vựng '${v.id}' thiếu trường bắt buộc (word, pos, ipa, meaningVi, theme hoặc cefrLevel)."
            }
            val wordKey = v.word.trim().lowercase() to v.pos.trim().lowercase()
            if (!vocabWordKeys.add(wordKey)) {
                return "Phát hiện trùng từ vựng '${v.word}' (${v.pos})."
            }
            if (!v.clozeSentence.contains(CLOZE_PLACEHOLDER)) {
                return "Từ vựng '${v.id}' có clozeSentence thiếu chỗ trống '$CLOZE_PLACEHOLDER'."
            }
            if (v.clozeAnswer.isBlank() || v.clozeAnswer.contains(CLOZE_PLACEHOLDER)) {
                return "Từ vựng '${v.id}' có clozeAnswer không hợp lệ."
            }
        }

        val moduleIds = mutableSetOf<String>()
        for (m in pack.grammarModules) {
            if (m.id.isBlank()) return "Có chuyên đề ngữ pháp bị trống id."
            if (!moduleIds.add(m.id)) return "Phát hiện trùng grammarModule.id: '${m.id}'."
            if (m.title.isBlank() || m.coreIdeaVi.isBlank()) {
                return "Chuyên đề '${m.id}' thiếu title hoặc coreIdeaVi."
            }
            if (m.orderIndex < 0) {
                return "Chuyên đề '${m.id}' có orderIndex âm (${m.orderIndex})."
            }
            if (m.formulaAndSignals.isEmpty() || m.formulaAndSignals.any { it.isBlank() }) {
                return "Chuyên đề '${m.id}' phải có danh sách formulaAndSignals không trống."
            }
            if (m.trapMatrix.isEmpty()) {
                return "Chuyên đề '${m.id}' phải có ít nhất 1 dòng ma trận bẫy."
            }
            for (row in m.trapMatrix) {
                if (row.signal.isBlank() || row.commonMistake.isBlank() || row.reason.isBlank() ||
                    row.rule.isBlank() || row.contrastExample.isBlank() || row.selfCheck.isBlank()
                ) {
                    return "Chuyên đề '${m.id}' có dòng ma trận bẫy thiếu cột bắt buộc."
                }
            }
        }

        val passagesById = mutableMapOf<String, ReadingPassageSeedDto>()
        for (p in pack.passages) {
            if (p.id.isBlank()) return "Có bài đọc bị trống id."
            if (passagesById.put(p.id, p) != null) return "Phát hiện trùng passage.id: '${p.id}'."
            if (p.title.isBlank() || p.cefrLevel.isBlank() || p.textType.isBlank()) {
                return "Bài đọc '${p.id}' thiếu title, cefrLevel hoặc textType."
            }
            if (p.paragraphs.isEmpty() || p.paragraphs.any { it.isBlank() }) {
                return "Bài đọc '${p.id}' phải có ít nhất 1 đoạn văn không trống."
            }
            if (p.sentences.any { it.isBlank() }) {
                return "Bài đọc '${p.id}' có câu trống trong danh sách sentences."
            }
            if (p.wordCount < 0) {
                return "Bài đọc '${p.id}' có wordCount âm (${p.wordCount})."
            }
        }

        val questionIds = mutableSetOf<String>()
        for (q in pack.questions) {
            if (q.id.isBlank()) return "Có câu hỏi bị trống id."
            if (!questionIds.add(q.id)) return "Phát hiện trùng question.id: '${q.id}'."
            if (q.prompt.isBlank()) return "Câu hỏi '${q.id}' thiếu nội dung prompt."
            if (q.trapTag.isBlank()) return "Câu hỏi '${q.id}' thiếu trapTag."
            if (q.options.size != 4) {
                return "Câu hỏi '${q.id}' phải có đúng 4 phương án (hiện có ${q.options.size})."
            }
            if (q.options.any { it.isBlank() }) {
                return "Câu hỏi '${q.id}' có phương án trống."
            }
            if (q.correctIndex !in 0..3) {
                return "Câu hỏi '${q.id}' có correctIndex = ${q.correctIndex} nằm ngoài phạm vi 0..3."
            }
            if (q.optionExplanations.size != 4) {
                return "Câu hỏi '${q.id}' phải có đúng 4 giải thích phương án (hiện có ${q.optionExplanations.size})."
            }
            if (q.optionExplanations.any { it.isBlank() }) {
                return "Câu hỏi '${q.id}' có giải thích phương án trống."
            }
            if (q.type == QuestionType.THPT_ORDERING) {
                if (q.segments.size < 3 || q.segments.any { it.isBlank() }) {
                    return "Câu hỏi '${q.id}' dạng THPT_ORDERING phải có ít nhất 3 đoạn segments không trống."
                }
            } else if (q.segments.any { it.isBlank() }) {
                return "Câu hỏi '${q.id}' có phần tử segments trống."
            }
            if (q.type == QuestionType.VACT_ERROR_ID && q.segments.isNotEmpty() && q.segments.size != 4) {
                return "Câu hỏi '${q.id}' dạng VACT_ERROR_ID nếu khai báo segments phải có đúng 4 cụm."
            }

            val requiresPassage = q.type == QuestionType.VACT_READING || q.type == QuestionType.THPT_READING
            if (requiresPassage && (q.passageId == null || q.passageId.isBlank())) {
                return "Câu hỏi '${q.id}' dạng ${q.type.name} bắt buộc phải có passageId hợp lệ."
            }

            if (q.passageId != null) {
                if (q.passageId.isBlank()) {
                    return "Câu hỏi '${q.id}' có passageId trống."
                }
                val passage = passagesById[q.passageId]
                    ?: return "Câu hỏi '${q.id}' tham chiếu passageId '${q.passageId}' không tồn tại trong gói."
                if (q.evidenceSentenceIdx != null) {
                    val sentenceCount = passage.resolvedSentences().size
                    if (q.evidenceSentenceIdx !in 0 until sentenceCount) {
                        return "Câu hỏi '${q.id}' có evidenceSentenceIdx = ${q.evidenceSentenceIdx} nằm ngoài phạm vi 0..${sentenceCount - 1} của bài đọc '${q.passageId}' ($sentenceCount câu)."
                    }
                }
            } else if (q.evidenceSentenceIdx != null) {
                return "Câu hỏi '${q.id}' có evidenceSentenceIdx = ${q.evidenceSentenceIdx} nhưng thiếu passageId."
            }
        }

        val mockIds = mutableSetOf<String>()
        for (mock in pack.mockExams) {
            if (mock.id.isBlank()) return "Có đề thi thử bị trống id."
            if (!mockIds.add(mock.id)) return "Phát hiện trùng mockExam.id: '${mock.id}'."
            if (mock.title.isBlank()) return "Đề thi '${mock.id}' thiếu title."
            if (mock.durationMinutes <= 0) {
                return "Đề thi '${mock.id}' có durationMinutes không hợp lệ (${mock.durationMinutes})."
            }
            if (mock.questionIds.isEmpty()) {
                return "Đề thi '${mock.id}' chưa có câu hỏi nào."
            }
            val seenInMock = mutableSetOf<String>()
            for (qId in mock.questionIds) {
                if (qId.isBlank()) return "Đề thi '${mock.id}' có questionId trống."
                if (!seenInMock.add(qId)) {
                    return "Đề thi '${mock.id}' bị trùng questionId '$qId'."
                }
                if (qId !in questionIds) {
                    return "Đề thi '${mock.id}' tham chiếu questionId '$qId' không tồn tại trong gói."
                }
            }
        }

        return null
    }

    private fun validateGlossary(glossary: GlossaryPackV1): String? {
        if (glossary.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            return "Phiên bản schema từ điển không được hỗ trợ: ${glossary.schemaVersion} (chỉ hỗ trợ schemaVersion = 1)."
        }
        if (glossary.license.isBlank() || glossary.attribution.isBlank()) {
            return "Từ điển thiếu thông tin license hoặc attribution."
        }
        if (glossary.entries.isEmpty()) {
            return "Từ điển không có mục từ nào."
        }
        val seenKeys = mutableSetOf<Pair<String, String>>()
        glossary.entries.forEachIndexed { idx, entry ->
            if (entry.lemma.isBlank() || entry.pos.isBlank() ||
                entry.ipa.isBlank() || entry.meaningVi.isBlank()
            ) {
                return "Mục từ glossary #${idx + 1} thiếu lemma, pos, ipa hoặc meaningVi."
            }
            val key = entry.lemma.trim().lowercase() to entry.pos.trim().lowercase()
            if (!seenKeys.add(key)) {
                return "Phát hiện trùng mục từ glossary: '${entry.lemma}' (${entry.pos})."
            }
        }
        return null
    }
}
