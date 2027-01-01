package com.lexivact.app

import com.lexivact.app.data.local.DailyStudyLogEntity
import com.lexivact.app.data.local.ErrorLogEntity
import com.lexivact.app.data.local.GrammarModuleEntity
import com.lexivact.app.data.local.MockAttemptEntity
import com.lexivact.app.data.local.MockExamEntity
import com.lexivact.app.data.local.OfflineGlossaryEntity
import com.lexivact.app.data.local.QuestionEntity
import com.lexivact.app.data.local.ReadingPassageEntity
import com.lexivact.app.data.local.SeedLoader
import com.lexivact.app.data.local.SeedPersistencePort
import com.lexivact.app.data.local.UserProfileEntity
import com.lexivact.app.data.local.VocabItemEntity
import com.lexivact.app.data.local.VocabSrsStateEntity
import com.lexivact.app.domain.model.PackValidator
import com.lexivact.app.domain.model.SeedManifestDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * Verifies real bundled assets in `app/src/main/assets/seed/` directly through
 * Kotlin's [PackValidator] and [SeedLoader] to guarantee 100% JVM deserialization
 * parity with `tools/validate_seed.py`.
 */
class SeedAssetsIntegrityTest {

    private fun resolveSeedDir(): File {
        val candidates = listOf(
            File("src/main/assets/seed"),
            File("app/src/main/assets/seed")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate seed assets directory (checked: ${candidates.joinToString()})")
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(file.readBytes())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun readManifest(seedDir: File): Pair<String, SeedManifestDto> {
        val manifestFile = File(seedDir, "manifest.json")
        assertTrue("Missing manifest.json at ${manifestFile.path}", manifestFile.isFile)
        val raw = manifestFile.readText(Charsets.UTF_8)
        val manifest = PackValidator.json.decodeFromString<SeedManifestDto>(raw)
        return raw to manifest
    }

    @Test
    fun everyManifestPackMatchesSha256AndValidatesWithPackValidator() {
        val seedDir = resolveSeedDir()
        val (_, manifest) = readManifest(seedDir)

        assertEquals(PackValidator.SUPPORTED_SCHEMA_VERSION, manifest.schemaVersion)
        assertTrue("seedVersion must be > 0", manifest.seedVersion > 0)
        assertTrue("manifest.packs must not be empty", manifest.packs.isNotEmpty())

        for (ref in manifest.packs) {
            val packFile = File(seedDir, ref.fileName)
            assertTrue("Missing pack file ${ref.fileName}", packFile.isFile)
            assertTrue(
                "Pack ${ref.packId} is missing sha256 in manifest.json",
                ref.sha256.isNotBlank()
            )
            val actualHash = sha256Hex(packFile)
            assertEquals(
                "SHA-256 mismatch for ${ref.fileName}",
                ref.sha256.lowercase(),
                actualHash
            )

            val rawPack = packFile.readText(Charsets.UTF_8)
            val parsed = PackValidator.parseAndValidate(rawPack)
            assertTrue(
                "Pack ${ref.fileName} failed Kotlin validation: ${parsed.exceptionOrNull()?.message}",
                parsed.isSuccess
            )
            val pack = parsed.getOrThrow()
            assertEquals(
                "packId mismatch between manifest and ${ref.fileName}",
                ref.packId,
                pack.packId
            )
        }
    }

    @Test
    fun offlineGlossaryValidatesAndMeetsMinimumSize() {
        val seedDir = resolveSeedDir()
        val (_, manifest) = readManifest(seedDir)

        val glossaryFile = File(seedDir, manifest.glossaryFile)
        assertTrue("Missing glossary file ${manifest.glossaryFile}", glossaryFile.isFile)

        val parsed = PackValidator.parseAndValidateGlossary(glossaryFile.readText(Charsets.UTF_8))
        assertTrue(
            "Glossary failed Kotlin validation: ${parsed.exceptionOrNull()?.message}",
            parsed.isSuccess
        )
        val glossary = parsed.getOrThrow()
        assertTrue(
            "Expected >= 2500 glossary entries, got ${glossary.entries.size}",
            glossary.entries.size >= 2500
        )
        assertTrue("Glossary license must not be blank", glossary.license.isNotBlank())
        assertTrue("Glossary attribution must not be blank", glossary.attribution.isNotBlank())
    }

    @Test
    fun seedLoaderSyncsAllRealAssetsWithExpectedCountsAndIsIdempotent() = runTest {
        val seedDir = resolveSeedDir()
        val (manifestJson, manifest) = readManifest(seedDir)
        val store = InMemorySeedPersistencePort()
        val loader = SeedLoader(store)

        val result = loader.syncIfNeeded(manifestJson) { fileName ->
            val assetFile = File(seedDir, fileName)
            assertTrue("SeedLoader requested missing file $fileName", assetFile.isFile)
            assetFile.readText(Charsets.UTF_8)
        }

        assertFalse("Initial sync must not skip", result.skipped)
        assertEquals(manifest.seedVersion, result.appliedVersion)
        assertEquals(manifest.seedVersion, result.targetVersion)
        assertEquals(0, result.preservedNonSeedCount)
        assertEquals(1, store.transactionCount)

        assertTrue("Expected vocab >= 1500, got ${result.vocabUpserted}", result.vocabUpserted >= 1500)
        assertEquals("Expected exactly 16 grammar modules", 16, result.grammarUpserted)
        assertTrue("Expected passages >= 60, got ${result.passagesUpserted}", result.passagesUpserted >= 60)
        assertTrue("Expected questions >= 900, got ${result.questionsUpserted}", result.questionsUpserted >= 900)
        assertEquals("Expected exactly 10 mock exams", 10, result.mockExamsUpserted)
        assertTrue("Expected glossary >= 2500, got ${result.glossaryUpserted}", result.glossaryUpserted >= 2500)

        assertEquals(result.vocabUpserted, store.vocabItems.size)
        assertEquals(result.grammarUpserted, store.grammarModules.size)
        assertEquals(result.passagesUpserted, store.passages.size)
        assertEquals(result.questionsUpserted, store.questions.size)
        assertEquals(result.mockExamsUpserted, store.mockExams.size)
        assertEquals(result.glossaryUpserted, store.glossary.size)

        val profile = store.userProfile
        assertNotNull(profile)
        assertEquals(manifest.seedVersion, profile?.appliedSeedVersion)
        assertTrue(profile?.glossaryLicense?.isNotBlank() == true)
        assertTrue(profile?.glossaryAttribution?.isNotBlank() == true)

        var readsOnSecondSync = 0
        val secondResult = loader.syncIfNeeded(manifestJson) {
            readsOnSecondSync++
            error("Second sync at same seedVersion must not read assets")
        }
        assertTrue("Second sync must skip", secondResult.skipped)
        assertEquals(0, readsOnSecondSync)
        assertEquals(1, store.transactionCount)
    }

    private class InMemorySeedPersistencePort : SeedPersistencePort {
        var userProfile: UserProfileEntity? = null
        val vocabItems = linkedMapOf<String, VocabItemEntity>()
        val srsStates = linkedMapOf<String, VocabSrsStateEntity>()
        val grammarModules = linkedMapOf<String, GrammarModuleEntity>()
        val passages = linkedMapOf<String, ReadingPassageEntity>()
        val questions = linkedMapOf<String, QuestionEntity>()
        val errorLogs = linkedMapOf<String, ErrorLogEntity>()
        val mockExams = linkedMapOf<String, MockExamEntity>()
        val mockAttempts = linkedMapOf<String, MockAttemptEntity>()
        val dailyStudyLogs = linkedMapOf<Long, DailyStudyLogEntity>()
        val glossary = linkedMapOf<Pair<String, String>, OfflineGlossaryEntity>()
        var transactionCount = 0

        override suspend fun getAppliedSeedVersion(): Int =
            userProfile?.appliedSeedVersion ?: 0

        override suspend fun <T> runInTransaction(block: suspend () -> T): T {
            transactionCount++
            return block()
        }

        override suspend fun getVocabSources(): Map<String, String> =
            vocabItems.mapValues { it.value.source }

        override suspend fun getVocabCreatedAt(ids: Set<String>): Map<String, Long> =
            vocabItems.filterKeys { it in ids }.mapValues { it.value.createdAtEpochMs }

        override suspend fun upsertVocab(items: List<VocabItemEntity>) {
            items.forEach { vocabItems[it.id] = it }
        }

        override suspend fun getGrammarModules(): Map<String, GrammarModuleEntity> =
            grammarModules.toMap()

        override suspend fun upsertGrammarModules(modules: List<GrammarModuleEntity>) {
            modules.forEach { grammarModules[it.id] = it }
        }

        override suspend fun getReadingPassages(): Map<String, ReadingPassageEntity> =
            passages.toMap()

        override suspend fun upsertReadingPassages(passages: List<ReadingPassageEntity>) {
            passages.forEach { this.passages[it.id] = it }
        }

        override suspend fun getQuestionSources(): Map<String, String> =
            questions.mapValues { it.value.source }

        override suspend fun upsertQuestions(questions: List<QuestionEntity>) {
            questions.forEach { this.questions[it.id] = it }
        }

        override suspend fun getMockExamSources(): Map<String, String> =
            mockExams.mapValues { it.value.source }

        override suspend fun upsertMockExams(exams: List<MockExamEntity>) {
            exams.forEach { mockExams[it.id] = it }
        }

        override suspend fun upsertGlossary(entries: List<OfflineGlossaryEntity>) {
            entries.forEach { glossary[it.lemma to it.pos] = it }
        }

        override suspend fun updateSeedMetadata(
            seedVersion: Int,
            glossaryLicense: String,
            glossaryAttribution: String,
            updatedAtEpochMs: Long
        ) {
            val existing = userProfile
            userProfile = existing?.copy(
                appliedSeedVersion = seedVersion,
                glossaryLicense = glossaryLicense,
                glossaryAttribution = glossaryAttribution,
                updatedAtEpochMs = updatedAtEpochMs
            ) ?: UserProfileEntity(
                id = 1,
                appliedSeedVersion = seedVersion,
                glossaryLicense = glossaryLicense,
                glossaryAttribution = glossaryAttribution,
                updatedAtEpochMs = updatedAtEpochMs
            )
        }
    }
}
