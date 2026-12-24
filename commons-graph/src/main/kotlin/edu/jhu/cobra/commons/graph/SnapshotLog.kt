package edu.jhu.cobra.commons.graph

// Design: docs/design-snapshot-log.md#snapshotlogp--any-l--any-i--any-vidof-v---i

/**
 * One observation identified by its [label] and the ordered keys in [values], including repetitions.
 */
public data class Snapshot<L, I>(
    public val label: L,
    public val values: List<I>,
)

/**
 * Records distinct snapshots in first-recorded order at each point. Both operations synchronize on this log.
 * Points, labels and the keys returned by [idOf] must have stable equality and hash codes.
 */
public class SnapshotLog<P : Any, L : Any, I : Any, V>(
    private val idOf: (V) -> I,
) {
    private val recorded = HashMap<P, LinkedHashSet<Snapshot<L, I>>>()

    /**
     * Copies the keys of [values] under the lock, calling [idOf] once per value. Performs one set insertion
     * for the snapshot of [label] and the immutable key list at [point]. Keep the input stable during the call.
     */
    @Synchronized
    public fun record(point: P, label: L, values: List<V>): Unit {
        val snapshot = Snapshot(label, java.util.List.copyOf(values.map(idOf)))
        recorded.getOrPut(point) { LinkedHashSet() }.add(snapshot)
    }

    /**
     * Returns one list copy of the snapshots at [point] in recording order, or an empty list for an unknown point.
     * Later recordings leave this result unchanged.
     */
    @Synchronized
    public fun snapshots(point: P): List<Snapshot<L, I>> = recorded[point]?.toList().orEmpty()
}
