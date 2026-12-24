package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.criticalSection

// Design: docs/design-graph.md#graphwrite

/** A synchronous write on the entering thread during one Storage critical section. */
public class GraphWrite<G : Any> private constructor(private val storage: IStorage) {
    private var owner: Thread? = Thread.currentThread()

    /** Throws [IllegalStateException] outside the callback, on another thread or for a different [expected] Storage. */
    public fun checkWrite(expected: IStorage = storage) {
        check(owner === Thread.currentThread()) { "A graph write requires an active storage section" }
        check(storage === expected) { "A graph write requires the section of its own storage" }
    }

    public companion object {
        /** Runs [action] on [graph]'s Storage and returns its result. A failure leaves earlier writes in place. */
        public fun <G : AbcMultipleGraph<*, *>, R> atomic(graph: G, action: context(GraphWrite<G>) () -> R): R =
            runSection(graph.storage, action)

        /** Runs [action] on this Storage and returns its result. Each nested call has its own lifetime. */
        public fun <R> IStorage.atomic(action: context(GraphWrite<IStorage>) () -> R): R = runSection(this, action)

        private fun <G : Any, R> runSection(storage: IStorage, action: context(GraphWrite<G>) () -> R): R =
            storage.criticalSection {
                val write = GraphWrite<G>(storage)
                try {
                    action(write)
                } finally {
                    write.owner = null
                }
            }
    }
}
