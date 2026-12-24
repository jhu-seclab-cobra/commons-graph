package edu.jhu.cobra.commons.graph

// Design: docs/design-unordered-pair.md#unorderedpairt

/**
 * Two distinct values of one type that compare and hash without regard to their order: `UnorderedPair(a, b)` equals
 * `UnorderedPair(b, a)` and gives the same [hashCode]. [first] and [second] keep the order of construction.
 *
 * The hash is `first.hashCode() + second.hashCode() + first.hashCode() * second.hashCode()` in `Int` arithmetic. The
 * sum a set hashes by is shared by many pairs of values created in a row (neighboring hash codes); the product tells
 * them apart.
 *
 * @param T The element type; its `equals` and `hashCode` define the pair's.
 * @property first The first value of construction.
 * @property second The second value of construction.
 * @throws IllegalArgumentException when [first] equals [second].
 */
public class UnorderedPair<T>(
    public val first: T,
    public val second: T,
) {
    init {
        require(first != second) { "An unordered pair of $first with itself holds one value" }
    }

    /** The two values as a set, in the order of construction. */
    public val members: Set<T> = linkedSetOf(first, second)

    override fun equals(other: Any?): Boolean =
        other is UnorderedPair<*> &&
            ((first == other.first && second == other.second) || (first == other.second && second == other.first))

    override fun hashCode(): Int {
        val one = first.hashCode()
        val other = second.hashCode()
        return one + other + one * other
    }

    override fun toString(): String = "UnorderedPair($first, $second)"
}
