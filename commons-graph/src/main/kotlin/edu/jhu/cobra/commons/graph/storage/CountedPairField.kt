package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StoredTrees
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.intVal
import edu.jhu.cobra.commons.value.newestFirst

// Design: docs/design-counted-pair-field.md#countedpairfieldp--any

/**
 * A stored list of ordered pairs of two texts, each with a count, in the persistent list layout of [StoredTrees].
 *
 * One entry is `[first, second]`, or `[first, second, count]` when the count is not 0. The caller supplies the pair
 * type through [first], [second] and [pairOf]; this class parses neither text. The words [entry], [firstPart] and
 * [secondPart] name an entry and its two texts in the failure messages of [decode].
 *
 * @param P The pair type, compared by `equals` and `hashCode`.
 * @param key The stored property name that the failure messages of the list layout name.
 * @param entry The word for one entry in a failure message.
 * @param firstPart The word for the first text in a failure message.
 * @param secondPart The word for the second text in a failure message.
 * @param first The first text of a pair.
 * @param second The second text of a pair.
 * @param pairOf The pair of a first and a second text.
 */
public class CountedPairField<P : Any>(
    key: String,
    private val entry: String,
    private val firstPart: String,
    private val secondPart: String,
    private val first: (P) -> String,
    private val second: (P) -> String,
    private val pairOf: (String, String) -> P,
) {
    private val trees = StoredTrees(key)

    /**
     * Prepends [pair] with [count] to [stored], where a null list is empty. It reads at most six old list elements,
     * allocates fixed-size lists and shares every older list.
     */
    public fun prepend(
        stored: ListVal?,
        pair: P,
        count: Int = 0,
    ): ListVal = trees.encode(stored, pair) { entryOf(it, count) }

    /** The list of the pairs of [counted], oldest first in the order the map gives. */
    public fun encode(counted: Map<P, Int>): ListVal =
        counted.entries.fold(ListVal()) { stored, (pair, count) -> prepend(stored, pair, count) }

    /**
     * Decodes each entry of [stored] once into its pair and count, oldest first.
     *
     * @throws IllegalStateException if an entry does not hold two or three parts, a part is not text, a count is not a
     *   nonnegative integer, a pair repeats, or the list layout is malformed.
     */
    public fun decode(stored: ListVal): Map<P, Int> =
        LinkedHashMap<P, Int>().apply {
            for (fields in trees.decode(stored) { trees.asList(it, entry) }.newestFirst().asReversed()) {
                check(fields.size == PAIR_PARTS || fields.size == COUNTED_PARTS) {
                    trees.malformed("$entry holds ${fields.size} parts")
                }
                val pair = pairOf(trees.text(fields[0], firstPart), trees.text(fields[1], secondPart))
                val count = fields.getOrNull(PAIR_PARTS)?.let { trees.asInt(it, "count") } ?: 0
                check(put(pair, count) == null) { trees.malformed("repeated $entry $pair") }
            }
        }

    /**
     * Decodes [stored] as [decode] does for a field boundary, where a failure is an invalid argument.
     *
     * @throws IllegalArgumentException with [message] and the [decode] failure as cause.
     */
    public fun decodeAtBoundary(
        stored: ListVal,
        message: String,
    ): Map<P, Int> =
        try {
            decode(stored)
        } catch (problem: IllegalStateException) {
            throw IllegalArgumentException(message, problem)
        }

    /**
     * The references of [pairs], oldest first: for each pair the second text through [node], then the first text
     * through [label] when it returns a reference. A caller passes the pairs of a stored list or of a tree in one
     * order and gets one enumeration.
     */
    public fun references(
        pairs: Sequence<P>,
        node: (String) -> Int,
        label: (String) -> Int?,
    ): List<Int> =
        buildList {
            for (pair in pairs) {
                add(node(second(pair)))
                label(first(pair))?.let(::add)
            }
        }

    private fun entryOf(
        pair: P,
        count: Int,
    ): ListVal =
        if (count == 0) {
            ListVal(StrVal(first(pair)), StrVal(second(pair)))
        } else {
            ListVal(StrVal(first(pair)), StrVal(second(pair)), count.intVal)
        }

    private companion object {
        const val PAIR_PARTS = 2
        const val COUNTED_PARTS = 3
    }
}
