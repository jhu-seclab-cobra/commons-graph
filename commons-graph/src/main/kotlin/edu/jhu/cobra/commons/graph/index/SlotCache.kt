package edu.jhu.cobra.commons.graph.index

import java.util.Collections

// Design: docs/design-keyed-index.md#slotcachek-t-e

/**
 * The last stored list and the immutable set built from it, kept per key and slot.
 *
 * [of] answers the set of a stored list. A null list clears the slot of an existing key and answers the empty set. A
 * list identical or equal to the slot's list keeps the slot's set, keeps the newest list reference, and builds
 * nothing. Another list builds the set of its mapped elements in list order and replaces the slot. Equality is tested
 * only when the lists are not identical, so a repeated identical list costs one reference comparison.
 *
 * Not thread-safe: the caller serializes every operation.
 *
 * @param K The key type, compared by `equals` and `hashCode`.
 * @param T The element type of a stored list.
 * @param E The element type of the set built from it.
 * @param slots The number of slots of each key.
 * @param element Maps a list element to the element of the set.
 */
public class SlotCache<K, T, E>(
    private val slots: Int,
    private val element: (T) -> E,
) {
    private val keys = HashMap<K, Array<Slot<T, E>?>>()

    /**
     * The set of [stored] for [slot] of [key].
     *
     * @throws IndexOutOfBoundsException if [slot] is outside `0 until slots` and the key holds a slot array.
     */
    public fun of(
        key: K,
        slot: Int,
        stored: List<T>?,
    ): Set<E> {
        if (stored == null) {
            keys[key]?.set(slot, null)
            return emptySet()
        }
        val held = keys.getOrPut(key) { arrayOfNulls(slots) }
        val previous = held[slot]
        if (previous != null && (previous.stored === stored || previous.stored == stored)) {
            previous.stored = stored
            return previous.set
        }
        val set = Collections.unmodifiableSet(stored.mapTo(LinkedHashSet(), element))
        held[slot] = Slot(stored, set)
        return set
    }

    private class Slot<T, E>(
        var stored: List<T>,
        val set: Set<E>,
    )
}
