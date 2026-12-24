package edu.jhu.cobra.commons.graph.storage

import org.mapdb.DBMaker

// Design: docs/design-storage.md#backend-base-classes

/**
 * [IStorage] held off-heap by MapDB, which lowers garbage collection load for large graphs. It is not
 * thread-safe; for concurrent access, use [MapDBConcurStorageImpl].
 *
 * @param config Configures the MapDB database; the default is a temporary file-backed off-heap database.
 */
public class MapDBStorageImpl(
    config: DBMaker.() -> DBMaker.Maker = { tempFileDB().fileMmapEnableIfSupported() },
) : AbcMapDBStorage(
        DBMaker
            .config()
            .concurrencyDisable()
            .closeOnJvmShutdown()
            .make(),
    ) {
    override fun <R> readGuarded(action: () -> R): R = action()

    override fun <R> writeGuarded(action: () -> R): R = action()
}
