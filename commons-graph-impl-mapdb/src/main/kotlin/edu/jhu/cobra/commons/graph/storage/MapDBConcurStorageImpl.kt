package edu.jhu.cobra.commons.graph.storage

import org.mapdb.DBMaker
import java.util.concurrent.locks.Lock
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

// Design: docs/design-storage.md#backend-base-classes

/**
 * Thread-safe [IStorage] held off-heap by MapDB: a read-write lock guards each operation. The lock adds overhead,
 * so use [MapDBStorageImpl] without concurrent access.
 *
 * @param config Configures the MapDB database; the default is a temporary file-backed off-heap database.
 */
public class MapDBConcurStorageImpl(
    config: DBMaker.() -> DBMaker.Maker = { tempFileDB().fileMmapEnableIfSupported() },
) : AbcMapDBStorage(DBMaker.config().closeOnJvmShutdown().make()) {
    private val dbLock = ReentrantReadWriteLock()

    override fun <R> readGuarded(action: () -> R): R = dbLock.read(action)

    override fun <R> writeGuarded(action: () -> R): R = dbLock.write(action)

    override val criticalSectionLock: Lock get() = dbLock.writeLock()
}
