package com.lexivact.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
        DailyStudyLogEntity::class
    ],
    version = 1,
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

    companion object {
        const val DATABASE_NAME = "lexivact.db"

        fun create(context: Context): LexiVactDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LexiVactDatabase::class.java,
                DATABASE_NAME
            ).build()
        }
    }
}
