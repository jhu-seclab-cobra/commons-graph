package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-buffer-ownership.md#interpretationstorageretirewithrootsdropped-explicit-edges

/**
 * Retires [dropped] under the retirement roots of [explicit] and [edges], and returns the buffers of [dropped] the
 * retirement kept: the ones it did not release.
 *
 * One [InterpretationStorage.retirementRoots] call and one [InterpretationStorage.retire] call; the kept buffers keep
 * the order of [dropped].
 *
 * @param dropped The superseded buffers.
 * @param explicit The node IDs the caller names as roots.
 * @param edges The edge IDs the caller names as roots.
 */
public fun InterpretationStorage.retireWithRoots(
    dropped: List<WriteBuffer>,
    explicit: Collection<Int>,
    edges: Set<Int> = emptySet(),
): List<WriteBuffer> {
    val released = retire(dropped, retirementRoots(dropped, explicit, edges)).toHashSet()
    return dropped.filterNot { it in released }
}
