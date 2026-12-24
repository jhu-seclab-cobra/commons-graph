package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-tagged-stops.md#traceroots-iterablep-accepted-v---boolean-cancel----unit-mapv-stoptracep-r

/**
 * What [TaggedStops.trace] retains for one stopped value: the positions it visited, the positions where the value
 * stopped directly, and the readers it followed back to their sources.
 *
 * Direct stops are kept in the order they were found; the other two sets have no promised order.
 *
 * @param P The position type.
 * @param R The reader type.
 */
public class StopTrace<P, R> internal constructor() {
    internal val visited = HashSet<P>()
    internal val directStops = LinkedHashSet<P>()
    internal val followed = HashSet<R>()

    /** The positions the trace reached for the value, the roots that stopped it included. */
    public val positions: Set<P> get() = visited

    /** The positions where the value stopped with no tag. */
    public val direct: Set<P> get() = directStops

    /** The readers whose delivery of the value the trace followed. */
    public val readers: Set<R> get() = followed
}
