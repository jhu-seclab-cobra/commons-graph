package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-acquisition-and-checks.md#firstancestoror

/**
 * Returns the first element accepted by [matches] on the finite acyclic chain beginning at [start].
 * Reads [parentOf] only after rejection and calls [otherwise] only on reaching a null parent.
 */
public inline fun <K : Any> firstAncestorOr(
    start: K,
    parentOf: (K) -> K?,
    matches: (K) -> Boolean,
    otherwise: () -> K,
): K {
    var current = start
    while (!matches(current)) {
        current = parentOf(current) ?: return otherwise()
    }
    return current
}
