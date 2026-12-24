package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-slot-path.md#design-overview

/**
 * A finite path through caller-chosen slots: a start and, for each slot, the set of slots that may follow it.
 *
 * A null successor is the end edge: the path may stop after that slot. A null [first] is the empty path, whose only
 * position is the end. Equal slots are one slot, so a slot reached twice shares its successors and a repeated slot
 * closes a cycle.
 *
 * @property first The slot the path starts at; null for the empty path.
 * @property next The successors of each slot; a null successor is the end edge.
 */
public data class SlotPath<T : Any>(
    val first: T? = null,
    val next: Map<T, Set<T?>> = emptyMap(),
)

/**
 * The path that takes [slots] in order and then continues as [suffix].
 *
 * A slot that [suffix] already holds keeps its successors and gains the slot that follows it in the new path.
 *
 * @param slots The slots to put before [suffix], first slot first; none returns [suffix] unchanged.
 * @param suffix The path that follows the last slot.
 * @return The path starting at the first of [slots], or at the start of [suffix] when [slots] is empty.
 */
public fun <T : Any> prependSlots(slots: List<T>, suffix: SlotPath<T>): SlotPath<T> {
    var first = suffix.first
    val next = suffix.next.toMutableMap()
    for (slot in slots.asReversed()) {
        next[slot] = next[slot].orEmpty() + first
        first = slot
    }
    return SlotPath(first, next)
}

/**
 * The path that follows [prefix] and, at each of its end edges, continues as [suffix].
 *
 * The end edges of [prefix] become the start of [suffix]. Successors of equal slots union, so a slot that both paths
 * hold, or one that [suffix] reaches again, closes a cycle.
 *
 * @param prefix The path whose end edges lead into [suffix]; the empty path returns [suffix].
 * @param suffix The path that follows [prefix].
 * @return The path starting at the start of [prefix].
 */
public fun <T : Any> concatenateSlots(prefix: SlotPath<T>, suffix: SlotPath<T>): SlotPath<T> {
    if (prefix.first == null) return suffix
    val next = prefix.next.mapValues { (_, ends) -> ends.mapTo(LinkedHashSet()) { it ?: suffix.first }.toSet() }
        .toMutableMap()
    suffix.next.forEach { (slot, ends) -> next[slot] = next[slot].orEmpty() + ends }
    return SlotPath(prefix.first, next)
}
