package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-grouped-edge-read.md#istoragereadedgesingroupsexpectedtaggroup-groups-tagof-readindexed-readall-filterindexed

/**
 * Reads edges of [groups] through [readIndexed] when this storage's [IStorage.tagGroup] is the same object (`===`) as
 * [expectedTagGroup], or filters [readAll] by `expectedTagGroup(tagOf(edge)) in groups`. When [filterIndexed] is true,
 * the indexed result is filtered by the same test. Order is the order of the read it uses, with one adjacency read per
 * call and no extra allocation per edge.
 *
 * @param expectedTagGroup The grouping function the caller expects the storage to index with.
 * @param groups The selected tag groups.
 * @param tagOf Extracts the complete tag of an edge for filtering.
 * @param readIndexed Reads edges through the storage's tag-group index.
 * @param readAll Reads all incident edges for fallback filtering.
 * @param filterIndexed When true, filters the result of [readIndexed] as well.
 */
public inline fun <E> IStorage.readEdgesInGroups(
    noinline expectedTagGroup: (String) -> String,
    groups: Set<String>,
    crossinline tagOf: (E) -> String,
    readIndexed: () -> Sequence<E>,
    readAll: () -> Sequence<E>,
    filterIndexed: Boolean = false,
): Sequence<E> {
    val indexed = tagGroup === expectedTagGroup
    val edges = if (indexed) readIndexed() else readAll()
    return if (indexed && !filterIndexed) edges else edges.filter { expectedTagGroup(tagOf(it)) in groups }
}
