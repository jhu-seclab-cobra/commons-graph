package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.FrozenLayerModificationException
import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.value.IValue
import io.github.oshai.kotlinlogging.KotlinLogging
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.locks.Lock
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.withLock

// Design: docs/design-storage.md#layeredstorageimpl

private val operationLogger = KotlinLogging.logger {}

/**
 * Multi-layer freeze-and-stack storage for phased analysis pipelines.
 *
 * Writes go to the active layer. Each [freeze] merges active and frozen data into a new frozen layer and resets
 * the active layer, keeping query depth at O(1).
 *
 * Query resolution:
 * - Properties: active nodes hold complete rows. A promoted frozen edge holds
 *   explicit property edits; unchanged names resolve through the frozen layer,
 *   and an explicit null masks a frozen name.
 * - Adjacency: returns the union of both layers.
 *
 * Deleting a frozen-layer edge — including one promoted into the active layer — records
 * a tombstone in the active layer: the edge reads as absent until [clearActiveLayer]
 * drops the tombstone, and [freeze] excludes it from the merged layer. Node deletion is
 * restricted to nodes that exist only in the active layer; deleting a frozen-layer node
 * throws [FrozenLayerModificationException].
 *
 * Reads reuse the current thread's exclusive hold on the storage lock or take its shared lock. Every
 * returned collection is a copy taken under the lock; later writes, [freeze], and
 * [clearActiveLayer] never change it.
 * [criticalSectionLock] is its write lock; revert listeners run while it is held. [clearActiveLayer] and [clear]
 * each notify one [RevertNotice] naming the removed, restored and structure-changed entities.
 *
 * @param frozenLayerFactory Factory for creating storage instances used as frozen layers.
 * @see FrozenLayerModificationException
 */
