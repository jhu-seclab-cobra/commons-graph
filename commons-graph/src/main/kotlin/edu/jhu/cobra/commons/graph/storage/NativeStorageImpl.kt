package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.value.IValue
import io.github.oshai.kotlinlogging.KotlinLogging
import java.util.Collections

// Design: docs/design-storage.md#nativestorageimpl

private val operationLogger = KotlinLogging.logger {}

/**
 * In-memory graph storage with auto-generated Int IDs.
 *
 * Expected O(1) insertion and lookup; removal scans matching ID buckets; property access scans its row.
 * Not thread-safe.
 * An adjacency query by node alone returns an unmodifiable view without copying the edge set.
 *
 * @constructor Creates a new empty storage instance.
 * @see NativeConcurStorageImpl
 */
@Suppress("TooManyFunctions")
public class NativeStorageImpl(
    projection: AdjacencyProjection? = null,
    override val tagGroup: (String) -> String = IDENTITY_TAG_GROUP,
) : ExactAdjacencyStorage {
    private val keptTypes = KeptTypes()
    override val origin: StorageOrigin = StorageOrigin(keptTypes)

    private val pairs = EdgePairIndex()
    private val tagAdjacency = TagAdjacencyIndex(tagGroup)
    private val exact = projection?.let(::ExactAdjacencyIndex)

    override val adjacencyProjection: AdjacencyProjection? get() = exact?.projection

    internal val indexedEdgeCount: Int get() = exact?.size ?: 0

    private var nodeCounter: Int = 0
    private var edgeCounter: Int = 0

    // Node property rows: each node holds its own names and values
    private val nodeRows = RowProperties()

    private val edgeRows = RowProperties()

    internal fun capturedNodeRow(id: Int): CapturedRow? = if (containsNode(id)) nodeRows.captured(id) else null

    internal fun capturedEdgeRow(id: Int): CapturedRow? = if (containsEdge(id)) edgeRows.captured(id) else null

    internal fun capturedNodeProperty(id: Int, name: String): CapturedProperty? = nodeRows.capturedProperty(id, name)

    internal fun capturedEdgeProperty(id: Int, name: String): CapturedProperty? = edgeRows.capturedProperty(id, name)

    internal fun nodeContent(id: Int, name: String): PropertyValue? = nodeRows.content(id, name)

    internal fun edgeContent(id: Int, name: String): PropertyValue? = edgeRows.content(id, name)

    internal fun addCapturedNode(properties: CapturedRow): Int = addNode(emptyMap()).also {
        nodeRows.setCaptured(it, properties)
    }

    internal fun addCapturedEdge(src: Int, dst: Int, tag: String, properties: CapturedRow): Int =
        addEdge(src, dst, tag, emptyMap()).also { edgeRows.setCaptured(it, properties) }

    // Edge endpoint index (edge ID -> src, dst, tag)
    private val edgeEndpoints = HashMap<Int, IStorage.EdgeStructure>()

    // Adjacency lists (also serve as node existence index via outEdges.keys)
    private val outEdges = HashMap<Int, MutableSet<Int>>()
    private val inEdges = HashMap<Int, MutableSet<Int>>()

    private val metaProperties = HashMap<String, IValue>()

    // ============================================================================
    // NODE OPERATIONS
    // ============================================================================

    override val nodeIDs: Set<Int>
        get() = Collections.unmodifiableSet(outEdges.keys)

    override fun containsNode(id: Int): Boolean = id in outEdges

    override fun addNode(properties: Map<String, IValue>): Int {
        val id = nodeCounter++
        outEdges[id] = LinkedHashSet()
        inEdges[id] = LinkedHashSet()
        nodeRows.set(id, properties)
        return id
    }

    override fun getNodeProperties(id: Int): Map<String, IValue> {
        if (id !in outEdges) throw EntityNotExistException(id.toString())
        return nodeRows.view(id)
    }

    override fun getNodeProperty(
        id: Int,
        name: String,
    ): IValue? {
        if (id !in outEdges) throw EntityNotExistException(id.toString())
        return nodeRows[id, name]
    }

    context(scope: GraphWrite<*>)
    override fun setNodeProperties(
        id: Int,
        properties: Map<String, IValue?>,
    ) {
        scope.checkWrite()
        if (id !in outEdges) throw EntityNotExistException(id.toString())
        exact?.validateChange(id, properties, ::getNodeProperty)
        keptTypes.endBefore(properties) { nodeRows[id, it] }
        nodeRows.set(id, properties)
    }

    context(scope: GraphWrite<*>)
    override fun deleteNode(id: Int) {
        scope.checkWrite()
        val outSet = outEdges[id] ?: throw EntityNotExistException(id.toString())
        val outEdgeIds = outSet.toList()
        val inEdgeIds = inEdges[id]?.toList() ?: emptyList()
        keptTypes.end()
        for (eid in outEdgeIds) deleteIncidentEdge(eid)
        for (eid in inEdgeIds) deleteIncidentEdge(eid)
        outEdges.remove(id)
        inEdges.remove(id)
        nodeRows.remove(id)
    }

    // ============================================================================
    // EDGE OPERATIONS
    // ============================================================================

    override val edgeIDs: Set<Int>
        get() = Collections.unmodifiableSet(edgeEndpoints.keys)

    override fun containsEdge(id: Int): Boolean = id in edgeEndpoints

    override fun addEdge(
        src: Int,
        dst: Int,
        tag: String,
        properties: Map<String, IValue>,
    ): Int {
        val srcOut = outEdges[src] ?: throw EntityNotExistException(src.toString())
        val dstIn = inEdges[dst] ?: throw EntityNotExistException(dst.toString())
        val projected = exact?.prepare(IStorage.EdgeStructure(src, dst, tag), ::getNodeProperty)
        val id = edgeCounter++
        val structure = IStorage.EdgeStructure(src, dst, tag)
        edgeEndpoints[id] = structure
        tagAdjacency.add(id, structure)
        pairs.add(id, structure)
        srcOut.add(id)
        dstIn.add(id)
        edgeRows.set(id, properties)
        exact?.record(id, projected)
        return id
    }

    override fun getEdgeStructure(id: Int): IStorage.EdgeStructure = edgeEndpoints[id] ?: throw EntityNotExistException(id.toString())

    override fun getEdgeProperties(id: Int): Map<String, IValue> {
        if (id !in edgeEndpoints) throw EntityNotExistException(id.toString())
        return edgeRows.view(id)
    }

    override fun getEdgeProperty(
        id: Int,
        name: String,
    ): IValue? {
        if (id !in edgeEndpoints) throw EntityNotExistException(id.toString())
        return edgeRows[id, name]
    }

    context(scope: GraphWrite<*>)
    override fun setEdgeProperties(
        id: Int,
        properties: Map<String, IValue?>,
    ) {
        scope.checkWrite()
        if (id !in edgeEndpoints) throw EntityNotExistException(id.toString())
        edgeRows.set(id, properties)
    }

    context(scope: GraphWrite<*>)
    override fun deleteEdge(id: Int) {
        scope.checkWrite()
        val edge = edgeEndpoints.remove(id) ?: throw EntityNotExistException(id.toString())
        tagAdjacency.remove(id, edge)
        pairs.remove(id, edge)
        exact?.remove(id)
        outEdges[edge.src]?.remove(id)
        inEdges[edge.dst]?.remove(id)
        edgeRows.remove(id)
    }

    private fun deleteIncidentEdge(eid: Int) {
        val edge = edgeEndpoints[eid] ?: return
        tagAdjacency.remove(eid, edge)
        pairs.remove(eid, edge)
        exact?.remove(eid)
        inEdges[edge.dst]?.remove(eid)
        outEdges[edge.src]?.remove(eid)
        edgeEndpoints.remove(eid)
        edgeRows.remove(eid)
    }

    // ============================================================================
    // ADJACENCY QUERIES
    // ============================================================================

    override fun getIncomingEdges(id: Int): Set<Int> {
        val edges = inEdges[id] ?: throw EntityNotExistException(id.toString())
        return Collections.unmodifiableSet(edges)
    }

    override fun getOutgoingEdges(id: Int): Set<Int> {
        val edges = outEdges[id] ?: throw EntityNotExistException(id.toString())
        return Collections.unmodifiableSet(edges)
    }

    override fun getExactOutgoingEdges(source: Int, kind: IValue, key: IValue): Set<Int> {
        if (!containsNode(source)) throw EntityNotExistException(source.toString())
        return checkNotNull(exact) { "No exact adjacency projection was configured" }.select(source, kind, key)
    }

    override fun getExactOutgoingEdges(source: Int, kinds: Set<IValue>, key: IValue): Set<Int> {
        if (!containsNode(source)) throw EntityNotExistException(source.toString())
        val index = checkNotNull(exact) { "No exact adjacency projection was configured" }
        return kinds.flatMapTo(LinkedHashSet()) { index.select(source, it, key) }
    }

    override fun attachExact(source: Int, target: Int, properties: Map<String, IValue>): Int {
        if (!containsNode(source)) throw EntityNotExistException(source.toString())
        if (!containsNode(target)) throw EntityNotExistException(target.toString())
        val index = checkNotNull(exact) { "No exact adjacency projection was configured" }
        val structure = IStorage.EdgeStructure(source, target, index.projection.edgeTag)
        val member = checkNotNull(index.prepare(structure, ::getNodeProperty))
        return index.existing(member) ?: addEdge(source, target, index.projection.edgeTag, properties)
    }

    internal fun visitGroup(id: Int, group: String, direction: EdgeDirection, visit: (Int) -> Boolean): Boolean {
        if (!containsNode(id)) throw EntityNotExistException(id.toString())
        return tagAdjacency.visitGroup(id, group, direction, visit)
    }

    override fun getIncomingEdges(id: Int, group: String): Set<Int> = run {
        if (!containsNode(id)) throw EntityNotExistException(id.toString())
        tagAdjacency.incoming(id, group)
    }

    override fun getOutgoingEdges(id: Int, group: String): Set<Int> = run {
        if (!containsNode(id)) throw EntityNotExistException(id.toString())
        tagAdjacency.outgoing(id, group)
    }

    override fun getIncomingEdges(id: Int, groups: Set<String>): Set<Int> = run {
        if (!containsNode(id)) throw EntityNotExistException(id.toString())
        tagAdjacency.incoming(id, groups)
    }

    override fun getOutgoingEdges(id: Int, groups: Set<String>): Set<Int> = run {
        if (!containsNode(id)) throw EntityNotExistException(id.toString())
        tagAdjacency.outgoing(id, groups)
    }

    override fun getEdges(src: Int, dst: Int, tag: String?): Set<Int> = run {
        pairs.snapshot(src, dst, tag)
    }

    override fun findEdge(src: Int, dst: Int): Int? = run { pairs.find(src, dst) }

    override fun findEdge(src: Int, dst: Int, tag: String): Int? = run {
        pairs.find(IStorage.EdgeStructure(src, dst, tag))
    }

    // ============================================================================
    // METADATA OPERATIONS
    // ============================================================================

    override val metaNames: Set<String>
        get() = metaProperties.keys

    override fun getMeta(name: String): IValue? = metaProperties[name]

    override fun setMeta(
        name: String,
        value: IValue?,
    ) {
        if (value == null) metaProperties.remove(name) else metaProperties[name] = value
    }

    // ============================================================================
    // LIFECYCLE
    // ============================================================================

    override fun flush() {
        // No buffered writes; mutations are applied immediately.
    }

    override fun clear() {
        val started = System.nanoTime()
        keptTypes.end()
        pairs.clear()
        tagAdjacency.clear()
        exact?.clear()
        outEdges.clear()
        inEdges.clear()
        edgeEndpoints.clear()
        edgeRows.clear()
        nodeRows.clear()
        metaProperties.clear()
        nodeCounter = 0
        edgeCounter = 0
        logCompletion(operationLogger, "clear", this, started)
    }

    override fun transferTo(target: IStorage): Map<Int, Int> {
        val started = System.nanoTime()
        // Copying into the iterated storage mutates it mid-iteration; reject up front.
        require(target !== this) { "Cannot transfer a storage into itself" }
        val nodeIdMap = HashMap<Int, Int>()
        for (nodeId in outEdges.keys) {
            val newId = target.addNode(getNodeProperties(nodeId))
            nodeIdMap[nodeId] = newId
        }
        for ((edgeId, ep) in edgeEndpoints) {
            val newSrc = nodeIdMap.getValue(ep.src)
            val newDst = nodeIdMap.getValue(ep.dst)
            target.addEdge(newSrc, newDst, ep.tag, getEdgeProperties(edgeId))
        }
        for (name in metaProperties.keys) {
            target.setMeta(name, metaProperties[name])
        }
        logCompletion(operationLogger, "transferTo", target, started)
        return nodeIdMap
    }
}
