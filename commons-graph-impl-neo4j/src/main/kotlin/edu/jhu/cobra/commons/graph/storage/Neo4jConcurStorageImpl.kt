package edu.jhu.cobra.commons.graph.storage

import java.nio.file.Path
import java.util.concurrent.locks.Lock
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

// Design: docs/design-storage.md#backend-base-classes

/**
 * Thread-safe [IStorage] on embedded Neo4j 5.x: a read-write lock guards each operation and the ID counters. Use
 * [Neo4jStorageImpl] without concurrent access.
 *
 * @param graphPath The directory of the Neo4j database.
 */
public class Neo4jConcurStorageImpl(
    graphPath: Path,
) : AbcNeo4jStorage(graphPath) {
    private val storageLock = ReentrantReadWriteLock()

    override fun <R> readGuarded(action: () -> R): R = storageLock.read(action)

    override fun <R> writeGuarded(action: () -> R): R = storageLock.write(action)

    override val criticalSectionLock: Lock get() = storageLock.writeLock()
}
