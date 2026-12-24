package edu.jhu.cobra.commons.graph.storage

import java.util.concurrent.locks.Lock
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

// Design: docs/design-storage.md#backend-base-classes

/**
 * Thread-safe [IStorage] held in memory by the JGraphT library: a read-write lock guards each operation. The lock
 * adds overhead, so use [JgraphtStorageImpl] without concurrent access.
 */
public class JgraphtConcurStorageImpl : AbcJgraphtStorage() {
    private val storageLock = ReentrantReadWriteLock()

    override fun <R> readGuarded(action: () -> R): R = storageLock.read(action)

    override fun <R> writeGuarded(action: () -> R): R = storageLock.write(action)

    override val criticalSectionLock: Lock get() = storageLock.writeLock()
}
