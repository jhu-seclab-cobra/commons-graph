package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException

// Design: docs/design-storage-interpretation.md#logical-ids

/**
 * Logical IDs of one entity kind. An entity of the underlying storage keeps its storage ID; an entity a buffer adds
 * takes a negative ID that stays its ID after publication, so a cache keyed by storage ID never sees it change.
 */
internal class LogicalIds {
    private var next = -1
    private val toBase = HashMap<Int, Int>()
    private val toLogical = HashMap<Int, Int>()

    val isIdentity: Boolean get() = toBase.isEmpty()

    fun allocate(): Int = next--

    // The storage ID of [logical]; null for an unpublished buffer entity or a storage ID a published entity hides.
    fun baseOf(logical: Int): Int? = if (logical < 0) toBase[logical] else logical.takeUnless { it in toLogical }

    fun baseOrThrow(logical: Int): Int = baseOf(logical) ?: throw EntityNotExistException(logical)

    fun logicalOf(base: Int): Int = toLogical[base] ?: base

    fun logicalSet(baseIds: Set<Int>): Set<Int> =
        if (isIdentity) baseIds else baseIds.mapTo(LinkedHashSet(), ::logicalOf)

    // A new set of the logical IDs of [baseIds] in their order; the caller owns it and applies its effects in place.
    fun logicalCopy(baseIds: Set<Int>): MutableSet<Int> =
        if (isIdentity) LinkedHashSet(baseIds) else baseIds.mapTo(LinkedHashSet(), ::logicalOf)

    fun bind(
        logical: Int,
        base: Int,
    ) {
        toBase[logical] = base
        toLogical[base] = logical
    }

    // Drops the bindings of storage entities that are no longer present.
    fun forgetAbsent(isPresent: (Int) -> Boolean) {
        for (base in toLogical.keys.filterNot(isPresent)) toLogical.remove(base)?.let(toBase::remove)
    }
}
