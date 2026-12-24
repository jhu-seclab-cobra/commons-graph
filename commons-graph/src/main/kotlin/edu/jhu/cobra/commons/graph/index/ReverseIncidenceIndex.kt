package edu.jhu.cobra.commons.graph.index

// Design: docs/design-reverse-incidence.md#reverseincidenceindexd-k

/**
 * The reverse incidence index of dependents on the dependencies they read: per dependent, the set of dependencies its
 * last record read, and per dependency, the dependents whose record holds it. Both directions change together on every
 * [record] and [drop]. A change to a dependency [mark]s the dependents that read it; a caller [take]s the marks it
 * selects. Neither type parameter is constrained, so the keys are node identifiers, labels or any other hashable value.
 *
 * Not thread-safe: one owner calls every operation.
 *
 * @param D The dependent key.
 * @param K The dependency key.
 */
public class ReverseIncidenceIndex<D, K> {
    private val recorded = HashMap<D, Set<K>>()
    private val dependents = HashMap<K, MutableSet<D>>()
    private val marked = LinkedHashSet<D>()

    /** The dependents examined by [mark], a dependent that is already marked included. */
    public var visits: Int = 0
        private set

    /** The dependency memberships added by [record]: one per dependency of each non-empty record. */
    public var insertions: Int = 0
        private set

    /** The dependency memberships removed by [drop] and by the replacement in [record]. */
    public var removals: Int = 0
        private set

    /**
     * Replaces the record of [dependent] with [dependencies] and clears its mark. A dependent whose [dependencies] are
     * empty holds no record. The set is kept by reference and must not change while recorded.
     *
     * @param dependent The dependent whose earlier record is replaced.
     * @param dependencies The dependencies [dependent] read.
     */
    public fun record(dependent: D, dependencies: Set<K>) {
        drop(dependent)
        if (dependencies.isEmpty()) return
        recorded[dependent] = dependencies
        dependencies.forEach { dependents.getOrPut(it, ::HashSet).add(dependent) }
        insertions += dependencies.size
    }

    /**
     * Removes the record and the mark of [dependent], and each dependency left with no dependent; a no-op without a
     * record.
     *
     * @param dependent The dependent to remove.
     */
    public fun drop(dependent: D) {
        marked.remove(dependent)
        recorded.remove(dependent)?.forEach { dependency ->
            val remaining = checkNotNull(dependents[dependency])
            remaining.remove(dependent)
            removals++
            if (remaining.isEmpty()) dependents.remove(dependency)
        }
    }

    /**
     * The dependents that hold [dependency] in their record. The set is a view: it changes with the next [record] or
     * [drop].
     *
     * @param dependency The dependency read.
     * @return The dependents; empty when none holds it.
     */
    public fun dependentsOf(dependency: K): Set<D> = dependents[dependency].orEmpty()

    /**
     * Appends each dependent that holds [dependency] to the marks, in the iteration order of its hash set; a dependent
     * already marked keeps its position. Marks of different calls keep the order of the calls.
     *
     * @param dependency The dependency that changed.
     */
    public fun mark(dependency: K) {
        dependents[dependency]?.forEach { dependent ->
            visits++
            marked += dependent
        }
    }

    /**
     * Marks [dependent] when it holds a record; marks nothing otherwise.
     *
     * @param dependent The dependent to mark.
     */
    public fun markDependent(dependent: D) {
        if (dependent in recorded) marked += dependent
    }

    /**
     * Removes and returns the marked dependents that [selected] accepts, in the order they were marked; the others
     * keep their marks.
     *
     * @param selected Accepts the dependents the caller handles now.
     * @return The accepted dependents.
     */
    public fun take(selected: (D) -> Boolean): List<D> =
        marked.filter(selected).also { marked.removeAll(it.toSet()) }
}
