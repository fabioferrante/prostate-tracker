package com.prostatetracker.core.database

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteTransactionListener
import android.os.CancellationSignal
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.sqlite.db.SupportSQLiteStatement
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Locale

class Migration2To3Test {

    @Test
    fun migration2To3IsStrictlyNonDestructiveAndCreatesAllThreeAgendaTablesAndIndices() {
        val executedSql = mutableListOf<String>()
        val recordingDb = RecordingSupportSQLiteDatabase(executedSql)

        assertEquals(2, ProstateTrackerDatabase.MIGRATION_2_3.startVersion)
        assertEquals(3, ProstateTrackerDatabase.MIGRATION_2_3.endVersion)

        ProstateTrackerDatabase.MIGRATION_2_3.migrate(recordingDb)

        assertEquals(6, executedSql.size)
        // 100% não destrutiva: zero DROP, zero DELETE, zero ALTER destrutivo
        executedSql.forEach { sql ->
            val upper = sql.uppercase(Locale.ROOT)
            assertFalse(upper.contains("DROP TABLE"), "DROP TABLE proibido na migração v2->v3: $sql")
            assertFalse(upper.contains("DELETE FROM"), "DELETE FROM proibido na migração v2->v3: $sql")
            assertTrue(
                upper.startsWith("CREATE TABLE IF NOT EXISTS") ||
                    upper.startsWith("CREATE INDEX IF NOT EXISTS"),
                "Somente CREATE TABLE/INDEX IF NOT EXISTS são permitidos: $sql",
            )
        }

        assertTrue(executedSql[0].contains("CREATE TABLE IF NOT EXISTS `agenda_event`"))
        assertTrue(executedSql[0].contains("`clinical_priority` TEXT"))
        assertTrue(executedSql[0].contains("`guideline_review_acknowledged_at_epoch_ms` INTEGER"))
        assertTrue(executedSql[0].contains("FOREIGN KEY(`patient_id`) REFERENCES `patient_profile`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE"))

        assertTrue(executedSql[1].contains("CREATE INDEX IF NOT EXISTS `idx_agenda_event_patient_status_date`"))
        assertTrue(executedSql[2].contains("CREATE INDEX IF NOT EXISTS `idx_agenda_event_patient_fingerprint`"))
        assertTrue(executedSql[3].contains("CREATE TABLE IF NOT EXISTS `agenda_event_audit`"))
        assertTrue(executedSql[3].contains("FOREIGN KEY(`event_id`) REFERENCES `agenda_event`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE"))
        assertTrue(executedSql[4].contains("CREATE INDEX IF NOT EXISTS `idx_agenda_event_audit_event_time`"))
        assertTrue(executedSql[5].contains("CREATE TABLE IF NOT EXISTS `agenda_local_dispatch`"))
    }

    private class RecordingSupportSQLiteDatabase(
        private val statements: MutableList<String>,
    ) : SupportSQLiteDatabase {
        override fun execSQL(sql: String) {
            statements.add(sql)
        }

        override fun execSQL(sql: String, bindArgs: Array<out Any?>) {
            statements.add(sql)
        }

        override fun compileStatement(sql: String): SupportSQLiteStatement = error("Not used")
        override fun beginTransaction() = Unit
        override fun beginTransactionNonExclusive() = Unit
        override fun beginTransactionWithListener(transactionListener: SQLiteTransactionListener) = Unit
        override fun beginTransactionWithListenerNonExclusive(transactionListener: SQLiteTransactionListener) = Unit
        override fun endTransaction() = Unit
        override fun setTransactionSuccessful() = Unit
        override fun inTransaction(): Boolean = false
        override val isDbLockedByCurrentThread: Boolean = false
        override fun yieldIfContendedSafely(): Boolean = false
        override fun yieldIfContendedSafely(sleepAfterYieldDelayMillis: Long): Boolean = false
        override var version: Int = 2
        override val maximumSize: Long = 0L
        override fun setMaximumSize(numBytes: Long): Long = numBytes
        override var pageSize: Long = 4096L
        override fun query(query: String): Cursor = error("Not used")
        override fun query(query: String, bindArgs: Array<out Any?>): Cursor = error("Not used")
        override fun query(query: SupportSQLiteQuery): Cursor = error("Not used")
        override fun query(query: SupportSQLiteQuery, cancellationSignal: CancellationSignal?): Cursor = error("Not used")
        override fun insert(table: String, conflictAlgorithm: Int, values: ContentValues): Long = 0L
        override fun delete(table: String, whereClause: String?, whereArgs: Array<out Any?>?): Int = 0
        override fun update(table: String, conflictAlgorithm: Int, values: ContentValues, whereClause: String?, whereArgs: Array<out Any?>?): Int = 0
        override val isReadOnly: Boolean = false
        override val isOpen: Boolean = true
        override fun needUpgrade(newVersion: Int): Boolean = false
        override val path: String = ":memory:"
        override fun setLocale(locale: Locale) = Unit
        override fun setMaxSqlCacheSize(cacheSize: Int) = Unit
        override fun setForeignKeyConstraintsEnabled(enabled: Boolean) = Unit
        override fun enableWriteAheadLogging(): Boolean = false
        override fun disableWriteAheadLogging() = Unit
        override val isWriteAheadLoggingEnabled: Boolean = false
        override val attachedDbs: List<android.util.Pair<String, String>>? = null
        override val isDatabaseIntegrityOk: Boolean = true
        override fun close() = Unit
    }
}
