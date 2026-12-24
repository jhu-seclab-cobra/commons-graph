package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-insertion-propagation.md#propagateinsertionstart-s-insertifabsent-s---boolean-readers-s---sequences-unit

/**
 * Propagates one member from [start] to the readers of each vertex that gains it.
 *
 * [insertIfAbsent] runs once per queue entry in first-in first-out order. It returns true only when
 * it adds the member. Only then does the walk read [readers] once and queue every occurrence in order.
 * Keep the member present for the rest of the call so a repeated vertex ends that path.
 *
 * Use a finite graph and finite reader sequences. Callback and iteration exceptions propagate.
 */
public inline fun <S> propagateInsertion(
    start: S,
    insertIfAbsent: (S) -> Boolean,
    readers: (S) -> Sequence<S>,
): Unit {
    val pending = ArrayDeque<S>()
    pending.addLast(start)
    while (pending.isNotEmpty()) {
        val vertex = pending.removeFirst()
        if (!insertIfAbsent(vertex)) continue
        for (reader in readers(vertex)) pending.addLast(reader)
    }
}
