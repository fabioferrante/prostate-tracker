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

class Migration3To4Test {

    @Test
    fun migration3To4AddsOnlyVersionVectorJsonColumnToAgendaEventWithEmptyJsonDefault() {
        val executedSql = mutableListOf<String>()
        val recordingDb = RecordingSupportSQLiteDatabase(executedSql)

        assertEquals(3, ProstateTrackerDatabase.MIGRATION_3_4.startVersion)
        assertEquals(4, ProstateTrackerDatabase.MIGRATION_3_4.endVersion)

        ProstateTrackerDatabase.MIGRATION_3_4.migrate(recordingDb)

        assertEquals(1, executedSql.size)
        val sql = executedSql.single()
        val upper = sql.uppercase(Locale.ROOT)
        assertFalse(upper.contains("DROP TABLE"))
        assertFalse(upper.contains("DELETE FROM"))
        assertFalse(upper.contains("UPDATE "))
        assertFalse(upper.contains("PSA_EXAM"))
        assertFalse(upper.contains("AGENDA_EVENT_AUDIT"))
        assertTrue(upper.startsWith("ALTER TABLE"))
        assertTrue(sql.contains("agenda_event"))
        assertTrue(sql.contains("version_vector_json"))
        assertTrue(upper.contains("TEXT NOT NULL DEFAULT '{}'"))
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
        override var version: Int = 3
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
