package com.lexivact.app.data.local

import androidx.room.withTransaction
import com.lexivact.app.domain.diagnostic.MasteryTier
import com.lexivact.app.domain.model.GlossaryPackV1
import com.lexivact.app.domain.model.LexiVactPackV1
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.SeedManifestDto
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString

data class SeedSyncResult(
    val skipped: Boolean,
    val appliedVersion: Int,
    val targetVersion: Int,
    val vocabUpserted: Int = 0,
    val grammarUpserted: Int = 0,
    val passagesUpserted: Int = 0,
    val questionsUpserted: Int = 0,
    val mockExamsUpserted: Int = 0,
    val glossaryUpserted: Int = 0,
    val preservedNonSeedCount: Int = 0
)

/**
 * Persistence boundary allowing [SeedLoader] to run atomically against Room
 * in production and against an in-memory fake in JVM unit tests.
 */
interface SeedPersistencePort {
    suspend fun getAppliedSeedVersion(): Int
    suspend fun <T> runInTransaction(block: suspend () -> T): T

    suspend fun getVocabSources(): Map<String, String>
    suspend fun getVocabCreatedAt(ids: Set<String>): Map<String, Long>
    suspend fun upsertVocab(items: List<VocabItemEntity>)

    suspend fun getGrammarModules(): Map<String, GrammarModuleEntity>
    suspend fun upsertGrammarModules(modules: List<GrammarModuleEntity>)

    suspend fun getReadingPassages(): Map<String, ReadingPassageEntity>
    suspend fun upsertReadingPassages(passages: List<ReadingPassageEntity>)

    suspend fun getQuestionSources(): Map<String, String>
    suspend fun upsertQuestions(questions: List<QuestionEntity>)

    suspend fun getMockExamSources(): Map<String, String>
    suspend fun upsertMockExams(exams: List<MockExamEntity>)

    suspend fun upsertGlossary(entries: List<OfflineGlossaryEntity>)

    suspend fun updateSeedMetadata(
        seedVersion: Int,
        glossaryLicense: String,
        glossaryAttribution: String,
        updatedAtEpochMs: Long
    )
}

class RoomSeedPersistenceAdapter(
    private val db: LexiVactDatabase
) : SeedPersistencePort {

    override suspend fun getAppliedSeedVersion(): Int =
        db.userProfileDao().getProfile()?.appliedSeedVersion ?: 0

    override suspend fun <T> runInTransaction(block: suspend () -> T): T =
        db.withTransaction { block() }

    override suspend fun getVocabSources(): Map<String, String> =
        db.vocabDao().getAllIdSources().associate { it.id to it.source }

    override suspend fun getVocabCreatedAt(ids: Set<String>): Map<String, Long> {
        if (ids.isEmpty()) return emptyMap()
        return db.vocabDao().getAllCreatedAt()
            .asSequence()
            .filter { it.id in ids }
            .associate { it.id to it.createdAtEpochMs }
    }

    override suspend fun upsertVocab(items: List<VocabItemEntity>) {
        if (items.isNotEmpty()) db.vocabDao().upsertAll(items)
    }

    override suspend fun getGrammarModules(): Map<String, GrammarModuleEntity> =
        db.grammarModuleDao().getAll().associateBy { it.id }

    override suspend fun upsertGrammarModules(modules: List<GrammarModuleEntity>) {
        if (modules.isNotEmpty()) db.grammarModuleDao().upsertAll(modules)
    }

    override suspend fun getReadingPassages(): Map<String, ReadingPassageEntity> =
        db.readingPassageDao().getAll().associateBy { it.id }

    override suspend fun upsertReadingPassages(passages: List<ReadingPassageEntity>) {
        if (passages.isNotEmpty()) db.readingPassageDao().upsertAll(passages)
    }

    override suspend fun getQuestionSources(): Map<String, String> =
        db.questionDao().getAllIdSources().associate { it.id to it.source }

    override suspend fun upsertQuestions(questions: List<QuestionEntity>) {
        if (questions.isNotEmpty()) db.questionDao().upsertAll(questions)
    }

    override suspend fun getMockExamSources(): Map<String, String> =
        db.mockExamDao().getAllIdSources().associate { it.id to it.source }

    override suspend fun upsertMockExams(exams: List<MockExamEntity>) {
        if (exams.isNotEmpty()) db.mockExamDao().upsertAll(exams)
    }

    override suspend fun upsertGlossary(entries: List<OfflineGlossaryEntity>) {
        if (entries.isNotEmpty()) db.glossaryDao().upsertAll(entries)
    }

    override suspend fun updateSeedMetadata(
        seedVersion: Int,
        glossaryLicense: String,
        glossaryAttribution: String,
        updatedAtEpochMs: Long
    ) {
        val updatedRows = db.userProfileDao().updateSeedMetadata(
            version = seedVersion,
            license = glossaryLicense,
            attribution = glossaryAttribution,
            updatedAtEpochMs = updatedAtEpochMs
        )
        if (updatedRows == 0) {
            db.userProfileDao().upsert(
                UserProfileEntity(
                    id = 1,
                    appliedSeedVersion = seedVersion,
                    glossaryLicense = glossaryLicense,
                    glossaryAttribution = glossaryAttribution,
                    updatedAtEpochMs = updatedAtEpochMs
                )
            )
        }
    }
}

