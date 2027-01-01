package com.lexivact.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserProfileEntity::class,
        VocabItemEntity::class,
        VocabSrsStateEntity::class,
        OfflineGlossaryEntity::class,
        GrammarModuleEntity::class,
        ReadingPassageEntity::class,
        QuestionEntity::class,
        ErrorLogEntity::class,
        MockExamEntity::class,
        MockAttemptEntity::class,
        DailyStudyLogEntity::class,
        DiagnosticSnapshotEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class LexiVactDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun vocabDao(): VocabDao
    abstract fun vocabSrsDao(): VocabSrsDao
    abstract fun glossaryDao(): GlossaryDao
    abstract fun grammarModuleDao(): GrammarModuleDao
    abstract fun readingPassageDao(): ReadingPassageDao
    abstract fun questionDao(): QuestionDao
    abstract fun errorLogDao(): ErrorLogDao
    abstract fun mockExamDao(): MockExamDao
    abstract fun mockAttemptDao(): MockAttemptDao
    abstract fun dailyStudyLogDao(): DailyStudyLogDao
    abstract fun diagnosticSnapshotDao(): DiagnosticSnapshotDao

    companion object {
        const val DATABASE_NAME = "lexivact.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `diagnostic_snapshots` (
                        `id` TEXT NOT NULL,
                        `takenAtEpochMs` INTEGER NOT NULL,
                        `epochDay` INTEGER NOT NULL,
                        `estimatedBaselineOutOf30` INTEGER NOT NULL,
                        `vocabStartBand` TEXT NOT NULL,
                        `readingStartTier` TEXT NOT NULL,
                        `solidCount` INTEGER NOT NULL,
                        `rustyCount` INTEGER NOT NULL,
                        `gapCount` INTEGER NOT NULL,
                        `moduleTiersJson` TEXT NOT NULL,
                        `isInitial` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_diagnostic_snapshots_takenAtEpochMs` ON `diagnostic_snapshots` (`takenAtEpochMs`)"
                )
            }
        }

        fun create(context: Context): LexiVactDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LexiVactDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}
