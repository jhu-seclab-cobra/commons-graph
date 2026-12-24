package edu.jhu.cobra.commons.graph.algorithm

import java.util.Collections
import java.util.IdentityHashMap

// Design: docs/design-algorithm-object-walk.md#collectobjectidsseeds-iterablen-successors-n---iterablen-identifiersof-n---iterablei-seti

/**
 * The identifiers carried by the objects reachable from [seeds], in the order a left-first depth-first walk meets them.
 *
 * Objects are told apart by reference identity, never by `equals`: two distinct but equal objects are both visited,
 * and each object is visited once however many paths reach it, so cycles end. The walk is iterative.
 *
 * @param seeds The objects the walk starts from, in order; none gives an empty result.
 * @param successors The objects an object leads to, in the order the walk takes them; called once per visited object.
 * @param identifiersOf The identifiers an object carries; called once per visited object, none for an object that
 *   carries none.
 * @return The distinct identifiers, each at the position of its first occurrence in visit order.
 */
public fun <N : Any, I> collectObjectIds(
    seeds: Iterable<N>,
    successors: (N) -> Iterable<N>,
    identifiersOf: (N) -> Iterable<I>,
): Set<I> = ObjectWalk(successors, identifiersOf).run(seeds)

// One walk. A frame is the unread rest of the successors of a visited object.
private class ObjectWalk<N : Any, I>(
    private val successors: (N) -> Iterable<N>,
    private val identifiersOf: (N) -> Iterable<I>,
) {
    private val visited: MutableSet<N> = Collections.newSetFromMap(IdentityHashMap())
    private val frames = ArrayDeque<Iterator<N>>()
    private val identifiers = LinkedHashSet<I>()

    fun run(seeds: Iterable<N>): Set<I> {
        for (seed in seeds) {
            visit(seed)
            while (frames.isNotEmpty()) {
                val frame = frames.last()
                if (frame.hasNext()) visit(frame.next()) else frames.removeLast()
            }
        }
        return identifiers
    }

    private fun visit(node: N) {
        if (!visited.add(node)) return
        identifiers.addAll(identifiersOf(node))
        frames.addLast(successors(node).iterator())
    }
}
