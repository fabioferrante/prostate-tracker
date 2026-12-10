package com.prostatetracker.core.database

import androidx.room.withTransaction

/**
 * Abstração leve para execução atômica em transação Room (`database.withTransaction`),
 * facilitando testes unitários determinísticos na camada `:core:data`.
 */
interface DatabaseTransactionRunner {
    suspend fun <R> runInTransaction(block: suspend () -> R): R
}

class RoomDatabaseTransactionRunner(
    private val database: ProstateTrackerDatabase,
) : DatabaseTransactionRunner {
    override suspend fun <R> runInTransaction(block: suspend () -> R): R =
        database.withTransaction(block)
}
