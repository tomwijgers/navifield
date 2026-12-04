package com.navifield.data.local

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection

/**
 * Abstraction for executing Room immediate write transactions inside repositories.
 */
interface TransactionRunner {
    suspend fun <T> runImmediate(block: suspend () -> T): T
}

class RoomTransactionRunner(
    private val database: NavifieldDatabase,
) : TransactionRunner {
    override suspend fun <T> runImmediate(block: suspend () -> T): T =
        database.useWriterConnection { writer ->
            writer.immediateTransaction {
                block()
            }
        }
}
