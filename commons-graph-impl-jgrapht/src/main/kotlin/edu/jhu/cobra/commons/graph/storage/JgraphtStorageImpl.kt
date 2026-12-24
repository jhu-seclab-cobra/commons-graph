package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage.md#backend-base-classes

/**
 * [IStorage] held in memory by the JGraphT library, without thread safety. For concurrent access, use
 * [JgraphtConcurStorageImpl].
 */
public class JgraphtStorageImpl : AbcJgraphtStorage() {
    override fun <R> readGuarded(action: () -> R): R = action()

    override fun <R> writeGuarded(action: () -> R): R = action()
}