@Suppress("TooManyFunctions")
public class LayeredStorageImpl(
    projection: AdjacencyProjection?,
    propertyFamilies: EdgePropertyFamilies?,
    override val tagGroup: (String) -> String,
    private val frozenLayerFactory: () -> IStorage = { NativeStorageImpl(tagGroup = tagGroup) },
) : LayeredStorage {
    /** Constructs layered storage with the property keys registered in [schema] and no edge property families. */
    public constructor(
        schema: StorageSchema,
        projection: AdjacencyProjection? = null,
        tagGroup: (String) -> String = IDENTITY_TAG_GROUP,
    ) : this(projection, EdgePropertyFamilies.NONE, tagGroup) {
        registered = SchemaState(schema)
    }

    private var registered: SchemaState? = null
    internal val hasRegisteredSchema: Boolean get() = registered != null
    /** Constructs storage with no adjacency projection and no edge property families. */
    @JvmOverloads
    public constructor(frozenLayerFactory: () -> IStorage = { NativeStorageImpl() }) :
        this(projection = null, propertyFamilies = EdgePropertyFamilies.NONE, frozenLayerFactory = frozenLayerFactory)

    /** Constructs layered storage with an adjacency projection and no edge property families. */
    public constructor(projection: AdjacencyProjection?, frozenLayerFactory: () -> IStorage = { NativeStorageImpl() }) :
        this(projection, EdgePropertyFamilies.NONE, frozenLayerFactory)

    /** Constructs layered storage with a fixed property-family schema. */
    public constructor(propertyFamilies: EdgePropertyFamilies, frozenLayerFactory: () -> IStorage = { NativeStorageImpl() }) :
        this(projection = null, propertyFamilies = propertyFamilies, frozenLayerFactory = frozenLayerFactory)

    /** Constructs grouped storage; the function is fixed, pure and independent of edge properties. */
    public constructor(
        projection: AdjacencyProjection?,
        tagGroup: (String) -> String,
        frozenLayerFactory: () -> IStorage = { NativeStorageImpl(tagGroup = tagGroup) },
    ) : this(projection, EdgePropertyFamilies.NONE, tagGroup, frozenLayerFactory)

    /** Constructs storage with the default complete-tag grouping. */
    public constructor(
        projection: AdjacencyProjection?,
        propertyFamilies: EdgePropertyFamilies?,
        frozenLayerFactory: () -> IStorage = { NativeStorageImpl() },
    ) : this(projection, propertyFamilies, IDENTITY_TAG_GROUP, frozenLayerFactory)

    private val lock = ReentrantReadWriteLock()

    // The current writer already excludes every other writer, including across a compound graph operation.
    private inline fun <T> read(action: () -> T): T = if (lock.isWriteLockedByCurrentThread) action() else lock.readLock().withLock(action)

    override val criticalSectionLock: Lock get() = lock.writeLock()
    private val revertListeners = CopyOnWriteArrayList<RevertListener>()

    // Global ID counters (protected by write lock)
    private var nodeCounter: Int = 0
    private var edgeCounter: Int = 0

    private var boundFamilies = propertyFamilies
    override val propertyFamilies: EdgePropertyFamilies? get() = read { boundFamilies }

    override fun bindPropertyFamilies(families: EdgePropertyFamilies) {
        lock.writeLock().withLock {
            val bound = boundFamilies
            if (bound == null) boundFamilies = families
            else check(bound == families) { "Conflicting edge property family declaration" }
        }
    }

    private val layers = LayerStack(tagGroup) { boundFamilies }
    private val active = layers.active
    // Frozen factories may change encounter order. Active-only IDs follow every frozen rank.
    private val pairOrder = FrozenEdgeOrder()
    private val pairs = EdgePairIndex(order = pairOrder::rank)
    private val exact = projection?.let(::ExactAdjacencyIndex)

    override val adjacencyProjection: AdjacencyProjection? get() = exact?.projection

    internal val indexedEdgeCount: Int get() = read { exact?.size ?: 0 }

    // ============================================================================
    // LAYERED STORAGE API
    // ============================================================================

    override val layerCount: Int get() = read { if (layers.frozen != null) 2 else 1 }

    override fun freeze() {
        val started = System.nanoTime()
        lock.writeLock().withLock {
            val merged = FrozenLayer.merge(layers.frozen, active, frozenLayerFactory(), tagGroup)
            layers.frozen?.close()
            layers.frozen = merged
            active.clear()
            rebuildPairs(merged)
        }
        logCompletion(operationLogger, "freeze", this, started)
    }

    /**
     * Clears all data in the active layer while preserving the frozen layer.
     *
     * Removes all active-layer nodes, edges, properties, metadata, and tombstones.
     * The frozen layer and its ID mappings remain intact, so subsequent
     * reads still resolve against frozen data. The revert listeners receive one [RevertNotice]:
     * the active-only nodes and edges as removed; the promoted frozen nodes and edges, and the
     * tombstoned frozen edges, as restored; and the structures of the edges visible before.
     */
    context(scope: GraphWrite<*>)
    override fun clearActiveLayer(): Unit {
        scope.checkWrite()
        val started = System.nanoTime()
        lock.writeLock().withLock {
            val notice = activeLayerDropNotice(active, layers.frozen)
            active.clear()
            restorePairs(notice)
            restoreExactAdjacency(notice)
            notifyRevert(notice)
        }
        logCompletion(operationLogger, "clearActiveLayer", this, started)
    }

    override fun addRevertListener(listener: RevertListener) {
        revertListeners.add(listener)
    }

    private fun notifyRevert(notice: RevertNotice) {
        for (listener in revertListeners) listener.onRevert(notice)
    }

    // ============================================================================
    // NODE OPERATIONS
    // ============================================================================

    override val nodeIDs: Set<Int>
        get() = read { java.util.Set.copyOf(layers.nodeIds()) }

    override fun containsNode(id: Int): Boolean = read { layers.containsNode(id) }

    override fun addNode(properties: Map<String, IValue>): Int =
        lock.writeLock().withLock {
            val prepared = registered?.prepare(properties)
            val id = nodeCounter++
            active.addNode(id, if (prepared == null) properties else emptyMap())
            if (prepared != null) active.nodeRows.setCaptured(id, prepared.apply({ null }, state().symbols))
            id
        }

    override fun getNodeProperties(id: Int): Map<String, IValue> =
        read { java.util.Map.copyOf(layers.nodeProperties(id)) }

    override fun getNodeProperty(
        id: Int,
        name: String,
    ): IValue? = read { layers.nodeProperty(id, name) }

    context(scope: GraphWrite<*>)
    override fun setNodeProperties(
        id: Int,
        properties: Map<String, IValue?>,
    ): Unit {
        scope.checkWrite()
        lock.writeLock().withLock {
            if (!layers.containsNode(id)) throw EntityNotExistException(id.toString())
            val prepared = registered?.prepare(properties)
            exact?.validateChange(id, properties, layers::nodeProperty)
            layers.promoteNode(id)
            if (prepared == null) active.setNodeProperties(id, properties)
            else active.nodeRows.setCaptured(id, prepared.apply({ active.nodeRows.capturedProperty(id, it) },
                state().symbols))
        }
    }

    context(scope: GraphWrite<*>)
    override fun deleteNode(id: Int): Unit {
        scope.checkWrite()
        lock.writeLock().withLock {
            // A promoted node still exists in the frozen layer; deleting only the active
            // copy would resurrect the frozen one, so the frozen guard runs first.
            if (layers.frozen?.containsNode(id) == true) throw FrozenLayerModificationException(id.toString())
            if (!active.containsNode(id)) throw EntityNotExistException(id.toString())
            exact?.let { index ->
                (active.outEdges[id].orEmpty() + active.inEdges[id].orEmpty()).forEach(index::remove)
            }
            for (edge in active.outEdges[id].orEmpty() + active.inEdges[id].orEmpty())
                pairs.remove(edge, active.edgeEndpoints.getValue(edge))
            active.removeNode(id)
        }
    }

    // ============================================================================
    // EDGE OPERATIONS
    // ============================================================================

    override val edgeIDs: Set<Int>
        get() = read { java.util.Set.copyOf(layers.edgeIds()) }

    override fun containsEdge(id: Int): Boolean = read { layers.containsEdge(id) }

    override fun addEdge(
        src: Int,
        dst: Int,
        tag: String,
        properties: Map<String, IValue>,
    ): Int =
        lock.writeLock().withLock {
            val prepared = registered?.prepare(properties, tag)
            val projected = exact?.prepare(IStorage.EdgeStructure(src, dst, tag), layers::nodeProperty)
            layers.promoteNode(src)
            layers.promoteNode(dst)
            val id = edgeCounter++
            active.addEdge(id, IStorage.EdgeStructure(src, dst, tag), if (prepared == null) properties else emptyMap())
            if (prepared != null) active.setCapturedEdgeProperties(id, prepared.apply({ null }, state().symbols))
            pairs.add(id, layers.edgeStructure(id))
            exact?.record(id, projected)
            id
        }

    override fun getEdgeStructure(id: Int): IStorage.EdgeStructure = read { layers.edgeStructure(id) }

    override fun getEdgeProperties(id: Int): Map<String, IValue> =
        read { java.util.Map.copyOf(layers.edgeProperties(id)) }

    /** A copy of the edge's properties as [layer] holds them, read under one lock; null when [layer] has no row. */
    override fun getEdgeProperties(
        id: Int,
        layer: StorageLayer,
    ): Map<String, IValue>? = read { layers.edgeProperties(id, layer)?.toMap() }

    override fun getEdgeProperty(
        id: Int,
        name: String,
    ): IValue? = read { layers.edgeProperty(id, name) }

    /** Reads one property in the chosen layer without collecting the edge row. */
    override fun getEdgeProperty(
        id: Int,
        name: String,
        layer: StorageLayer,
    ): IValue? = read { layers.edgeProperty(id, name, layer) }

    override fun hasActiveEdgeProperty(id: Int, name: String): Boolean =
        read { active.containsEdge(id) && active.hasEdgeProperty(id, name) }

    context(scope: GraphWrite<*>)
    override fun setEdgeProperties(
        id: Int,
        properties: Map<String, IValue?>,
    ): Unit {
        scope.checkWrite()
        lock.writeLock().withLock {
            val prepared = registered?.prepare(properties, layers.edgeStructure(id).tag)
            promoteEdge(id)
            if (prepared == null) active.setEdgeProperties(id, properties)
            else active.setCapturedEdgeProperties(id, prepared.apply({ active.capturedEdgeProperty(id, it) },
                state().symbols))
        }
    }

    private fun promoteEdge(id: Int) {
        if (active.containsEdge(id)) return
        val structure = layers.edgeStructure(id)
        layers.promoteNode(structure.src)
        layers.promoteNode(structure.dst)
        active.addEdge(id, structure, emptyMap())
        active.promotedEdgeEdits[id] = HashMap()
    }

    private fun state(): SchemaState = checkNotNull(registered) { "Storage has no registered schema" }

    internal fun captureContents(properties: Map<String, IValue?>, tag: String?): Map<String, PropertyValue?> =
        lock.writeLock().withLock { state().captureContents(properties, tag) }

    internal fun validateContents(properties: Map<String, PropertyValue?>, tag: String?): Unit =
        lock.writeLock().withLock { state().prepareContents(properties, tag); Unit }

    internal fun nodeContents(id: Int): Map<String, PropertyValue> =
        read {
            state()
            layers.nodeContents(id)
        }

    internal fun nodeContent(
        id: Int,
        name: String,
    ): PropertyValue? =
        read {
            state()
            layers.nodeContent(id, name)
        }

    internal fun edgeContents(
        id: Int,
        layer: StorageLayer,
    ): Map<String, PropertyValue>? =
        read {
            state()
            layers.edgeContents(id, layer)
        }

    internal fun edgeContent(
        id: Int,
        name: String,
        layer: StorageLayer,
    ): PropertyValue? =
        read {
            state()
            layers.edgeContent(id, name, layer)
        }

    internal fun setNodeContents(id: Int, properties: Map<String, PropertyValue?>) = lock.writeLock().withLock {
        val state = state()
        val prepared = state.prepareContents(properties)
        if (!layers.containsNode(id)) throw EntityNotExistException(id.toString())
        val projection = adjacencyProjection
        if (projection != null) {
            val selected = properties.filterKeys { it == projection.kindProperty || it == projection.keyProperty }
            exact?.validateChange(id, selected.mapValues { it.value?.snapshot() }, layers::nodeProperty)
        }
        layers.promoteNode(id)
        active.nodeRows.setCaptured(id, prepared.apply({ active.nodeRows.capturedProperty(id, it) }, state.symbols))
    }

    internal fun setEdgeContents(id: Int, properties: Map<String, PropertyValue?>) = lock.writeLock().withLock {
        val state = state()
        val prepared = state.prepareContents(properties, layers.edgeStructure(id).tag)
        promoteEdge(id)
        active.setCapturedEdgeProperties(id, prepared.apply({ active.capturedEdgeProperty(id, it) }, state.symbols))
    }

    internal fun <T : Any> nodeField(
        id: Int,
        key: PropertyKey<T>,
    ): T? =
        read {
            state().schema.requireKey(key)
            key.value(layers.capturedNodeProperty(id, key.name))
        }

    internal fun <T : Any> edgeField(id: Int, key: PropertyKey<T>, layer: StorageLayer): T? =
        read {
            state().schema.requireKey(key)
            key.value(layers.capturedEdgeProperty(id, key.name, layer))
        }

    internal fun <T : Any> edgeCells(
        id: Int,
        key: IndexedPropertyKey<T>,
        layer: StorageLayer,
        lifetime: StorageScope,
    ): CellReader<T> =
        read {
            state().schema.requireKey(key)
            if (layer == StorageLayer.VISIBLE && !layers.containsEdge(id)) return@read CellReader(null, lifetime)
            val selectedLayer = if (layer == StorageLayer.VISIBLE) StorageLayer.ACTIVE else layer
            val selected = key.family(layers.capturedEdgeProperty(id, key.name, selectedLayer))
            val frozen =
                if (layer == StorageLayer.VISIBLE) {
                    key.family(layers.capturedEdgeProperty(id, key.name, StorageLayer.FROZEN))
                } else {
                    null
                }
            CellReader(selected ?: frozen, lifetime, if (selected == null) null else frozen)
        }

    internal fun <T : Any> setNodeField(id: Int, key: PropertyKey<T>, value: T?) = lock.writeLock().withLock {
        state().schema.requireKey(key)
        require(key !is IndexedPropertyKey<*>) { "Use cell access for ${key.name}" }
        val captured = value?.let(key::capture)
        if (!layers.containsNode(id)) throw EntityNotExistException(id.toString())
        val projection = adjacencyProjection
        if (key.name == projection?.kindProperty || key.name == projection?.keyProperty) {
            exact?.validateChange(id, mapOf(key.name to captured?.compatibility(key.name)), layers::nodeProperty)
        }
        layers.promoteNode(id)
        active.nodeRows.setCaptured(id, mapOf(key.name to captured))
    }

    internal fun <T : Any> setEdgeField(id: Int, key: PropertyKey<T>, value: T?) = lock.writeLock().withLock {
        state().schema.requireKey(key)
        require(key !is IndexedPropertyKey<*>) { "Use cell access for ${key.name}" }
        val captured = value?.let(key::capture)
        promoteEdge(id)
        active.setCapturedEdgeProperties(id, mapOf(key.name to captured))
    }

    internal fun <T : Any> setEdgeCell(
        id: Int,
        key: IndexedPropertyKey<T>,
        address: Pair<String, String>,
        value: T?,
    ) = lock.writeLock().withLock {
        val state = state()
        state.schema.requireKey(key)
        require(key.matches(key.name, layers.edgeStructure(id).tag)) { "Wrong edge tag for ${key.name}" }
        val captured = value?.let { key.capture(it).value }
        if (captured != null) key.indexedCodec.validate(address.first, address.second, captured)
        promoteEdge(id)
        val family = key.family(active.capturedEdgeProperty(id, key.name)) ?: CapturedFamily(key, state.symbols)
        family.set(address.first, address.second, captured, true)
        active.setCapturedEdgeProperties(id, mapOf(key.name to family))
    }

    context(scope: GraphWrite<*>)
    override fun deleteEdge(id: Int): Unit {
        scope.checkWrite()
        lock.writeLock().withLock {
            val frozenEdge = layers.containsFrozenEdge(id)
            if (!frozenEdge && !active.containsEdge(id)) throw EntityNotExistException(id.toString())
            pairs.remove(id, layers.edgeStructure(id))
            exact?.remove(id)
            active.removeEdge(id)
            // Dropping only the active copy of a promoted edge would resurrect the
            // frozen one; the tombstone masks it until a revert or freeze.
            if (frozenEdge) active.deletedEdgeIds.add(id)
        }
    }

    // ============================================================================
    // ADJACENCY QUERIES
    // ============================================================================

    internal fun visitGroup(id: Int, group: String, direction: EdgeDirection, visit: (Int) -> Boolean): Boolean =
        criticalSection {
            if (!layers.containsNode(id)) throw EntityNotExistException(id.toString())
            val frozen = layers.frozen
            val complete = frozen?.visitGroup(id, group, direction) { it in active.deletedEdgeIds || visit(it) }
            complete != false && active.tagAdjacency.visitGroup(id, group, direction) {
                frozen?.containsEdge(it) == true || visit(it)
            }
        }

    override fun getIncomingEdges(id: Int): Set<Int> =
        read {
            copyAdjacency(id, active.inEdges[id], layers.frozen?.incomingEdges(id)?.let(layers::withoutTombstones))
        }

    override fun getOutgoingEdges(id: Int): Set<Int> =
        read {
            copyAdjacency(id, active.outEdges[id], layers.frozen?.outgoingEdges(id)?.let(layers::withoutTombstones))
        }

    override fun getIncomingEdges(
        id: Int,
        group: String,
    ): Set<Int> =
        read {
            if (!layers.containsNode(id)) throw EntityNotExistException(id.toString())
            groupAdjacency(layers.frozen?.incomingEdges(id, group)?.let(layers::withoutTombstones)) {
                active.tagAdjacency.incomingInto(it, id, group)
            }
        }

    override fun getOutgoingEdges(
        id: Int,
        group: String,
    ): Set<Int> =
        read {
            if (!layers.containsNode(id)) throw EntityNotExistException(id.toString())
            groupAdjacency(layers.frozen?.outgoingEdges(id, group)?.let(layers::withoutTombstones)) {
                active.tagAdjacency.outgoingInto(it, id, group)
            }
        }

    override fun getIncomingEdges(
        id: Int,
        groups: Set<String>,
    ): Set<Int> =
        read {
            if (!layers.containsNode(id)) throw EntityNotExistException(id.toString())
            groupAdjacency(layers.frozen?.incomingEdges(id, groups)?.let(layers::withoutTombstones)) {
                active.tagAdjacency.incomingInto(it, id, groups)
            }
        }

    override fun getOutgoingEdges(
        id: Int,
        groups: Set<String>,
    ): Set<Int> =
        read {
            if (!layers.containsNode(id)) throw EntityNotExistException(id.toString())
            groupAdjacency(layers.frozen?.outgoingEdges(id, groups)?.let(layers::withoutTombstones)) {
                active.tagAdjacency.outgoingInto(it, id, groups)
            }
        }

    override fun getEdges(
        src: Int,
        dst: Int,
        tag: String?,
    ): Set<Int> =
        read {
            pairs.snapshot(src, dst, tag)
        }

    override fun findEdge(
        src: Int,
        dst: Int,
    ): Int? = read { pairs.find(src, dst) }

    override fun findEdge(
        src: Int,
        dst: Int,
        tag: String,
    ): Int? =
        read {
            pairs.find(IStorage.EdgeStructure(src, dst, tag))
        }

    // Freeze already visits all edges; build ranks once so scalar reads keep constant expected work.
    private fun rebuildPairs(frozen: FrozenLayer) {
        pairs.clear()
        pairOrder.reset(frozen.edgeIds.size)
        var rank = 0
        for (node in frozen.nodeIds) for (id in frozen.outgoingEdges(node).orEmpty()) {
            pairOrder.add(id, rank++)
            pairs.add(id, checkNotNull(frozen.edgeStructure(id)))
        }
    }

    private fun restorePairs(notice: RevertNotice) {
        for ((id, structure) in notice.edgeStructuresBefore) pairs.remove(id, structure)
        for (id in notice.restored.edges) if (layers.containsEdge(id)) pairs.add(id, layers.edgeStructure(id))
    }

    override fun getExactOutgoingEdges(source: Int, kind: IValue, key: IValue): Set<Int> =
        read {
            if (!layers.containsNode(source)) throw EntityNotExistException(source.toString())
            checkNotNull(exact) { "No exact adjacency projection was configured" }.select(source, kind, key)
        }

    override fun getExactOutgoingEdges(source: Int, kinds: Set<IValue>, key: IValue): Set<Int> =
        read {
            if (!layers.containsNode(source)) throw EntityNotExistException(source.toString())
            val index = checkNotNull(exact) { "No exact adjacency projection was configured" }
            kinds.flatMapTo(LinkedHashSet()) { index.select(source, it, key) }
        }

    override fun attachExact(source: Int, target: Int, properties: Map<String, IValue>): Int =
        lock.writeLock().withLock {
            if (!layers.containsNode(source)) throw EntityNotExistException(source.toString())
            if (!layers.containsNode(target)) throw EntityNotExistException(target.toString())
            val index = checkNotNull(exact) { "No exact adjacency projection was configured" }
            val structure = IStorage.EdgeStructure(source, target, index.projection.edgeTag)
            val member = checkNotNull(index.prepare(structure, layers::nodeProperty))
            index.existing(member) ?: addEdge(source, target, index.projection.edgeTag, properties)
        }

    private fun restoreExactAdjacency(notice: RevertNotice) {
        val index = exact ?: return
        (notice.removed.edges + notice.restored.edges).forEach(index::remove)
        for (id in notice.restored.edges) {
            if (layers.containsEdge(id)) index.record(id, index.prepare(layers.edgeStructure(id), layers::nodeProperty))
        }
    }

    private fun copyAdjacency(
        id: Int,
        activeEdges: Set<Int>?,
        frozenEdges: Set<Int>?,
    ): Set<Int> {
        if (activeEdges == null && frozenEdges == null) throw EntityNotExistException(id.toString())
        return groupAdjacency(frozenEdges) { result -> if (activeEdges != null) result.addAll(activeEdges) }
    }

    // The one result set of an adjacency read: the visible frozen IDs first, then the active IDs [addActive] appends
    // to the same set; an ID both layers hold keeps its frozen position.
    private inline fun groupAdjacency(
        frozenEdges: Set<Int>?,
        addActive: (MutableSet<Int>) -> Unit,
    ): Set<Int> {
        val result = LinkedHashSet<Int>()
        if (frozenEdges != null) result.addAll(frozenEdges)
        addActive(result)
        return java.util.Collections.unmodifiableSet(result)
    }

    // ============================================================================
    // METADATA OPERATIONS
    // ============================================================================

    override val metaNames: Set<String>
        get() = read { java.util.Set.copyOf(layers.metaNames()) }

    override fun getMeta(name: String): IValue? = read { layers.meta(name) }

    override fun setMeta(
        name: String,
        value: IValue?,
    ): Unit =
        lock.writeLock().withLock {
            if (value == null) {
                // Tombstone the name so a frozen-layer value does not resurface on reads.
                active.metaProperties.remove(name)
                active.deletedMetaNames.add(name)
            } else {
                active.deletedMetaNames.remove(name)
                active.metaProperties[name] = value
            }
        }

    // ============================================================================
    // LIFECYCLE
    // ============================================================================

    override fun clear(): Unit {
        val started = System.nanoTime()
        lock.writeLock().withLock {
            val removedEdges = layers.edgeIds().toSet()
            val notice =
                RevertNotice(
                    removed = StorageEntityIds(layers.nodeIds().toSet(), removedEdges),
                    restored = StorageEntityIds(emptySet(), emptySet()),
                    edgeStructuresBefore = removedEdges.associateWith(layers::edgeStructure),
                )
            layers.frozen?.close()
            layers.frozen = null
            active.clear()
            registered?.symbols?.clear()
            pairs.clear()
            pairOrder.clear()
            exact?.clear()
            nodeCounter = 0
            edgeCounter = 0
            notifyRevert(notice)
        }
        logCompletion(operationLogger, "clear", this, started)
    }

    override fun transferTo(target: IStorage): Map<Int, Int> {
        val started = System.nanoTime()
        // Copying into the iterated storage mutates it mid-iteration; reject up front.
        require(target !== this) { "Cannot transfer a storage into itself" }
        val transferred =
            read {
                val nodeIdMap = HashMap<Int, Int>()
                for (nodeId in layers.nodeIds()) {
                    nodeIdMap[nodeId] = target.addNode(layers.nodeProperties(nodeId))
                }
                for (edgeId in layers.edgeIds()) {
                    val structure = layers.edgeStructure(edgeId)
                    val newSrc = nodeIdMap.getValue(structure.src)
                    val newDst = nodeIdMap.getValue(structure.dst)
                    target.addEdge(newSrc, newDst, structure.tag, layers.edgeProperties(edgeId))
                }
                for (name in layers.metaNames()) {
                    target.setMeta(name, layers.meta(name))
                }
                nodeIdMap
            }
        logCompletion(operationLogger, "transferTo", target, started)
        return transferred
    }

    override fun close() {
        try {
            clear()
        } finally {
            revertListeners.clear()
        }
    }

    override fun flush() {
        // No buffered writes; mutations are applied immediately.
    }
}
