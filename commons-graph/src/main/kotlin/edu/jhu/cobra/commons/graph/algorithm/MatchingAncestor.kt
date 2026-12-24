package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-matching-ancestor.md#firstmatchingancestor

/**
 * Returns the first ancestor of [start] for which [matches] accepts the parent and its immediate child.
 *
 * [parent] must define a finite chain ending in null. A missing parent or a parent accepted by
 * [boundary] ends the search with null before the pair is tested. No lookup follows a match or
 * boundary. Callback exceptions propagate.
 */
public inline fun <N : Any> firstMatchingAncestor(
    start: N,
    parent: (N) -> N?,
    boundary: (N) -> Boolean,
    matches: (parent: N, child: N) -> Boolean,
): N? {
    var child = start
    forEachOnChain(parent(start), parent) { ancestor ->
        if (boundary(ancestor)) return null
        if (matches(ancestor, child)) return ancestor
        child = ancestor
    }
    return null
}
