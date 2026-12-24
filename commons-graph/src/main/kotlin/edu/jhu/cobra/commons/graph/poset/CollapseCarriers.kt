package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-collapse-carriers.md#function-specifications

/**
 * Collects [eligible] carriers in visit order. [visitSince] scans one label from [since] using the
 * [PosetTrait.visitLabeledEdgesSince] visitor contract. Returns the list and the cursor after a complete scan.
 * A scan or predicate failure propagates without returning a cursor.
 */
public fun <E> carriersSince(
    since: Long,
    visitSince: (Long, (E) -> Label?) -> Long,
    eligible: (E) -> Boolean,
): Pair<List<E>, Long> {
    val carriers = ArrayList<E>()
    val next = visitSince(since) { edge ->
        if (eligible(edge)) carriers += edge
        null
    }
    return carriers to next
}

/**
 * Collects [eligible] carriers of the first [upTo] arrivals at [label] and [count], then their descendants,
 * once in breadth-first discovery order. [arrival] returns null past the last entry of each pair.
 * [visit] scans a child label from the beginning. Callback failures propagate.
 *
 * @throws IllegalStateException when a required arrival is missing.
 */
public fun <E> earlierArrivals(
    label: Label,
    count: Int,
    upTo: Int,
    arrival: (Label, Int, Int) -> Pair<Label, Int>?,
    visit: (Label, (E) -> Label?) -> Unit,
    eligible: (E) -> Boolean,
): Set<E> {
    val found = LinkedHashSet<E>()
    val reached = HashSet<Pair<Label, Int>>()
    val work = ArrayDeque<Pair<Label, Int>>()
    for (i in 0..<upTo) {
        work += checkNotNull(arrival(label, count, i)) { "missing arrival $i of $label" }
    }
    while (work.isNotEmpty()) {
        val at = work.removeFirst()
        if (!reached.add(at)) continue
        val (child, childCount) = at
        visit(child) { edge ->
            if (eligible(edge)) found += edge
            null
        }
        var i = 0
        while (true) work += arrival(child, childCount, i++) ?: break
    }
    return found
}
