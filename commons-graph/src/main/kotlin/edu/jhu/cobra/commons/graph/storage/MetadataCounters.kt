package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.PropertyChange
import edu.jhu.cobra.commons.graph.PropertyMergeLaw
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.intVal

// Design: docs/design-metadata-counters.md#metadatacountersstorage-istorage-rootname-string-scopename-root-string-scope-string---string

/**
 * Numbers items from 1 with counts kept in the metadata of one [IStorage]: a root counter and one counter for each
 * scope the caller names. Each count is the [IntVal] of its metadata entry, so a reopened storage continues the
 * numbering. The class holds no ID text and no entry name format: the caller builds both.
 *
 * Every operation runs inside [criticalSection]. Two objects over one storage and one root name do not see each
 * other's unsaved counts.
 *
 * @param storage The storage whose metadata holds the counts.
 * @param rootName The metadata entry of the root counter, read when the object is made (0 when absent).
 * @param scopeName The metadata entry of the counter of a scope, from [rootName] and the scope; read at the first
 *   use of the scope (0 when absent).
 */
public class MetadataCounters(
    private val storage: IStorage,
    rootName: String,
    private val scopeName: (root: String, scope: String) -> String,
) {
    private class Counter(
        val metaKey: String,
        var count: Long,
    )

    private val root = openCounter(rootName)
    private val scopes = HashMap<String, Counter>()
    private var savedCounts: MutableMap<Counter, Long>? = null

    /**
     * The next count of the counter of [scope], from 1: the root counter for a null scope, otherwise the counter whose
     * entry [scopeName] gives. The new count is written to its entry as an [IntVal].
     *
     * @throws ArithmeticException when the count overflows.
     * @throws IllegalArgumentException when the stored value of a counter at its first use is not an [IntVal].
     */
    public fun next(scope: String? = null): Long =
        storage.criticalSection {
            val counter =
                if (scope == null) {
                    root
                } else {
                    scopes.getOrPut(scope) { openCounter(scopeName(root.metaKey, scope)) }
                }
            savedCounts?.putIfAbsent(counter, counter.count)
            counter.count = Math.incrementExact(counter.count)
            storage.setMeta(counter.metaKey, counter.count.intVal)
            counter.count
        }

    /**
     * Starts recording the count of each counter before its first change. Closing the result sets every recorded
     * counter back to its recorded count and ends the saving; the caller discards the storage writes of the same
     * period itself, since the close restores the counts held in memory only.
     *
     * @throws IllegalStateException when counts are already saved and not yet closed.
     */
    public fun saveCounts(): AutoCloseable =
        storage.criticalSection {
            check(savedCounts == null) { "Counts are already saved" }
            val before = HashMap<Counter, Long>()
            savedCounts = before
            AutoCloseable {
                storage.criticalSection {
                    before.forEach { (counter, count) -> counter.count = count }
                    savedCounts = null
                }
            }
        }

    private fun openCounter(metaKey: String) = Counter(metaKey, storage.getMeta(metaKey)?.let(::countOf) ?: 0L)

    public companion object {
        /**
         * The law of a counter entry: the stored count or the largest count a writer wrote, whichever is larger; a
         * deletion lowers nothing.
         *
         * @throws IllegalArgumentException for a stored or written value that is not an [IntVal].
         */
        public val LARGEST_COUNT: PropertyMergeLaw = PropertyMergeLaw(::largestCount)

        private fun largestCount(
            base: IValue?,
            changes: Collection<PropertyChange>,
        ): IValue? {
            var largest: IValue? = null
            var largestCount: Long? = null
            for (change in changes) {
                val value = change.after ?: continue
                val count = countOf(value)
                if (largestCount == null || count > largestCount) {
                    largest = value
                    largestCount = count
                }
            }
            val storedCount = base?.let(::countOf)
            return if (storedCount != null && (largestCount == null || storedCount > largestCount)) base else largest
        }

        private fun countOf(value: IValue): Long {
            val count = (value as? IntVal)?.core
            return requireNotNull(count) { "count is not an integer: $value" }
        }
    }
}
