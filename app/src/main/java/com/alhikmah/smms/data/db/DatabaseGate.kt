package com.alhikmah.smms.data.db

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Serializes access to the database for operations that cannot run concurrently with repository
 * writes, such as a restore that replaces the SQLite file. Normal reads/writes use Room directly;
 * Phase 5 will take the exclusive lock around restore.
 */
class DatabaseGate {
    private val mutex = Mutex()

    suspend fun <T> exclusive(block: suspend () -> T): T = mutex.withLock { block() }
}
