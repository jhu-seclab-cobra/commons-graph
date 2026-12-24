package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-retirement.md#retirementroots

// A serial-operation root source; its iterator denotes the complete collection of node roots.
internal class RetirementRoots(
    val excluded: Set<Segment>,
    val explicit: Set<Int>,
    val outside: Set<Int>,
    val edges: Set<Int>,
) : AbstractCollection<Int>() {
    override val size: Int get() = iterator().asSequence().count()
    override fun iterator(): Iterator<Int> = (explicit.asSequence() + outside.asSequence()).distinct().iterator()
    override fun contains(element: Int): Boolean = element in explicit || element in outside
}

// Set operations remain exact for selectors that ask to enumerate; ordinary membership never materializes a union.
internal class RetainedAllocations(private val sets: List<Set<Int>>) : AbstractSet<Int>() {
    override val size: Int get() = iterator().asSequence().count()
    override fun contains(element: Int): Boolean = sets.any { element in it }
    override fun iterator(): Iterator<Int> = sets.asSequence().flatMap { it.asSequence() }.distinct().iterator()
}
