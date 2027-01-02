package com.lexivact.app

import android.app.Application
import android.content.Context
import com.lexivact.app.data.local.BackupManager
import com.lexivact.app.data.local.LexiVactDatabase
import com.lexivact.app.data.local.SecureKeyStore
import com.lexivact.app.data.local.SeedLoader
import com.lexivact.app.data.local.SeedSyncResult
import com.lexivact.app.data.remote.GeminiTutorClient
import com.lexivact.app.data.repository.StudyRepository
import com.lexivact.app.service.OfflineTtsManager
import com.lexivact.app.service.PomodoroSessionController
import com.lexivact.app.widget.LexiVactWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

/**
 * Lightweight manual dependency container (no Hilt) keeping on-device ARM64 builds fast.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    @Volatile
    private var ttsInitialized = false

    val database: LexiVactDatabase by lazy {
        LexiVactDatabase.create(appContext)
    }

    val seedLoader: SeedLoader by lazy {
        SeedLoader(database)
    }

    val backupManager: BackupManager by lazy {
        BackupManager()
    }

    val secureKeyStore: SecureKeyStore by lazy {
        SecureKeyStore(appContext)
    }

    val ttsManager: OfflineTtsManager by lazy {
        ttsInitialized = true
        OfflineTtsManager(appContext)
    }

    val geminiTutorClient: GeminiTutorClient by lazy {
        GeminiTutorClient(
            modelNameProvider = { secureKeyStore.loadGeminiModel() },
            apiModeProvider = { secureKeyStore.loadGeminiApiMode() }
        )
    }

    val pomodoroController: PomodoroSessionController by lazy {
        PomodoroSessionController()
    }

    val studyRepository: StudyRepository by lazy {
        StudyRepository(
            db = database,
            backupManager = backupManager,
            onProgressMutated = { LexiVactWidgetUpdater.requestUpdate(appContext) }
        )
    }

    /**
     * Synchronizes bundled offline curriculum packs from `assets/seed/` if present.
     * Gracefully returns `null` when `assets/seed/manifest.json` has not been bundled yet.
     */
    suspend fun syncBundledSeedsIfNeeded(): SeedSyncResult? = withContext(Dispatchers.IO) {
        val seedEntries = try {
            appContext.assets.list(SEED_ASSET_DIR)
        } catch (_: Exception) {
            return@withContext null
        }
        if (seedEntries == null || MANIFEST_FILE_NAME !in seedEntries) {
            return@withContext null
        }

        val manifestJson = try {
            readSeedAsset(MANIFEST_FILE_NAME)
        } catch (_: FileNotFoundException) {
            return@withContext null
        }

        seedLoader.syncIfNeeded(
            manifestJson = manifestJson,
            assetReader = ::readSeedAsset
        )
    }

    fun release() {
        if (ttsInitialized) {
            ttsManager.shutdown()
        }
    }

    private fun readSeedAsset(fileName: String): String {
        return appContext.assets.open("$SEED_ASSET_DIR/$fileName")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
    }

    private companion object {
        const val SEED_ASSET_DIR = "seed"
        const val MANIFEST_FILE_NAME = "manifest.json"
    }
}

class LexiVactApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTerminate() {
        if (::container.isInitialized) {
            container.release()
        }
        super.onTerminate()
    }
}
