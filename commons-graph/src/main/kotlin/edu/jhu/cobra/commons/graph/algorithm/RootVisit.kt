package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-root-paths.md#rootvisitv-k-t-internal

/** A value on a path in progress, with the steps taken to the start and the keys of the values before it. */
@PublishedApi
internal class RootVisit<V, K, T>(
    val value: V,
    val steps: List<T>,
    val ancestors: Set<K>,
)
