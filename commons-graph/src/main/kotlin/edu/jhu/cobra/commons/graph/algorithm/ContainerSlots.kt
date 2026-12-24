package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-container-slots.md#walkslots

/**
 * Binds nonempty slot reads in breadth-first order, expanding the first container per stable identifier.
 *
 * [isContainer] selects containers among [seeds] and the values of each [read]. [idOf] identifies
 * containers. Each supplies its [slots] once, in order, before any read of that container. [bind]
 * receives the original nonempty collection before the walk tests its values for expansion.
 *
 * Use finite inputs and finitely many reachable identifiers. Keep each read result stable until
 * its values have been consumed. The walk returns no result. Callback and iteration failures propagate.
 */
public inline fun <V, K, S> walkSlots(
    seeds: Iterable<V>,
    idOf: (V) -> K,
    crossinline isContainer: (V) -> Boolean,
    crossinline slots: (V) -> Sequence<S>,
    crossinline read: (V, S) -> Collection<V>,
    crossinline bind: (S, Collection<V>) -> Unit,
): Unit {
    val containers = sequence {
        for (seed in seeds) if (isContainer(seed)) yield(seed)
    }
    forEachClosure(containers.asIterable(), HashSet(), keyOf = idOf, neighbors = { container ->
        sequence {
            for (slot in slots(container).toList()) {
                val values = read(container, slot)
                if (values.isEmpty()) continue
                bind(slot, values)
                for (value in values) if (isContainer(value)) yield(value)
            }
        }.asIterable()
    })
}
