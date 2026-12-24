package edu.jhu.cobra.commons.graph.index

import edu.jhu.cobra.commons.value.StoredTreeLink
import edu.jhu.cobra.commons.value.newestFirst
import java.util.Collections

// Design: docs/design-captured-history.md#singlelabelhistoryl--any-e

/**
 * A nonempty persistent history of entries recorded under one label.
 *
 * The history holds its label and the root of its [trees]; a subclass supplies both from its own validated producers
 * and captures the entries it shares. Two histories are equal when their labels are equal and their entries are equal
 * in recording order, whatever the shape of their trees. Hashing agrees with that equality.
 *
 * @param L The label type, compared by `equals` and `hashCode`.
 * @param E The entry type, compared by `equals` and `hashCode`.
 * @property label The one label of every entry.
 * @property trees The persistent list of trees holding the entries, newest first.
 */
public abstract class SingleLabelHistory<L : Any, E>(
    public val label: L,
    public val trees: StoredTreeLink<E>,
) {
    /** The most recently recorded entry; it is read from the root without a traversal. */
    public val newest: E get() = trees.tree.entry

    /** The entries in recording order, oldest first, as a fresh unmodifiable list. */
    public fun entries(): List<E> = Collections.unmodifiableList(trees.newestFirst().apply { reverse() })

    override fun equals(other: Any?): Boolean =
        this === other ||
            (other is SingleLabelHistory<*, *> && label == other.label && entries() == other.entries())

    override fun hashCode(): Int = 31 * label.hashCode() + entries().hashCode()
}
