package edu.jhu.cobra.commons.graph

// Design: docs/design-graph.md#abcmultiplegraph

/** Returns the distinct names of the edge [types] other than the caller's [unset] entry. */
public fun <T : Enum<T>> edgeTagsOf(types: Iterable<T>, unset: T): Set<String> =
    types.filter { it != unset }.mapTo(hashSetOf()) { it.name }