/**
 * Versioned seed synchronizer that validates all assets before entering a
 * single transaction and strictly preserves user progress and non-SEED rows.
 */
class SeedLoader(
    private val store: SeedPersistencePort,
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() }
) {
    constructor(db: LexiVactDatabase) : this(RoomSeedPersistenceAdapter(db))

    suspend fun syncIfNeeded(
        manifestJson: String,
        assetReader: (String) -> String
    ): SeedSyncResult {
        val manifest = parseAndValidateManifest(manifestJson)
        val currentVersion = store.getAppliedSeedVersion()
        if (currentVersion >= manifest.seedVersion) {
            return SeedSyncResult(
                skipped = true,
                appliedVersion = currentVersion,
                targetVersion = manifest.seedVersion
            )
        }

        // Validate every pack and the offline glossary BEFORE starting the transaction
        // so any malformed asset fails atomically without mutating Room.
        val validatedPacks = manifest.packs.map { ref ->
            val rawPack = assetReader(ref.fileName)
            PackValidator.parseAndValidate(rawPack).getOrElse { error ->
                throw IllegalArgumentException(
                    "Gói học liệu '${ref.fileName}' không hợp lệ: ${error.message}",
                    error
                )
            }
        }
        checkNoCrossPackDuplicateIds(validatedPacks)

        val rawGlossary = assetReader(manifest.glossaryFile)
        val validatedGlossary: GlossaryPackV1 = PackValidator.parseAndValidateGlossary(rawGlossary)
            .getOrElse { error ->
                throw IllegalArgumentException(
                    "Từ điển offline '${manifest.glossaryFile}' không hợp lệ: ${error.message}",
                    error
                )
            }

        val now = clockEpochMs()
        val json = PackValidator.json

        return store.runInTransaction {
            val latestVersion = store.getAppliedSeedVersion()
            if (latestVersion >= manifest.seedVersion) {
                return@runInTransaction SeedSyncResult(
                    skipped = true,
                    appliedVersion = latestVersion,
                    targetVersion = manifest.seedVersion
                )
            }

            var preservedNonSeedCount = 0

            // 1. Vocab items (only upsert SEED or new rows; never touch CUSTOM/READING/AI)
            val existingVocabSources = store.getVocabSources()
            val allSeedVocab = validatedPacks.flatMap { it.vocab }
            val existingSeedVocabIds = allSeedVocab
                .asSequence()
                .map { it.id }
                .filter { existingVocabSources[it] == ContentSources.SEED }
                .toSet()
            val existingCreatedAt = store.getVocabCreatedAt(existingSeedVocabIds)

            val vocabToUpsert = mutableListOf<VocabItemEntity>()
            for (dto in allSeedVocab) {
                val existingSource = existingVocabSources[dto.id]
                if (existingSource != null && existingSource != ContentSources.SEED) {
                    preservedNonSeedCount++
                    continue
                }
                vocabToUpsert += VocabItemEntity(
                    id = dto.id,
                    word = dto.word.trim(),
                    pos = dto.pos.trim(),
                    ipa = dto.ipa.trim(),
                    meaningVi = dto.meaningVi.trim(),
                    theme = dto.theme.trim(),
                    cefrLevel = dto.cefrLevel.trim(),
                    wordFamilyJson = json.encodeToString(dto.wordFamily),
                    collocationsJson = json.encodeToString(dto.collocations),
                    synonymsJson = json.encodeToString(dto.synonyms),
                    antonymsJson = json.encodeToString(dto.antonyms),
                    clozeSentence = dto.clozeSentence,
                    clozeAnswer = dto.clozeAnswer.trim(),
                    exampleVi = dto.exampleVi,
                    spellingTrapNote = dto.spellingTrapNote,
                    source = ContentSources.SEED,
                    createdAtEpochMs = existingCreatedAt[dto.id] ?: now
                )
            }
            store.upsertVocab(vocabToUpsert)

            // 2. Grammar modules (preserve masteryTier/practice counts/mastered on existing SEED rows)
            val existingGrammar = store.getGrammarModules()
            val grammarToUpsert = mutableListOf<GrammarModuleEntity>()
            for (dto in validatedPacks.flatMap { it.grammarModules }) {
                val existing = existingGrammar[dto.id]
                if (existing != null && existing.source != ContentSources.SEED) {
                    preservedNonSeedCount++
                    continue
                }
                grammarToUpsert += GrammarModuleEntity(
                    id = dto.id,
                    orderIndex = dto.orderIndex,
                    title = dto.title,
                    coreIdeaVi = dto.coreIdeaVi,
                    formulaAndSignalsJson = json.encodeToString(dto.formulaAndSignals),
                    trapMatrixJson = json.encodeToString(dto.trapMatrix),
                    starterQuestionCount = dto.starterQuestionCount,
                    advancedQuestionCount = dto.advancedQuestionCount,
                    phase = dto.phase.name,
                    masteryTier = existing?.masteryTier ?: MasteryTier.RUSTY.name,
                    practiceCorrect = existing?.practiceCorrect ?: 0,
                    practiceTotal = existing?.practiceTotal ?: 0,
                    mastered = existing?.mastered ?: false,
                    source = ContentSources.SEED
                )
            }
            store.upsertGrammarModules(grammarToUpsert)

            // 3. Reading passages (preserve completed/lastReadEpochDay on existing SEED rows)
            val existingPassages = store.getReadingPassages()
            val passagesToUpsert = mutableListOf<ReadingPassageEntity>()
            for (dto in validatedPacks.flatMap { it.passages }) {
                val existing = existingPassages[dto.id]
                if (existing != null && existing.source != ContentSources.SEED) {
                    preservedNonSeedCount++
                    continue
                }
                passagesToUpsert += ReadingPassageEntity(
                    id = dto.id,
                    title = dto.title,
                    phase = dto.phase.name,
                    cefrLevel = dto.cefrLevel,
                    textType = dto.textType,
                    paragraphsJson = json.encodeToString(dto.paragraphs),
                    sentencesJson = json.encodeToString(dto.resolvedSentences()),
                    wordCount = dto.wordCount,
                    completed = existing?.completed ?: false,
                    lastReadEpochDay = existing?.lastReadEpochDay,
                    source = ContentSources.SEED
                )
            }
            store.upsertReadingPassages(passagesToUpsert)

            // 4. Questions (skip non-SEED collisions)
            val existingQuestionSources = store.getQuestionSources()
            val questionsToUpsert = mutableListOf<QuestionEntity>()
            for (dto in validatedPacks.flatMap { it.questions }) {
                val existingSource = existingQuestionSources[dto.id]
                if (existingSource != null && existingSource != ContentSources.SEED) {
                    preservedNonSeedCount++
                    continue
                }
                questionsToUpsert += QuestionEntity(
                    id = dto.id,
                    type = dto.type.name,
                    phase = dto.phase.name,
                    moduleId = dto.moduleId,
                    passageId = dto.passageId,
                    difficulty = dto.difficulty,
                    prompt = dto.prompt,
                    segmentsJson = json.encodeToString(dto.segments),
                    optionsJson = json.encodeToString(dto.options),
                    correctIndex = dto.correctIndex,
                    optionExplanationsJson = json.encodeToString(dto.optionExplanations),
                    trapTag = dto.trapTag,
                    evidenceSentenceIdx = dto.evidenceSentenceIdx,
                    sourceLabel = dto.sourceLabel,
                    source = ContentSources.SEED
                )
            }
            store.upsertQuestions(questionsToUpsert)

            // 5. Mock exams (skip non-SEED collisions)
            val existingMockSources = store.getMockExamSources()
            val mocksToUpsert = mutableListOf<MockExamEntity>()
            for (dto in validatedPacks.flatMap { it.mockExams }) {
                val existingSource = existingMockSources[dto.id]
                if (existingSource != null && existingSource != ContentSources.SEED) {
                    preservedNonSeedCount++
                    continue
                }
                mocksToUpsert += MockExamEntity(
                    id = dto.id,
                    title = dto.title,
                    phase = dto.phase.name,
                    durationMinutes = dto.durationMinutes,
                    questionIdsJson = json.encodeToString(dto.questionIds),
                    description = dto.description,
                    source = ContentSources.SEED
                )
            }
            store.upsertMockExams(mocksToUpsert)

            // 6. Offline glossary (normalized lowercase lemma + pos keys)
            val glossaryToUpsert = validatedGlossary.entries.map { entry ->
                OfflineGlossaryEntity(
                    lemma = entry.lemma.trim().lowercase(),
                    pos = entry.pos.trim().lowercase(),
                    ipa = entry.ipa.trim(),
                    meaningVi = entry.meaningVi.trim(),
                    cefrLevel = entry.cefrLevel.trim()
                )
            }
            store.upsertGlossary(glossaryToUpsert)

            // 7. Update only seed metadata columns on user_profile
            store.updateSeedMetadata(
                seedVersion = manifest.seedVersion,
                glossaryLicense = validatedGlossary.license,
                glossaryAttribution = validatedGlossary.attribution,
                updatedAtEpochMs = now
            )

            SeedSyncResult(
                skipped = false,
                appliedVersion = manifest.seedVersion,
                targetVersion = manifest.seedVersion,
                vocabUpserted = vocabToUpsert.size,
                grammarUpserted = grammarToUpsert.size,
                passagesUpserted = passagesToUpsert.size,
                questionsUpserted = questionsToUpsert.size,
                mockExamsUpserted = mocksToUpsert.size,
                glossaryUpserted = glossaryToUpsert.size,
                preservedNonSeedCount = preservedNonSeedCount
            )
        }
    }

    private fun parseAndValidateManifest(manifestJson: String): SeedManifestDto {
        val cleaned = PackValidator.stripMarkdownFences(manifestJson)
        if (cleaned.isBlank()) {
            throw IllegalArgumentException("Nội dung manifest.json trống.")
        }
        val manifest = try {
            PackValidator.json.decodeFromString<SeedManifestDto>(cleaned)
        } catch (e: SerializationException) {
            throw IllegalArgumentException("manifest.json không hợp lệ: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("manifest.json không hợp lệ: ${e.message}", e)
        }

        if (manifest.schemaVersion != PackValidator.SUPPORTED_SCHEMA_VERSION) {
            throw IllegalArgumentException(
                "Phiên bản schema manifest không được hỗ trợ: ${manifest.schemaVersion}."
            )
        }
        if (manifest.seedVersion <= 0) {
            throw IllegalArgumentException("seedVersion phải lớn hơn 0 (hiện là ${manifest.seedVersion}).")
        }
        if (manifest.glossaryFile.isBlank()) {
            throw IllegalArgumentException("manifest.json thiếu glossaryFile.")
        }
        val packIds = mutableSetOf<String>()
        for (ref in manifest.packs) {
            if (ref.packId.isBlank() || ref.fileName.isBlank()) {
                throw IllegalArgumentException("manifest.json có gói học liệu thiếu packId hoặc fileName.")
            }
            if (!packIds.add(ref.packId)) {
                throw IllegalArgumentException("manifest.json bị trùng packId: '${ref.packId}'.")
            }
        }
        return manifest
    }

    private fun checkNoCrossPackDuplicateIds(packs: List<LexiVactPackV1>) {
        val vocabIds = mutableSetOf<String>()
        val grammarIds = mutableSetOf<String>()
        val passageIds = mutableSetOf<String>()
        val questionIds = mutableSetOf<String>()
        val mockIds = mutableSetOf<String>()

        for (pack in packs) {
            for (v in pack.vocab) {
                if (!vocabIds.add(v.id)) {
                    throw IllegalArgumentException("Trùng vocab.id '${v.id}' giữa các gói học liệu.")
                }
            }
            for (g in pack.grammarModules) {
                if (!grammarIds.add(g.id)) {
                    throw IllegalArgumentException("Trùng grammarModule.id '${g.id}' giữa các gói học liệu.")
                }
            }
            for (p in pack.passages) {
                if (!passageIds.add(p.id)) {
                    throw IllegalArgumentException("Trùng passage.id '${p.id}' giữa các gói học liệu.")
                }
            }
            for (q in pack.questions) {
                if (!questionIds.add(q.id)) {
                    throw IllegalArgumentException("Trùng question.id '${q.id}' giữa các gói học liệu.")
                }
            }
            for (m in pack.mockExams) {
                if (!mockIds.add(m.id)) {
                    throw IllegalArgumentException("Trùng mockExam.id '${m.id}' giữa các gói học liệu.")
                }
            }
        }
    }
}
