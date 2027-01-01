package com.lexivact.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class DatabaseMigrationTest {

    @Test
    fun migration1To2_createsDiagnosticSnapshotsTableAndIndexMatchingEntityFields() {
        assertEquals(1, LexiVactDatabase.MIGRATION_1_2.startVersion)
        assertEquals(2, LexiVactDatabase.MIGRATION_1_2.endVersion)

        val executedSql = mutableListOf<String>()
        val fakeDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql += args[0].toString()
            }
            null
        } as SupportSQLiteDatabase

        LexiVactDatabase.MIGRATION_1_2.migrate(fakeDb)

        assertEquals(2, executedSql.size)
        val createTableSql = executedSql[0]
        val createIndexSql = executedSql[1]

        assertTrue(createTableSql.contains("CREATE TABLE IF NOT EXISTS `diagnostic_snapshots`"))
        val expectedColumns = listOf(
            "id",
            "takenAtEpochMs",
            "epochDay",
            "estimatedBaselineOutOf30",
            "vocabStartBand",
            "readingStartTier",
            "solidCount",
            "rustyCount",
            "gapCount",
            "moduleTiersJson",
            "isInitial"
        )
        for (col in expectedColumns) {
            assertTrue("Missing column `$col` in MIGRATION_1_2", createTableSql.contains("`$col`"))
        }
        assertTrue(createTableSql.contains("PRIMARY KEY(`id`)"))
        assertTrue(createIndexSql.contains("index_diagnostic_snapshots_takenAtEpochMs"))
        assertTrue(createIndexSql.contains("`takenAtEpochMs`"))
    }
}
