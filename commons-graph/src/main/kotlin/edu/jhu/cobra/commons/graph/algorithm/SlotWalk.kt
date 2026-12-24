package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-slot-walk.md#slotwalkv-k-s--anypath-slotpaths-keyof-v---k

/**
 * A walk over the pairs of a value and a slot of a [SlotPath].
 *
 * The caller starts the walk by [advance]-ing the values it already holds or by [offer]-ing pairs, then [drain]s it.
 * [drain] reads each distinct pair once, at its first removal from a first-in first-out queue, and the read of a pair
 * [advance]s the values it found, which feeds the queue again. Values and slots are the caller's: the walk reads
 * nothing itself, so the caller keeps every open read, pending input and request in its own read function.
 *
 * Two pairs are the same pair when [keyOf] gives their values equal keys and their slots are equal. The walk is not
 * safe for concurrent use.
 *
 * @param V The value type.
 * @param K The type of the key that tells two values apart.
 * @param S The slot type of the path.
 * @property path The path whose successors [advance] follows.
 * @property keyOf The key of a value; called once for each pair removed from the queue.
 */
public class SlotWalk<V, K, S : Any>(
    private val path: SlotPath<S>,
    private val keyOf: (V) -> K,
) {
    private val queue = ArrayDeque<Pair<V, S>>()
    private val visited = HashSet<Pair<K, S>>()

    /** Put the pair of [value] and [slot] at the end of the queue, whether or not it was read before. */
    public fun offer(
        value: V,
        slot: S,
    ) {
        queue.addLast(value to slot)
    }

    /**
     * Follow the successors of [slot] for each of [values]: a value goes to [deliver] at a null successor and is
     * [offer]ed with the successor at another one.
     *
     * The values are taken in order and, for each value, the successors in the order of the path's successor set. A
     * null [slot] is the position before the path starts: it has only the end edge, so every value is delivered.
     *
     * @param values The values a read found at [slot].
     * @param slot The slot the values were found at; null for the end of an empty path.
     * @param deliver Called once for each value and null successor.
     * @throws NoSuchElementException When [slot] has no entry in the successor map of the path.
     */
    public inline fun advance(
        values: Iterable<V>,
        slot: S?,
        deliver: (V) -> Unit,
    ) {
        val successors = successorsOf(slot)
        for (value in values) {
            for (next in successors) {
                if (next == null) deliver(value) else offer(value, next)
            }
        }
    }

    /**
     * Take pairs from the front of the queue until it is empty and call [read] for each pair not read before.
     *
     * A pair that [read] offers is read after the pairs already in the queue. A pair offered again after it was read
     * is dropped when it is removed.
     *
     * @param read Called once for each distinct pair with its value and slot; it calls [advance] with what it found.
     */
    public fun drain(read: (V, S) -> Unit) {
        while (queue.isNotEmpty()) {
            val (value, slot) = queue.removeFirst()
            if (visited.add(keyOf(value) to slot)) read(value, slot)
        }
    }

    @PublishedApi
    internal fun successorsOf(slot: S?): Set<S?> = if (slot == null) setOf(null) else path.next.getValue(slot)
}
