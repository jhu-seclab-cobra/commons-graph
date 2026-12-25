package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException

// Design: docs/design-storage-points.md#relation-selection

// Plain relation reads use the membership buckets of the point index and the ID translations; no index of their own.
internal class RelationReads(
    private val base: IStorage,
    private val nodeIds: LogicalIds,
    private val edgeIds: LogicalIds,
    private val nodes: OverlayEntities,
    private val points: EntityPointIndex,
) {
    fun incoming(
        id: Int,
        groups: Set<String>? = null,
    ): Set<Int> = adjacent(id, groups, EdgeDirection.INCOMING)

    fun outgoing(
        id: Int,
        groups: Set<String>? = null,
    ): Set<Int> = adjacent(id, groups, EdgeDirection.OUTGOING)

    fun incoming(
        id: Int,
        group: String,
    ): Set<Int> = adjacent(id, group, EdgeDirection.INCOMING)

    fun outgoing(
        id: Int,
        group: String,
    ): Set<Int> = adjacent(id, group, EdgeDirection.OUTGOING)

    private fun adjacent(
        id: Int,
        groups: Set<String>?,
        direction: EdgeDirection,
    ): Set<Int> =
        base.criticalSection {
            if (!nodes.contains(id)) throw EntityNotExistException(id)
            val stored = base.storedAdjacency(id, groups, direction, nodeIds, edgeIds)
            foldAdjacency(
                stored,
                groups,
                relations = { group -> points.relationEffects.relations(direction.key(id, group)) },
                order = Segment::pointOrder,
                observe = {},
            )
        }

    // One group has one bucket of effects in segment order, so its read needs neither the merge of several stored
    // groups nor the chronological merge of several buckets; the result equals the read of the singleton group set.
    private fun adjacent(
        id: Int,
        group: String,
        direction: EdgeDirection,
    ): Set<Int> =
        base.criticalSection {
            if (!nodes.contains(id)) throw EntityNotExistException(id)
            val storedId = nodeIds.baseOf(id)
            val stored: MutableSet<Int> =
                when {
                    storedId == null -> LinkedHashSet()
                    direction == EdgeDirection.INCOMING -> edgeIds.logicalCopy(base.getIncomingEdges(storedId, group))
                    else -> edgeIds.logicalCopy(base.getOutgoingEdges(storedId, group))
                }
            foldRelations(stored, points.relationEffects.relations(direction.key(id, group))) {}
        }

    fun visitGroup(id: Int, group: String, direction: EdgeDirection, visit: (Int) -> Boolean): Boolean {
        if (!nodes.contains(id)) throw EntityNotExistException(id)
        val effects = points.relationEffects.relations(direction.key(id, group))
        fun visible(edge: Int): Boolean =
            effects.isEmpty() || points.segment(edge = true, id = edge, name = null)?.edges?.presence(edge) != false

        val stored = nodeIds.baseOf(id)
        if (stored != null && !base.visitGroup(stored, group, direction) {
                val logical = edgeIds.logicalOf(it)
                !visible(logical) || visit(logical)
            }
        ) return false
        for (block in effects) {
            for (edge in block.records) {
                if (edge in block.segment.edges.added && visible(edge) && !visit(edge)) return false
            }
        }
        return true
    }

    // Re-read the physical first row every time; only a deleted first row needs the O(M) matching snapshot.
    fun find(src: Int, dst: Int, tag: String? = null): Int? = base.criticalSection {
        if (!nodes.contains(src) || !nodes.contains(dst)) return@criticalSection null
        val source = nodeIds.baseOf(src)
        val target = nodeIds.baseOf(dst)
        val first = if (source == null || target == null) null
            else if (tag == null) base.findEdge(source, target) else base.findEdge(source, target, tag)
        if (first != null) {
            val logical = edgeIds.logicalOf(first)
            val presence = points.segment(edge = true, id = logical, name = null)?.edges?.presence(logical)
            if (presence != false) return@criticalSection logical
            return@criticalSection between(src, dst, tag).firstOrNull()
        }
        foldRelations(LinkedHashSet(), points.relationEffects.relations(EdgeRelationKey(src, dst, tag))) {}.firstOrNull()
    }

    fun between(
        src: Int,
        dst: Int,
        tag: String?,
    ): Set<Int> =
        base.criticalSection {
            if (!nodes.contains(src) || !nodes.contains(dst)) return@criticalSection emptySet()
            foldRelations(
                base.storedEdgesBetween(src, dst, tag, nodeIds, edgeIds),
                points.relationEffects.relations(EdgeRelationKey(src, dst, tag)),
            ) {}
        }
}

