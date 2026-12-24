package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-incomplete-components.md#incompletecomponents

/**
 * Returns the keys of [components] that are incomplete or depend directly or transitively on an incomplete key.
 *
 * In map order, [incomplete] tests each record once and [dependencies] supplies its keys once. A null dependency
 * makes the record incomplete. A non-null key outside the map cannot enter the result. Result order is unspecified.
 *
 * Keep the map and keys stable and the sequences finite. For N entries and E dependency occurrences, expected
 * time and space are O(N + E) apart from caller work. Exceptions from the supplied functions propagate unchanged.
 */
public fun <K : Any, C> incompleteComponents(
    components: Map<K, C>,
    incomplete: (C) -> Boolean,
    dependencies: (C) -> Sequence<K?>,
): Set<K> {
    val dependents = HashMap<K, MutableSet<K>>()
    val result = HashSet<K>()
    // forEachClosure consumes every seed before expanding any key, so the index is complete at the first lookup.
    val seeds = components.asSequence().mapNotNull { (key, component) ->
        var missing = incomplete(component)
        for (dependency in dependencies(component)) {
            if (dependency == null) missing = true else dependents.getOrPut(dependency, ::HashSet).add(key)
        }
        key.takeIf { missing }
    }
    forEachClosure(seeds.asIterable(), result, neighbors = { dependents[it].orEmpty() })
    return result
}
