package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-storage-interpretation.md#supplied-reads

/**
 * A value read through the held buffers, with the buffers whose writes it came from.
 *
 * @property value The value a plain read of the view plus the held adds shows.
 * @property suppliers The buffers that wrote an entity this value reads: the buffer that added it, and each buffer
 *   that later changed or deleted it. A committed child is its own supplier, not the buffer that carries it.
 */
public data class Supplied<out T>(public val value: T, public val suppliers: Set<WriteBuffer>)

/**
 * The structure of edge [id] over [segments], in logical IDs; the receiver is the edge reads. [observe] receives each
 * segment the structure was read from.
 */
internal inline fun OverlayEntities.structureIn(
    id: Int,
    nodeIds: LogicalIds,
    base: IStorage,
    segments: List<Segment>,
    observe: (Segment) -> Unit,
): EdgeStructure {
    if (!containsIn(id, segments, observe)) throw EntityNotExistException(id)
    for (segment in segments.asReversed()) {
        val structure = segment.structures[id]
        if (structure != null) {
            observe(segment)
            return structure
        }
    }
    return base.getEdgeStructure(ids.baseOrThrow(id)).toLogical(nodeIds)
}

/**
 * The reads of a view that include the nodes and edges held buffers added and their changes to edges, with their
 * suppliers. A plain read of the view shows a held buffer's nodes and nothing else it wrote; a supplied read also
 * shows the edges it added and its changes to edges, and never its change to a node it did not add or its deletion of
 * an entity it did not add.
 *
 * @property stack The buffer stack whose held buffers the reads extend.
 * @property nodes The node reads.
 * @property edges The edge reads.
 * @property nodeIds Logical node IDs.
 * @property edgeIds Logical edge IDs.
 * @property base The underlying storage.
 */
public class SuppliedReads internal constructor(
    private val stack: BufferStack,
    private val nodes: OverlayEntities,
    private val edges: OverlayEntities,
    private val nodeIds: LogicalIds,
    private val edgeIds: LogicalIds,
    private val base: IStorage,
) {
    public fun containsEdge(id: Int): Supplied<Boolean> =
        supply { observe -> edges.containsIn(id, stack.points.suppliedRows(true, id), observe) }

    public fun edgeStructure(id: Int): Supplied<EdgeStructure> =
        supply { observe -> edges.structureIn(id, nodeIds, base, stack.points.suppliedRows(true, id), observe) }

    public fun incomingEdges(id: Int, groups: Set<String>? = null): Supplied<Set<Int>> =
        adjacent(id, groups, EdgeDirection.INCOMING)

    public fun outgoingEdges(id: Int, groups: Set<String>? = null): Supplied<Set<Int>> =
        adjacent(id, groups, EdgeDirection.OUTGOING)

    private fun adjacent(
        id: Int,
        groups: Set<String>?,
        direction: EdgeDirection,
    ): Supplied<Set<Int>> =
        supply { observe ->
            if (!nodes.containsIn(id, stack.points.suppliedRows(edge = false, id = id), observe)) {
                throw EntityNotExistException(id)
            }
            val stored = base.storedAdjacency(id, groups, direction, nodeIds, edgeIds)
            foldAdjacency(
                stored,
                groups,
                relations = { group -> stack.points.relationEffects.suppliedRelations(direction.key(id, group)) },
                order = Segment::suppliedOrder,
                observe = observe,
            )
        }

    public fun edgesBetween(
        src: Int,
        dst: Int,
        tag: String? = null,
    ): Supplied<Set<Int>> =
        base.criticalSection {
            supply { observe ->
                if (!nodes.containsIn(src, stack.points.suppliedRows(edge = false, id = src), observe) ||
                    !nodes.containsIn(dst, stack.points.suppliedRows(edge = false, id = dst), observe)
                ) {
                    return@supply emptySet()
                }
                val stored = base.storedEdgesBetween(src, dst, tag, nodeIds, edgeIds)
                val effects = stack.points.relationEffects.suppliedRelations(EdgeRelationKey(src, dst, tag))
                foldRelations(stored, effects, observe)
            }
        }

    public fun nodeContents(id: Int): Supplied<ContentMap> =
        supply { observe -> nodes.propertiesIn(id, stack.points.suppliedRows(false, id), observe) }

    public fun edgeContents(id: Int): Supplied<ContentMap> =
        supply { observe -> edges.propertiesIn(id, stack.points.suppliedRows(true, id), observe) }

    public fun exactOutgoing(source: Int, kinds: Set<IValue>, key: IValue): Supplied<Set<Int>> = supply { observe ->
        if (!nodes.containsIn(source, stack.points.suppliedRows(false, source), observe))
            throw EntityNotExistException(source)
        val exact = base as edu.jhu.cobra.commons.graph.storage.ExactAdjacencyReads
        val stored = nodeIds.baseOf(source)?.let { exact.getExactOutgoingEdges(it, kinds, key) }.orEmpty()
        val selected = kinds.map { stack.points.relationEffects.suppliedRelations(ExactRelationKey(source, it, key)) }
        foldExactRelations(edgeIds.logicalCopy(stored), selected, Segment::suppliedOrder, observe)
    }

}

