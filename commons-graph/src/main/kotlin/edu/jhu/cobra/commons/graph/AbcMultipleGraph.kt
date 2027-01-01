package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.poset.LabelEdgeIndex
import edu.jhu.cobra.commons.graph.storage.ContentStorage
import edu.jhu.cobra.commons.graph.storage.EdgeDirection
import edu.jhu.cobra.commons.graph.storage.IRevertibleStorage
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.PropertyKey
import edu.jhu.cobra.commons.graph.storage.criticalSection
import edu.jhu.cobra.commons.graph.storage.textPropertyKey
import edu.jhu.cobra.commons.graph.storage.visitGroup
import edu.jhu.cobra.commons.value.strVal
import java.util.Collections

// Design: docs/design-graph.md#abcmultiplegraph

/**
 * Abstract directed multi-graph: several edges, one per tag, may join a pair of nodes in one direction.
 *
 * Node IDs are user-provided strings. An edge ID is the text "$src-$tag-$dst". A subclass narrows enumerated edge
 * visibility only through [isEdgeVisible]; overriding a whole-adjacency query does not hide edges.
 *
 * Every public operation runs inside [criticalSection] on [storage], serializing compound sequences against
 * concurrent callers of the same storage instance. Sequence-returning members materialize their results inside that
 * critical section, trading lazy evaluation for a consistent snapshot.
 *
 * @param storage Storage shared by all operations on this graph.
 * @param graphId Owner mark used to restore this graph's rows.
 * @param importedNodeOrder Optional imported storage IDs. Remaining owned rows follow in storage order.
 * @param N The type of nodes in the graph, must extend [AbcNode].
 * @param E The type of edges in the graph, must extend [AbcEdge].
 */