// The same physical pair selection serves plain and supplied projections. The result is a new set the caller owns:
// the one copy of the stored IDs, translated in the same pass, to which the fold applies the buffered effects.
internal fun IStorage.storedEdgesBetween(
    src: Int,
    dst: Int,
    tag: String?,
    nodeIds: LogicalIds,
    edgeIds: LogicalIds,
): MutableSet<Int> {
    val source = nodeIds.baseOf(src)
    val target = nodeIds.baseOf(dst)
    return if (source == null || target == null) LinkedHashSet() else edgeIds.logicalCopy(getEdges(source, target, tag))
}

// The caller holds the Graph guard. A decorator with its own selection rules keeps its complete read.
internal fun IStorage.visitGroup(id: Int, group: String, direction: EdgeDirection, visit: (Int) -> Boolean): Boolean =
    when (this) {
        is NativeStorageImpl -> visitGroup(id, group, direction, visit)
        is NativeConcurStorageImpl -> visitGroup(id, group, direction, visit)
        is LayeredStorageImpl -> visitGroup(id, group, direction, visit)
        is StorageAccess -> visitGroup(id, group, direction, visit)
        is InterpretationStorage -> visitGroup(id, group, direction, visit)
        else -> when (direction) {
            EdgeDirection.INCOMING -> getIncomingEdges(id, group).all(visit)
            EdgeDirection.OUTGOING -> getOutgoingEdges(id, group).all(visit)
        }
    }

internal enum class EdgeDirection {
    INCOMING,
    OUTGOING,
    ;

    fun key(
        id: Int,
        group: String?,
    ): RelationKey =
        when (this) {
            INCOMING -> IncomingRelationKey(id, group)
            OUTGOING -> OutgoingRelationKey(id, group)
        }
}

// Plain and supplied reads translate the same physical adjacency into logical edge IDs, in a new set the caller owns.
internal fun IStorage.storedAdjacency(
    id: Int,
    groups: Set<String>?,
    direction: EdgeDirection,
    nodeIds: LogicalIds,
    edgeIds: LogicalIds,
): MutableSet<Int> {
    val storedId = nodeIds.baseOf(id) ?: return LinkedHashSet()
    val stored =
        when (direction) {
            EdgeDirection.INCOMING ->
                if (groups == null) getIncomingEdges(storedId) else getIncomingEdges(storedId, groups)
            EdgeDirection.OUTGOING ->
                if (groups == null) getOutgoingEdges(storedId) else getOutgoingEdges(storedId, groups)
        }
    return edgeIds.logicalCopy(stored)
}

// Each view supplies its buckets and segment order. Both fold the same selected edge effects into [stored], the
// caller's own copy of the stored IDs.
internal inline fun foldAdjacency(
    stored: MutableSet<Int>,
    groups: Set<String>?,
    relations: (String?) -> Collection<RelationBlock>,
    noinline order: (Segment) -> Long,
    noinline observe: (Segment) -> Unit,
): Set<Int> =
    if (groups == null) {
        foldRelations(stored, relations(null), observe)
    } else {
        foldExactRelations(stored, groups.map(relations), order, observe)
    }