/**
 * The edge reads of [SuppliedReads] as members of a storage, so a reader that holds only a graph's storage, the view
 * or a wrapper of it, reads the edges held buffers added and their changes to edges, with their suppliers.
 */
public interface SuppliedEdgeReads {
    /** The edges into node [id]. */
    public fun getSuppliedIncomingEdges(id: Int): Supplied<Set<Int>>

    /** The edges out of node [id]. */
    public fun getSuppliedOutgoingEdges(id: Int): Supplied<Set<Int>>

    /** The structure of edge [id], in logical node IDs. */
    public fun getSuppliedEdgeStructure(id: Int): Supplied<EdgeStructure>

    /** The admitted properties of edge [id] and their suppliers. */
    public fun getSuppliedEdgeContents(id: Int): Supplied<ContentMap>
}

/** The storage edge structure in logical node IDs. */
internal fun EdgeStructure.toLogical(nodeIds: LogicalIds) =
    EdgeStructure(nodeIds.logicalOf(src), nodeIds.logicalOf(dst), tag)

// Only the K selected bucket heads and their selected record heads participate in chronological merging.
// [result] holds the stored IDs; the fold owns it, applies the effects to it in place and returns it.
internal fun foldExactRelations(
    result: MutableSet<Int>,
    selected: List<Collection<RelationBlock>>,
    order: (Segment) -> Long,
    observe: (Segment) -> Unit,
): Set<Int> {
    val blocks = selected.map { it.iterator() }
    val heads = blocks.map { it.nextOrNull() }.toMutableList()
    while (true) {
        val first = heads.filterNotNull().minByOrNull { order(it.segment) } ?: break
        val same = heads.indices.filter { heads[it]?.segment?.relationIdentity === first.segment.relationIdentity }
        val records = same.map { checkNotNull(heads[it]).records }
        foldExactSegment(result, first.segment, records, observe)
        for (index in same) heads[index] = blocks[index].nextOrNull()
    }
    return result
}

private fun foldExactSegment(
    result: MutableSet<Int>,
    segment: Segment,
    records: List<Set<Int>>,
    observe: (Segment) -> Unit,
) {
    for (id in orderedRecords(segment, records)) if (id in segment.edges.added) {
        result += id
        observe(segment)
    }
    for (id in orderedRecords(segment, records))
        if (id in segment.edges.deleted && result.remove(id)) observe(segment)
}

private fun orderedRecords(segment: Segment, records: List<Set<Int>>): Sequence<Int> = sequence {
    val iterators = records.map { it.iterator() }
    val heads = arrayOfNulls<Int>(iterators.size)
    for (index in heads.indices) heads[index] = iterators[index].nextOrNull()
    while (true) {
        val index = leastHead(heads) { segment.relationMembership.getValue(it).ordinal }
        if (index < 0) break
        yield(checkNotNull(heads[index]))
        heads[index] = iterators[index].nextOrNull()
    }
}

private fun <T> Iterator<T>.nextOrNull(): T? = if (hasNext()) next() else null

// Selected additions precede effective deletions in each chronological block, including canceled pairs.
// [result] holds the stored IDs; the fold owns it, applies the effects to it in place and returns it.
internal inline fun foldRelations(
    result: MutableSet<Int>,
    effects: Collection<RelationBlock>,
    observe: (Segment) -> Unit,
): Set<Int> {
    for (block in effects) {
        val segment = block.segment
        for (id in block.records) if (id in segment.edges.added) {
            result += id
            observe(segment)
        }
        for (id in block.records) if (id in segment.edges.deleted && result.remove(id)) observe(segment)
    }
    return result
}

private inline fun <T> supply(read: ((Segment) -> Unit) -> T): Supplied<T> {
    val suppliers = LinkedHashSet<WriteBuffer>()
    val value = read { segment -> suppliers += segment.owner }
    return Supplied(value, suppliers)
}
