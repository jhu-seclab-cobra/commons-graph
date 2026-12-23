package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException

// Plain relation reads share the existing membership buckets and ID translations; this helper owns no index.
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
            val stored =
                when {
                    storedId == null -> emptySet()
                    direction == EdgeDirection.INCOMING -> edgeIds.logicalSet(base.getIncomingEdges(storedId, group))
                    else -> edgeIds.logicalSet(base.getOutgoingEdges(storedId, group))
                }
            foldRelations(stored, points.relationEffects.relations(direction.key(id, group))) {}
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
        foldRelations(emptySet(), points.relationEffects.relations(EdgeRelationKey(src, dst, tag))) {}.firstOrNull()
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

// The same physical pair selection serves plain and supplied projections.
internal fun IStorage.storedEdgesBetween(
    src: Int,
    dst: Int,
    tag: String?,
    nodeIds: LogicalIds,
    edgeIds: LogicalIds,
): Set<Int> {
    val source = nodeIds.baseOf(src)
    val target = nodeIds.baseOf(dst)
    return if (source == null || target == null) emptySet() else edgeIds.logicalSet(getEdges(source, target, tag))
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

// Plain and supplied reads translate the same physical adjacency into logical edge IDs.
internal fun IStorage.storedAdjacency(
    id: Int,
    groups: Set<String>?,
    direction: EdgeDirection,
    nodeIds: LogicalIds,
    edgeIds: LogicalIds,
): Set<Int> {
    val storedId = nodeIds.baseOf(id) ?: return emptySet()
    val stored =
        when (direction) {
            EdgeDirection.INCOMING ->
                if (groups == null) getIncomingEdges(storedId) else getIncomingEdges(storedId, groups)
            EdgeDirection.OUTGOING ->
                if (groups == null) getOutgoingEdges(storedId) else getOutgoingEdges(storedId, groups)
        }
    return edgeIds.logicalSet(stored)
}

// Each view supplies its buckets and segment order. Both fold the same selected edge effects.
internal inline fun foldAdjacency(
    stored: Set<Int>,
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
