package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-reachable-groups.md#scanreachablegroups

/**
 * Runs [scan] on [seed] and then on the concatenated [members] of each queued key's new groups.
 * The scan reports keys through its second argument as it reads the sequence once, stopping at the
 * first rejection. [cancel] runs before each removal in reporting order, including repeated keys.
 * [groupsAt] runs once per distinct key. Each group is opened once, on demand. Returns true only
 * if all scans succeed and at least one group was reached. Exceptions propagate unchanged.
 *
 * With finite inputs and stable constant-time hashing and equality, expected work apart from callbacks
 * is linear in members read, keys reported and group occurrences examined. Space is linear in distinct
 * keys and groups plus the longest queue. Call stack depth is constant.
 */
public fun <N, K, G> scanReachableGroups(
    seed: Sequence<N>,
    groupsAt: (K) -> Iterable<G>,
    members: (G) -> Sequence<N>,
    cancel: () -> Unit,
    scan: (Sequence<N>, (K) -> Unit) -> Boolean,
): Boolean {
    val pending = ArrayDeque<K>()
    val enqueue = pending::addLast
    if (!scan(seed, enqueue)) return false
    val keys = HashSet<K>()
    val groups = HashSet<G>()
    while (pending.isNotEmpty()) {
        cancel()
        val key = pending.removeFirst()
        if (!keys.add(key)) continue
        val items = groupsAt(key).asSequence().filter(groups::add).flatMap(members)
        if (!scan(items, enqueue)) return false
    }
    return groups.isNotEmpty()
}
