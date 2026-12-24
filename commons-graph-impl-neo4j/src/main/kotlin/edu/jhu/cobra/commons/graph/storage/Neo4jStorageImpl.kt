package edu.jhu.cobra.commons.graph.storage

import java.nio.file.Path

// Design: docs/design-storage.md#backend-base-classes

/**
 * [IStorage] on embedded Neo4j 5.x, without thread safety: the graph is held on disk, so the JVM heap does not
 * bound its size, at the cost of a transaction per operation. For concurrent access, use [Neo4jConcurStorageImpl].
 *
 * @param graphPath The directory of the Neo4j database.
 */
public class Neo4jStorageImpl(
    graphPath: Path,
) : AbcNeo4jStorage(graphPath) {
    override fun <R> readGuarded(action: () -> R): R = action()

    override fun <R> writeGuarded(action: () -> R): R = action()
}