@Suppress("TooManyFunctions")
public abstract class AbcMultipleGraph<N : AbcNode, E : AbcEdge>(
    storage: IStorage,
    public val graphId: String,
    importedNodeOrder: List<Int>? = null,
) :
    IGraph<N, E>,
    GraphMergeLaws {
    public companion object {
        internal const val PROP_NODE_ID = "__nid__"
        internal const val PROP_OWNERS = "__owners__"

        /** Schema key for a Node ID shared by all Graphs on the same Storage. */
        public val nodeIdKey: PropertyKey<NodeID> = textPropertyKey(PROP_NODE_ID)

        /** Names omitted from the user properties of a Node. */
        public val RESERVED_NODE_PROPS: Set<String> = Collections.unmodifiableSet(setOf(PROP_NODE_ID, PROP_OWNERS))
    }

    /** Subclasses may expose the same storage with a more specific type. */
    public open val storage: IStorage = storage

    private val owners = NodeOwners(storage, graphId)

    private val labels = lazy { LabelEdgeIndex<E>() }

    /** Per-graph carrier index for label operations, created only on first use. */
    public val labelIndex: LabelEdgeIndex<E>
        get() = withCache { labels.value }

    // Use constructor arguments until subclass properties are initialized. Factories run only on later lookups.
    private val cache = storage.criticalSection {
        val created = GraphEntityCache<N, E>(
            storage, ::newNodeObj, ::newEdgeObj,
            preserveNodeOrder = importedNodeOrder != null,
            isOwned = owners::holds,
        )
        if (importedNodeOrder == null) {
            rebuild(created, storage)
        } else {
            rebuildInNodeOrder(created, storage, importedNodeOrder)
        }
        (storage as? IRevertibleStorage)?.addRevertListener(created)
        created
    }

    private fun rebuild(created: GraphEntityCache<N, E>, storage: IStorage) {
        for (row in storage.nodeIDs) created.registerRestored(row)
    }

    private fun rebuildInNodeOrder(created: GraphEntityCache<N, E>, storage: IStorage, order: List<Int>) {
        for (row in order) created.registerRestored(row)
        for (row in storage.nodeIDs) {
            if (!created.containsStorageId(row)) created.registerRestored(row)
        }
    }

    override val nodeIDs: Set<NodeID>
        get() = withCache { cache.nodeIds.toSet() }

    protected abstract fun newNodeObj(): N

    protected abstract fun newEdgeObj(): E

    /**
     * Whether [edge] belongs to this graph's enumerated view; the default accepts every edge.
     *
     * Override this declaration to narrow full/grouped adjacency, all-edge reads, restored-edge resolution
     * and simple-pair duplicate checks. Whole-adjacency overrides do not declare visibility.
     * This classification must be side-effect-free, read only fixed edge fields and never traverse adjacency.
     * Both endpoints are registered before it is called, inside the existing storage critical section.
     *
     * @param edge A bound edge of the shared storage.
     * @return True when this graph's enumerated view includes the edge.
     */
    protected open fun isEdgeVisible(edge: E): Boolean = true

    /**
     * Called once at the next cache access for the pending restored Edge [ids] that still exist.
     * The registry and any built label index are current inside the Storage critical section.
     * A graph that derives state from edge properties repairs it here. The default does nothing.
     */
    protected open fun onRestoredEdges(ids: Set<Int>) {}

    /** The visible edge under [storageId] with both endpoints registered, or null. */
    protected fun edgeByStorageId(storageId: Int): E? = withCache { resolveVisibleEdge(storageId) }

    private fun resolveVisibleEdge(storageId: Int): E? = cache.registeredEdge(storageId)?.takeIf(::isEdgeVisible)

    private inline fun <R> withCache(action: () -> R): R = storage.criticalSection {
        restorePendingEdges()
        action()
    }

    private fun restorePendingEdges() {
        val pending = cache.takeRestoredEdges() ?: return
        val view = (storage as? ContentStorage)?.interpretation
        if (view != null && view.holdingReady) {
            view.restorePendingEdges(pending, ::applyRestoredEdges)
        } else {
            pending.removeIf { !storage.containsEdge(it) }
            applyRestoredEdges(pending)
        }
    }

    private fun applyRestoredEdges(affected: Set<Int>) {
        if (affected.isEmpty()) return
        if (labels.isInitialized()) labels.value.restoreEdges(storage, affected, ::resolveVisibleEdge)
        onRestoredEdges(affected)
    }

    private fun findEdge(
        src: NodeID,
        dst: NodeID,
        tag: String,
    ): Int? {
        val srcEntry = cache.entryOf(src) ?: return null
        val dstEntry = cache.entryOf(dst) ?: return null
        return storage.findEdge(srcEntry.storageId, dstEntry.storageId, tag)
    }

    // region Node operations

    // A node ID enters the graph as its canonical text, so the registry key, the stored ID and AbcNode.id agree.
    override fun addNode(withID: NodeID): N =
        withCache {
            val stored = withID.strVal
            if (cache.entryOfCanonical(stored.core) != null) throw EntityAlreadyExistException(withID)
            val storageId = storage.addNode(mapOf(PROP_NODE_ID to stored, PROP_OWNERS to owners.initial()))
            cache.node(cache.register(stored.core, storageId))
        }

    private fun registeredNode(from: NodeIdentity, id: NodeID, row: Int): N? {
        require(from.origin === storage.origin) { "Node $id belongs to another storage" }
        val entry = cache.entryOfCanonical(id) ?: return null
        require(entry.storageId == row) { "Node $id is not registered at row $row" }
        return cache.node(entry)
    }

    context(scope: GraphWrite<*>)
    private fun registerClaim(from: NodeIdentity, id: NodeID, row: Int): N {
        if (!storage.containsNode(row)) throw EntityNotExistException(row)
        // Only a bound node guarantees that its ID came from the row.
        require(from is AbcNode || storage.lookupNodeId(row) == id) { "Node $id does not exist at row $row" }
        owners.mark(row)
        return cache.node(cache.register(id, row))
    }

    /**
     * Registers [from] on its existing row and returns the bound Node.
     * A first claim checks row existence once for a bound Node or a bare identity. A repeat makes no Storage reads.
     *
     * @throws IllegalArgumentException if the identity names another Storage, ID or registered row.
     * @throws EntityNotExistException with the requested row number if the row is missing on first registration.
     */
    context(scope: GraphWrite<*>)
    override fun claimNode(from: NodeIdentity): N {
        scope.checkWrite()
        return withCache {
            val id = canonicalId(from.id)
            val row = from.storageId
            registeredNode(from, id, row) ?: registerClaim(from, id, row)
        }
    }

    /**
     * Claims [from] and sets [typeProperty] to [type] on first registration.
     * Like [claimNode], a first claim checks row existence once for a bound Node or a bare identity.
     * A repeat reads only the type, with no existence query or write.
     * The check and claim share the Storage lock on thread-safe Storage.
     *
     * @throws IllegalArgumentException if the identity names another storage, ID or registered row.
     * @throws EntityNotExistException if the source row is missing on first registration.
     * @throws GraphStructureException if the registered Node carries a different type.
     */
    context(scope: GraphWrite<*>)
    public fun <T : IEntity.Type> claimTyped(
        from: NodeIdentity,
        type: T,
        typeProperty: TypeProperty<N, T>,
    ): N {
        scope.checkWrite()
        return withCache {
            val id = canonicalId(from.id)
            val row = from.storageId
            val node = registeredNode(from, id, row)
            if (node == null) {
                registerClaim(from, id, row).also { typeProperty.set(it, type) }
            } else {
                val claimed = typeProperty.get(node)
                if (claimed != type) {
                    val message = "$graphId node ${node.id} has type $claimed, expected $type"
                    throw GraphStructureException(graphId, node.id, message)
                }
                node
            }
        }
    }

    override fun getNode(whoseID: NodeID): N? =
        withCache {
            val entry = cache.entryOf(whoseID) ?: return@withCache null
            cache.node(entry)
        }

    override fun readNode(from: NodeIdentity): N =
        withCache {
            val id = canonicalId(from.id)
            val row = from.storageId
            registeredNode(from, id, row)?.let { return@withCache it }
            require(storage.hasNodeAt(row) { id }) {
                "Node $id does not exist at row $row"
            }
            // No revert notice reaches an object outside the cache, so it keeps no type.
            newNodeObj().also {
                it.bind(storage, row, id)
                it.keepNoType()
            }
        }

    override fun containNode(whoseID: NodeID): Boolean = withCache { cache.containsNode(whoseID) }

    override fun resolveNodeId(storageId: Int): NodeID? = withCache { cache.resolveNodeId(storageId) }

    context(scope: GraphWrite<*>)
    override fun delNode(whoseID: NodeID): Unit {
        scope.checkWrite()
        withCache {
            val entry = cache.entryOf(whoseID) ?: return@withCache
            val allEdges =
                (storage.getIncomingEdges(entry.storageId) + storage.getOutgoingEdges(entry.storageId)).toList()
            for (edgeIntId in allEdges) {
                cache.evictEdge(edgeIntId)
                storage.deleteEdge(edgeIntId)
            }
            cache.removeNode(entry)
            storage.deleteNode(entry.storageId)
        }
    }

    override fun getAllNodes(doSatisfy: (N) -> Boolean): Sequence<N> =
        withCache {
            cache.entries
                .map { cache.node(it) }
                .filter(doSatisfy)
                .asSequence()
        }

    // endregion

    // region Edge operations

    override fun addEdge(
        src: NodeID,
        dst: NodeID,
        tag: String,
    ): E =
        withCache {
            val srcEntry = cache.entryOf(src) ?: throw EntityNotExistException(src)
            val dstEntry = cache.entryOf(dst) ?: throw EntityNotExistException(dst)
            if (findEdge(src, dst, tag) != null) throw EntityAlreadyExistException("$src-$tag-$dst")
            val storageId = storage.addEdge(srcEntry.storageId, dstEntry.storageId, tag, emptyMap())
            cache.edge(storageId)
        }

    override fun getEdge(
        src: NodeID,
        dst: NodeID,
        tag: String,
    ): E? =
        withCache {
            if (!cache.containsNode(src)) return@withCache null
            if (!cache.containsNode(dst)) return@withCache null
            val storageId = findEdge(src, dst, tag) ?: return@withCache null
            cache.edge(storageId)
        }

    override fun containEdge(
        src: NodeID,
        dst: NodeID,
        tag: String,
    ): Boolean =
        withCache {
            if (!cache.containsNode(src)) return@withCache false
            if (!cache.containsNode(dst)) return@withCache false
            findEdge(src, dst, tag) != null
        }

    context(scope: GraphWrite<*>)
    override fun delEdge(
        src: NodeID,
        dst: NodeID,
        tag: String,
    ): Unit {
        scope.checkWrite()
        withCache {
            if (!cache.containsNode(src)) return@withCache
            if (!cache.containsNode(dst)) return@withCache
            val storageId = findEdge(src, dst, tag) ?: return@withCache
            cache.evictEdge(storageId)
            storage.deleteEdge(storageId)
        }
    }

    override fun getAllEdges(doSatisfy: (E) -> Boolean): Sequence<E> =
        withCache {
            storage.edgeIDs.mapNotNull(::resolveVisibleEdge).filter(doSatisfy).asSequence()
        }

    // endregion

    // region Graph structure queries

    override fun getOutgoingEdges(of: NodeID): Sequence<E> = withCache {
        val entry = cache.entryOf(of) ?: return@withCache emptySequence()
        storage.getOutgoingEdges(entry.storageId).mapNotNull(::resolveVisibleEdge).asSequence()
    }

    override fun getIncomingEdges(of: NodeID): Sequence<E> = withCache {
        val entry = cache.entryOf(of) ?: return@withCache emptySequence()
        storage.getIncomingEdges(entry.storageId).mapNotNull(::resolveVisibleEdge).asSequence()
    }

    override fun getOutgoingEdges(of: NodeID, group: String): Sequence<E> = withCache {
        val entry = cache.entryOf(of) ?: return@withCache emptySequence()
        storage.getOutgoingEdges(entry.storageId, group).mapNotNull(::resolveVisibleEdge).asSequence()
    }

    override fun getIncomingEdges(of: NodeID, group: String): Sequence<E> = withCache {
        val entry = cache.entryOf(of) ?: return@withCache emptySequence()
        storage.getIncomingEdges(entry.storageId, group).mapNotNull(::resolveVisibleEdge).asSequence()
    }

    /**
     * Returns at most [limit] visible matching incoming edges of [of] in Storage [group] order, fixed at this call.
     * [matches] must leave the graph unchanged.
     * @throws IllegalArgumentException if [limit] is negative.
     */
    public fun getIncomingEdges(
        of: NodeID,
        group: String,
        limit: Int,
        matches: (E) -> Boolean = { true },
    ): Sequence<E> = getGroupEdges(of, group, limit, EdgeDirection.INCOMING, matches)

    /**
     * Returns at most [limit] visible matching outgoing edges of [of] in Storage [group] order, fixed at this call.
     * [matches] must leave the graph unchanged.
     * @throws IllegalArgumentException if [limit] is negative.
     */
    public fun getOutgoingEdges(
        of: NodeID,
        group: String,
        limit: Int,
        matches: (E) -> Boolean = { true },
    ): Sequence<E> = getGroupEdges(of, group, limit, EdgeDirection.OUTGOING, matches)

    private fun getGroupEdges(
        of: NodeID,
        group: String,
        limit: Int,
        direction: EdgeDirection,
        matches: (E) -> Boolean,
    ): Sequence<E> =
        withCache {
            require(limit >= 0) { "Negative edge limit: $limit" }
            if (limit == 0) return@withCache emptySequence()
            val entry = cache.entryOf(of) ?: return@withCache emptySequence()
            val result = ArrayList<E>()
            storage.visitGroup(entry.storageId, group, direction) {
                resolveVisibleEdge(it)?.takeIf(matches)?.let(result::add)
                result.size < limit
            }
            result.asSequence()
        }

    override fun getOutgoingEdges(of: NodeID, groups: Set<String>): Sequence<E> = withCache {
        val entry = cache.entryOf(of) ?: return@withCache emptySequence()
        storage.getOutgoingEdges(entry.storageId, groups).mapNotNull(::resolveVisibleEdge).asSequence()
    }

    override fun getIncomingEdges(of: NodeID, groups: Set<String>): Sequence<E> = withCache {
        val entry = cache.entryOf(of) ?: return@withCache emptySequence()
        storage.getIncomingEdges(entry.storageId, groups).mapNotNull(::resolveVisibleEdge).asSequence()
    }

    override fun getParents(
        of: NodeID,
        edgeCond: (E) -> Boolean,
    ): Sequence<N> =
        withCache {
            getIncomingEdges(of)
                .filter(edgeCond)
                .mapNotNull { edge -> cache.entryOf(edge.srcNid)?.let(cache::node) }
                .toList()
                .asSequence()
        }

    override fun getChildren(
        of: NodeID,
        edgeCond: (E) -> Boolean,
    ): Sequence<N> =
        withCache {
            getOutgoingEdges(of)
                .filter(edgeCond)
                .mapNotNull { edge -> cache.entryOf(edge.dstNid)?.let(cache::node) }
                .toList()
                .asSequence()
        }

    override fun getAncestors(
        of: NodeID,
        edgeCond: (E) -> Boolean,
    ): Sequence<N> = withCache {
        val result = mutableListOf<N>()
        bfsTraversal(of, edgeCond, ::getIncomingEdges, { it.srcNid }) { result.add(it); false }
        result.asSequence()
    }

    override fun getDescendants(
        of: NodeID,
        edgeCond: (E) -> Boolean,
    ): Sequence<N> = withCache {
        val result = mutableListOf<N>()
        bfsTraversal(of, edgeCond, ::getOutgoingEdges, { it.dstNid }) { result.add(it); false }
        result.asSequence()
    }

    /** First ancestor of [of] satisfying [matches] via [edgeCond], or null. Both predicates must be read-only. */
    public fun findAncestor(of: NodeID, edgeCond: (E) -> Boolean = { true }, matches: (N) -> Boolean): N? =
        withCache { bfsTraversal(of, edgeCond, ::getIncomingEdges, { it.srcNid }, matches) }

    /** First descendant of [of] satisfying [matches] via [edgeCond], or null. Both predicates must be read-only. */
    public fun findDescendant(of: NodeID, edgeCond: (E) -> Boolean = { true }, matches: (N) -> Boolean): N? =
        withCache { bfsTraversal(of, edgeCond, ::getOutgoingEdges, { it.dstNid }, matches) }

    // Walks the overridable typed edge queries (spec-graph.md BFS Traversal).
    private fun bfsTraversal(
        of: NodeID,
        edgeCond: (E) -> Boolean,
        adjacentEdges: (NodeID) -> Sequence<E>,
        neighborId: (E) -> NodeID,
        matches: (N) -> Boolean,
    ): N? {
        val startEntry = cache.entryOf(of) ?: return null
        // Mark at enqueue: a node reachable through several edges (diamond, parallel
        // edges, cycle back to the start) is included at most once, and never the start.
        // The set holds Int storage IDs, whose hashCode is the value itself.
        val visited = hashSetOf(startEntry.storageId)
        val queue = ArrayDeque<NodeID>().apply { add(of) }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val unseen =
                adjacentEdges(current)
                    .filter(edgeCond)
                    .mapNotNull { cache.entryOf(neighborId(it)) }
                    .filter { visited.add(it.storageId) }
            for (next in unseen) {
                val node = cache.node(next)
                if (matches(node)) return node
                queue.add(next.nodeId)
            }
        }
        return null
    }

    // endregion
}
