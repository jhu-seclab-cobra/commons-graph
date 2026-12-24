package edu.jhu.cobra.commons.graph.partition

// Design: docs/design-partition-membership.md#orderbypartitionentries-partitionkeys-eligible-sortkey-sequencen

/**
 * The entries of [entries] a request holds, in the order of the partition rule: every entry without partition keys
 * first in its own order, then the eligible entries with partition keys in the text order of their sort keys.
 *
 * Each entry is asked for its partition keys once, each entry with partition keys is checked for eligibility once and
 * given a sort key once. Entries with equal sort keys keep their own order.
 *
 * @param entries The entries to order.
 * @param partitionKeys The partition keys of an entry, or null for an entry without a recorded partition.
 * @param eligible Whether the request holds an entry with the given partition keys.
 * @param sortKey The text an eligible entry is ordered by.
 * @return The held entries, the entries with partition keys last.
 */
public fun <K : Any, N : Any> orderByPartition(
    entries: Sequence<N>,
    partitionKeys: (N) -> Set<K>?,
    eligible: (N, Set<K>) -> Boolean,
    sortKey: (N) -> String,
): Sequence<N> {
    val unrecorded = ArrayList<N>()
    val recorded = ArrayList<N>()
    for (entry in entries) {
        val keys = partitionKeys(entry)
        when {
            keys == null -> unrecorded += entry
            eligible(entry, keys) -> recorded += entry
        }
    }
    if (recorded.isEmpty()) return unrecorded.asSequence()
    val sorted = recorded.map { sortKey(it) to it }.sortedBy { it.first }.map { it.second }
    return (unrecorded + sorted).asSequence()
}
