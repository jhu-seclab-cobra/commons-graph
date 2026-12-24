package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-layer-precedence.md#openregionsh-n

/**
 * The regions that a traversal has open, each held under a header and a label with the members it covers.
 *
 * A caller opens a region when a traversal enters it and closes it when the traversal leaves it. [coverageFor] tells
 * which keys have every member inside one region that a read under a label can see. The holder takes no lock: it
 * belongs to one traversal.
 *
 * @param H The type of the header that identifies a region together with its label.
 * @param N The type of a member of a region.
 */
public class OpenRegions<H, N> {
    @PublishedApi
    internal val regions: HashMap<Pair<H, Label>, Set<N>> = HashMap()

    /**
     * Holds the region ([header], [label]) with [members]; a region already held under the same header and label is
     * replaced.
     *
     * @param header The header of the region.
     * @param label The label the region is open under.
     * @param members The members the region covers.
     */
    public fun open(
        header: H,
        label: Label,
        members: Set<N>,
    ) {
        regions[header to label] = members
    }

    /**
     * Drops the region ([header], [label]); nothing happens when it is not held.
     *
     * @param header The header of the region.
     * @param label The label the region is open under.
     */
    public fun close(
        header: H,
        label: Label,
    ) {
        regions.remove(header to label)
    }

    /**
     * The test that tells whether a key has all its members inside one region visible to a read under [readLabel], or
     * null when no region is visible.
     *
     * A region is visible when it is open under [readLabel] or under a label that [ancestorsOf] gives for it. The
     * ancestors are read at most once, and only when some region is open under another label. The result is allocated
     * only when a region is visible. The test is false for a key with no member, and it keeps the regions visible when
     * it was built.
     *
     * @param K The type of the key tested.
     * @param readLabel The label of the read.
     * @param ancestorsOf The ancestors of a label.
     * @param membersOf The members a key references.
     * @return The test, or null when no open region is visible to [readLabel].
     */
    public inline fun <K> coverageFor(
        readLabel: Label,
        ancestorsOf: (Label) -> Sequence<Label>,
        noinline membersOf: (K) -> Collection<N>,
    ): ((K) -> Boolean)? {
        if (regions.isEmpty()) return null
        var inherited: Set<Label>? = null
        var visible: ArrayList<Set<N>>? = null
        for ((key, members) in regions) {
            if (key.second != readLabel) {
                val ancestors = inherited ?: ancestorsOf(readLabel).toHashSet().also { inherited = it }
                if (key.second !in ancestors) continue
            }
            (visible ?: ArrayList<Set<N>>().also { visible = it }).add(members)
        }
        return visible?.let { coversAny(it, membersOf) }
    }

    @PublishedApi
    internal fun <K> coversAny(
        visible: List<Set<N>>,
        membersOf: (K) -> Collection<N>,
    ): (K) -> Boolean =
        { key ->
            val members = membersOf(key)
            members.isNotEmpty() && visible.any { region -> members.all { it in region } }
        }
}
