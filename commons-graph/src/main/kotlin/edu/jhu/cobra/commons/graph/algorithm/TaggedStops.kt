package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-tagged-stops.md#taggedstopsv-p-rtableat-readersof-receiverof-sourceof

/**
 * The stops of values at positions, each stored once per tag, with delivery of a first stop to the readers of its
 * position, and the backward walk from the stops of chosen positions.
 *
 * A position keeps a table from each stopped value to the tags it stopped with. A null tag is a direct stop; a reader
 * tag records that the value reached the position through that reader. A position can have readers: other positions
 * that receive every value stopped at it, each tagged with its reader. The object keeps no table of its own: the
 * tables, the readers and their positions are the caller's, read through the functions below.
 *
 * @param V The stopped value type; it has stable equality and hash code.
 * @param P The position type; it has stable equality and hash code.
 * @param R The reader type, which is also the tag of a delivered stop; it has stable equality and hash code.
 * @param tableAt The table of a position, which this object changes in [add]; the same map for the same position.
 * @param readersOf The current readers of a position, empty when it has none; read once per first stop of a value.
 * @param receiverOf The position that receives what a reader delivers.
 * @param sourceOf The position whose stops a reader delivers.
 */
public class TaggedStops<V, P, R : Any>(
    private val tableAt: (P) -> MutableMap<V, MutableSet<R?>>,
    private val readersOf: (P) -> Collection<R>,
    private val receiverOf: (R) -> P,
    private val sourceOf: (R) -> P,
) {
    /**
     * Stores [value] at [at] under [tag], and delivers it to the readers of [at] the first time [at] holds it.
     *
     * A value is stored once per tag at a position. The first stop of a value at a position, under any tag, reaches
     * every reader the position has at that time, with the reader as the tag, and the delivery continues the same way
     * from each receiving position, so a cycle of readers ends at the first repeated (position, tag). A reader added
     * later receives the values its source already holds only if the caller delivers them with another call.
     *
     * @param value The stopped value.
     * @param at The position of the stop.
     * @param tag The reader the stop came through, or null for a direct stop.
     */
    public fun add(
        value: V,
        at: P,
        tag: R?,
    ) {
        val pending = ArrayDeque<Pair<P, R?>>()
        pending.addLast(at to tag)
        while (pending.isNotEmpty()) {
            val (position, by) = pending.removeFirst()
            val tags = tableAt(position).getOrPut(value) { LinkedHashSet() }
            val first = tags.isEmpty()
            if (!tags.add(by)) continue
            if (first) readersOf(position).forEach { pending.addLast(receiverOf(it) to it) }
        }
    }

    /**
     * The direct stops and readers that deliver the values accepted at [roots], found by walking backward over the
     * tags.
     *
     * Each value stopped at a root and accepted by [accepted] starts a worklist of (value, position) pairs. A pair
     * is expanded once: for each tag of the value at the position, a null tag adds the position to the direct stops
     * of the value, and a reader tag adds the reader to the readers of the value and queues the value at the source
     * of the reader. Only the readers recorded as tags at a visited position are followed, so a source that also
     * serves other receivers reports only the readers that lead back to a root.
     *
     * @param roots The positions the walk ends at; their tables list the values it starts from.
     * @param accepted Whether a value stopped at a root starts the walk.
     * @param cancel Called before each pair is expanded; an exception it throws ends the walk.
     * @return The trace of each accepted value, in the order the values were first queued.
     */
    public fun trace(
        roots: Iterable<P>,
        accepted: (V) -> Boolean,
        cancel: () -> Unit,
    ): Map<V, StopTrace<P, R>> {
        val result = LinkedHashMap<V, StopTrace<P, R>>()
        val pending = ArrayDeque<Pair<V, P>>()
        for (root in roots) {
            for (value in tableAt(root).keys) if (accepted(value)) pending.addLast(value to root)
        }
        while (pending.isNotEmpty()) {
            cancel()
            val (value, position) = pending.removeFirst()
            val trace = result.getOrPut(value) { StopTrace() }
            if (!trace.visited.add(position)) continue
            for (reader in tableAt(position).getValue(value)) {
                if (reader == null) {
                    trace.directStops.add(position)
                } else {
                    trace.followed.add(reader)
                    pending.addLast(value to sourceOf(reader))
                }
            }
        }
        return result
    }
}
