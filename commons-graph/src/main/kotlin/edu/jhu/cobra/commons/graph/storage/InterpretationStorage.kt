package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.value.IValue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.locks.Lock

// Design: docs/design-storage-interpretation.md#overlay-view

/**
 * A sparse overlay over a shared storage. A scoped evaluation can read its own buffered writes.
 *
 * With no buffer open writes go to the underlying storage. While a buffer is open every write lands in it. Plain
 * reads apply the open and committed buffers' writes in order and see each held buffer's added nodes and
 * their properties.
 * An entity a buffer adds has a negative logical ID that stays its ID after publication. Discarding a buffer, and a
 * revert of the underlying storage, notify the revert listeners in logical IDs, so graph caches built on this view
 * evict exactly the discarded entities. Poset labels are created on the underlying storage, outside every buffer.
 *
 * A layer read of one edge ([getEdgeProperties] with a layer) reads the layers of the underlying storage as its
 * publication would leave them: an edge an open or committed buffer added or changed is in the active layer with the
 * properties the view shows, and any other edge has the rows the underlying storage holds for it. A storage without
 * layers holds every edge in its active layer.
 *
 * One thread opens and closes buffers. Only one thread may write at a time.
 * [criticalSectionLock] is the underlying storage lock.
 *
 * @param base The underlying storage; it outlives the view.
 * @param mergeLaws Supplies the publication merge laws when the view first initializes its holding parts.
 */
@Suppress("TooManyFunctions") // Keeps property and content reads on one logical owner and guard.
public class InterpretationStorage(
    private val base: RevertibleContentStorage,
    private val mergeLaws: () -> WriteMerge,
) : RevertibleContentStorage,
    LayerReads,
    ExactAdjacencyStorage,
    SuppliedEdgeReads,
    ContentAccess by base.registered {
    override val origin: StorageOrigin = StorageOrigin(base.origin.keptTypes)

    private val nodeIds = LogicalIds()
    private val edgeIds = LogicalIds()
    private val listeners = CopyOnWriteArrayList<RevertListener>()
    private val reads = ViewReads(::containsNode, ::containsEdge, ::getEdgeStructure)
    private val stack = BufferStack(base, nodeIds, edgeIds, reads, ::announce)

    /** A fixed snapshot of cumulative work, without retaining any written data. */
    public fun workSnapshot(): StorageWork = base.readPoint { StorageWork(stack.work) }

    /** Counts the original buffered records, excluding the derived copies used for reads. */
    public fun bufferedCounts(): BufferedCounts = base.readPoint {
        val segments = stack.held?.allSegments() ?: stack.segments
        BufferedCounts(
            roots = segments.mapTo(HashSet()) { it.owner.root }.size,
            nodes = segments.sumOf { it.nodes.added.size },
            edges = segments.sumOf { it.edges.added.size },
            edits = segments.sumOf { it.nodes.changed.size + it.edges.changed.size },
            held = stack.held?.entries?.size ?: 0,
            segments = stack.segments.size + (stack.held?.entries?.size ?: 0),
        )
    }

    private val nodes = OverlayEntities(stack, nodeIds, false, Segment::nodes, base.nodeEntities())
    private val edges = OverlayEntities(stack, edgeIds, true, Segment::edges, base.edgeEntities())

    private val relations = RelationReads(base, nodeIds, edgeIds, nodes, stack.points)

    override val interpretation: InterpretationStorage get() = this
    override val registered: ContentAccess get() = this

    internal var segmentReadForTest: ((Segment) -> Unit)? = null

    // The parts only held buffers use; null until the view first opens a holdable buffer or reads through one.
    private var holding: Holding? = null

    // Only the graph's restoration reads may see held edges named by its current notice.
    private var restoredEdges: Set<Int> = emptySet()

    // The notice and a listener's later repair each borrow images for the duration of their own reads.
    private var retiredImages: RetiredEdgeImages? = null

    // The laws of a publication; null until the holding parts exist.
    private var merge: WriteMerge? = null

    /**
     * Reads that also show the nodes and edges held buffers added and their changes to edges, with the held buffers
     * they came from.
     */
    public val supplied: SuppliedReads get() = holdingParts().supplied

    override fun getSuppliedIncomingEdges(id: Int): Supplied<Set<Int>> = supplied.incomingEdges(id)

    override fun getSuppliedOutgoingEdges(id: Int): Supplied<Set<Int>> = supplied.outgoingEdges(id)

    override fun getSuppliedEdgeStructure(id: Int): Supplied<EdgeStructure> = supplied.edgeStructure(id)

    override fun getSuppliedEdgeContents(id: Int): Supplied<ContentMap> = supplied.edgeContents(id)

    /** Reads the notice's restored edge structures and individual properties, within [read] only. */
    public fun <T> withRestoredEdges(ids: Set<Int>, read: () -> T): T =
        base.criticalSection {
            val previous = restoredEdges
            if (previous === ids) return@criticalSection read()
            restoredEdges = ids
            try {
                read()
            } finally {
                restoredEdges = previous
            }
        }

    /** Whether the parts only held buffers use exist; a view that never opens a holdable buffer builds none. */
    internal val holdingReady: Boolean get() = holding != null

    /** Whether the merge laws exist; a view that never opens a holdable buffer creates none. */
    internal val mergeReady: Boolean get() = merge != null

    // A revert of the underlying storage, translated to logical IDs. It ends every reversible deletion, so a
    // translation whose storage entity is absent afterwards belongs to an entity that never returns.
    init {
        base.addRevertListener { notice ->
            check(stack.top == null) { "The underlying storage reverted while a write buffer is open" }
            val translated = notice.toLogical(nodeIds, edgeIds)
            nodeIds.forgetAbsent(base::containsNode)
            edgeIds.forgetAbsent(base::containsEdge)
            announce(translated)
        }
    }

    /** Opens a buffer nested in the innermost open one; every later write lands in it until it closes. */
    public fun openBuffer(): WriteBuffer = stack.open()

    /** Opens a buffer its owner may hold when the evaluation ends; [references] names what its records refer to. */
    public fun openBuffer(references: ReferenceEnumeration): HoldableBuffer {
        return stack.open(references, holdingParts().registry)
    }

    /** Decodes dirty original reference slots before their graph identities can leave a registry. */
    public fun flushPendingReferences(): Unit = base.criticalSection {
        if (holdingReady) stack.enableRetirement().flush()
    }

    /**
     * Retires the superseded evaluations: their allocations that [roots] reach stay, with the fixed content and
     * payload references those need, and every other write of the superseded buffers leaves the view.
     *
     * @return The buffers the retirement left without any write; they are released.
     */
    public fun retire(
        superseded: Collection<WriteBuffer>,
        roots: Collection<Int>,
    ): List<WriteBuffer> =
        base.criticalSection { Retirement(stack, holdingParts().reads, ::announce).retire(superseded, roots) }

    /**
     * The node IDs the retained writes outside the [superseded] buffers and their committed children name: the nodes
     * those writes change or delete, the endpoints of their edges and the nodes their payload values name. Passed
     * among the roots of [retire], they keep every allocation another retained write still reaches.
     *
     * @return The named node IDs, of allocations and of committed nodes alike.
     */
    public fun retainedNames(superseded: Collection<WriteBuffer>): Set<Int> =
        base.criticalSection {
            val index = stack.enableRetirement()
            index.flush()
            val touched = superseded.flatMapTo(HashSet()) { stack.subtreeSegments(it) }
            index.references.outsideNames(touched).toSet()
        }

    // Keeps outside node names indexed and explicit node and edge IDs in separate namespaces.
    public fun retirementRoots(
        superseded: Collection<WriteBuffer>,
        roots: Collection<Int>,
        edges: Collection<Int> = emptySet(),
    ): Collection<Int> =
        base.criticalSection {
            val index = stack.enableRetirement()
            index.flush()
            val touched = superseded.flatMapTo(HashSet()) { stack.subtreeSegments(it) }
            RetirementRoots(touched, roots.toSet(), index.references.outsideNames(touched), edges.toSet())
        }

    /**
     * Publishes the held [group] together: every node of the group binds before any edge, a record another group
     * published takes the group's writes under the merge laws, and the view notifies its listeners once.
     *
     * @throws IllegalArgumentException [group] is empty.
     * @throws IllegalStateException A buffer is not held, a reference resolves neither to the underlying storage nor
     *   to the group, or a write the group removes is one a buffer outside the group wrote.
     * @throws edu.jhu.cobra.commons.graph.MergeConflictException The writes of the group and the stored values cannot
     *   merge. Every check precedes the first change, so nothing changes and no listener hears of it.
     */
    public fun publish(group: Collection<WriteBuffer>): Unit =
        base.criticalSection {
            require(group.isNotEmpty()) { "A publication group holds at least one buffer" }
            check(stack.held != null) { "No buffer is held" }
            flushPendingReferences()
            val parts = holdingParts()
            val plan = PublicationPlanner(stack, base, nodeIds, edgeIds, checkNotNull(merge)).plan(group)
            val audit = DiscardAudit(parts.reads, plan.nodes, plan.edges)
            stack.publishGroup(plan)
            announce(audit.notice())
        }

    /**
     * The buffer that allocated node [logicalId]: a buffer that is open, committed into its parent or held, or null
     * for a node of the underlying storage, including one a buffer published.
     *
     * @throws EntityNotExistException The view shows no such node.
     */
    public fun nodeSupplier(logicalId: Int): WriteBuffer? {
        if (!containsNode(logicalId)) throw EntityNotExistException(logicalId)
        return stack.points.suppliedRows(false, logicalId).firstOrNull { logicalId in it.nodes.added }?.owner
    }

    override val criticalSectionLock: Lock? get() = base.criticalSectionLock

    override fun addRevertListener(listener: RevertListener) {
        listeners += listener
    }

    // A Graph listener keeps only IDs. Its next access can follow the end of the retirement notice,
    // so select surviving held images from the original writes then, under the same Storage lock.
    internal fun restorePendingEdges(ids: MutableSet<Int>, restore: (Set<Int>) -> Unit) {
        val retained = stack.retirementIndex?.let { RetirementImages(it, stack.work) }
        val images = RetiredEdgeImages(ids, LinkedHashMap())
        val pending = ids.iterator()
        while (pending.hasNext()) {
            val id = pending.next()
            if (containsEdge(id)) continue
            val edge = retained?.lookupEdge(id)
            if (edge != null && edge.owner.root.state == WriteBuffer.State.HELD) images.images[id] = edge
            else pending.remove()
        }
        if (images.images.isEmpty()) restore(ids)
        else withRetiredImages(images) { withRestoredEdges(ids) { restore(ids) } }
    }

    override val nodeIDs: Set<Int> get() = nodes.ids(segmentReadForTest)

    override fun containsNode(id: Int): Boolean = nodes.contains(id)

    override fun getNodeProperties(id: Int): Map<String, IValue> {
        val row = nodes.properties(id)
        return row.mapValues { it.value.snapshot() }
    }

    override fun hasNodeProperty(
        id: Int,
        name: String,
    ): Boolean = nodes.property(id, name) != null

    override fun getNodeContents(id: Int): ContentMap = base.readPoint { nodes.properties(id) }

    override fun getNodeContent(
        id: Int,
        name: String,
    ): PropertyValue? = base.readPoint { nodes.property(id, name) }

    override fun getNodeProperty(
        id: Int,
        name: String,
    ): IValue? = nodes.property(id, name)?.snapshot()

    override fun addNode(properties: Map<String, IValue>): Int =
        if (stack.top == null) {
            base.addNode(properties)
        } else {
            nodeIds.allocate().also { id ->
                val segment = stack.target()
                segment.nodes.added[id] =
                    captureNode(properties).mapValuesTo(LinkedHashMap()) { checkNotNull(it.value) }
                stack.work.retirementIndexWrites += properties.size + 1
                stack.retirementIndex?.record(segment, edge = false, id = id, properties = properties.keys)
                stack.points.add(segment, false, id, properties.keys)
            }
        }

    context(scope: GraphWrite<*>)
    override fun setNodeProperties(
        id: Int,
        properties: Map<String, IValue?>,
    ): Unit {
        scope.checkWrite()
        changeNode(id, captureNode(properties))
    }

    context(scope: GraphWrite<*>)
    override fun setNodeContents(
        id: Int,
        properties: ContentUpdates,
    ): Unit {
        scope.checkWrite()
        criticalSection {
            base.registered.validateNode(properties)
            changeNode(id, properties)
        }
    }

    // Without an open buffer the write reaches the underlying storage, which ends the kept types itself.
    context(scope: GraphWrite<*>)
    private fun changeNode(id: Int, properties: ContentUpdates) {
        if (stack.top != null) origin.keptTypes?.endBefore(properties) { nodes.property(id, it) }
        nodes.change(id, properties)
    }

    // A buffer deletes only a node it added itself: a node deleted from the storage never comes back.
    context(scope: GraphWrite<*>)
    override fun deleteNode(id: Int): Unit {
        scope.checkWrite()
        base.criticalSection {
            if (stack.top != null) {
                check(stack.points.rows(edge = false, id = id).any {
                    segmentReadForTest?.invoke(it)
                    it.owner === stack.top && id in it.nodes.added
                }) {
                    "Node $id was not added by the innermost open write buffer"
                }
                origin.keptTypes?.end()
                (getIncomingEdges(id) + getOutgoingEdges(id)).forEach { deleteEdge(it) }
            }
            nodes.delete(id)
        }
    }

    override val edgeIDs: Set<Int> get() = edges.ids(segmentReadForTest)

    override fun containsEdge(id: Int): Boolean = edges.contains(id)

    override fun addEdge(
        src: Int,
        dst: Int,
        tag: String,
        properties: Map<String, IValue>,
    ): Int =
        if (stack.top == null) {
            base.addEdge(nodeIds.baseOrThrow(src), nodeIds.baseOrThrow(dst), tag, properties)
        } else {
            if (!containsNode(src)) throw EntityNotExistException(src)
            if (!containsNode(dst)) throw EntityNotExistException(dst)
            addBufferedEdge(EdgeStructure(src, dst, tag), properties)
        }

    private fun addBufferedEdge(
        structure: EdgeStructure,
        properties: Map<String, IValue>,
    ): Int {
        val segment = stack.target()
        return edgeIds.allocate().also { id ->
            segment.edges.added[id] = captureEdge(structure.tag, properties)
                .mapValuesTo(LinkedHashMap()) { checkNotNull(it.value) }
            stack.points.add(segment, true, id, properties.keys)
            segment.structures[id] = structure
            stack.work.retirementIndexWrites += properties.size + 1
            stack.retirementIndex?.record(segment, edge = true, id = id, properties = properties.keys)
            stack.points.relationEffects.record(segment, id, nodes.relationMembership(structure, this))
        }
    }

    override fun getEdgeStructure(id: Int): EdgeStructure {
        retiredImages.restoredImage(id, restoredEdges)?.let { return it.structure }
        val presence = stack.points.segment(true, id, null)
        if (presence != null) {
            if (id in presence.edges.deleted) throw EntityNotExistException(id)
            return checkNotNull(presence.structures[id])
        }
        return base.readPoint {
            val stored = edgeIds.baseOrThrow(id)
            if (stored != id && !base.containsEdge(stored)) throw EntityNotExistException(id)
            base.getEdgeStructure(stored).toLogical(nodeIds)
        }
    }

    override fun getEdgeProperties(id: Int): Map<String, IValue> {
        val row = edges.properties(id)
        return row.mapValues { it.value.snapshot() }
    }

    override fun hasEdgeProperty(
        id: Int,
        name: String,
    ): Boolean = edgeContentValue(id, name) != null

    override fun getEdgeContents(id: Int): ContentMap = base.readPoint { edges.properties(id) }

    override fun getEdgeProperties(id: Int, layer: StorageLayer): Map<String, IValue>? =
        getEdgeContents(id, layer)?.mapValues { it.value.snapshot() }

    override fun getEdgeProperty(
        id: Int,
        name: String,
    ): IValue? = edgeContentValue(id, name)?.snapshot()

    override fun getEdgeContents(
        id: Int,
        layer: StorageLayer,
    ): ContentMap? =
        base.readPoint {
            when (layer) {
                StorageLayer.VISIBLE -> {
                    if (containsEdge(id)) edges.properties(id) else null
                }

                StorageLayer.ACTIVE -> {
                    when {
                        !containsEdge(id) -> null

                        stack.points.rows(edge = true, id = id).any {
                            segmentReadForTest?.invoke(it)
                            id in it.edges.added || id in it.edges.changed
                        } -> edges.properties(id)

                        else -> edgeIds.baseOf(id)?.let { base.edgeContents(it, StorageLayer.ACTIVE) }
                    }
                }

                StorageLayer.FROZEN -> {
                    edgeIds.baseOf(id)?.let { base.edgeContents(it, StorageLayer.FROZEN) }
                }
            }
        }

    private fun edgeContentValue(
        id: Int,
        name: String,
        run: EdgePropertyRun? = null,
    ): PropertyValue? {
        val image = retiredImages.restoredImage(id, restoredEdges)
        if (image != null) return image.properties[name]?.value
        // Explicit values and removals win in both ACTIVE and VISIBLE. Only inheritance needs a family selection.
        return edges.selectProperty(id, name) { stored, writes ->
            if (writes == null && base is StorageAccess) {
                base.requiredEdgeContent(stored, name)
            } else {
                base.readPoint { inheritedEdgeContent(stored, name, writes, run) }
            }
        }
    }

    private fun inheritedEdgeContent(
        stored: Int,
        name: String,
        writes: EntityPointWrites?,
        run: EdgePropertyRun?,
    ): PropertyValue? {
        val family = propertyFamilies ?: return base.edgeContent(stored, name)
        // The required structure lookup also rejects a missing edge. No second presence lookup is needed.
        val tag = run?.getTag(stored) ?: base.getEdgeStructure(stored).tag
        val anchor = family.anchor(tag, name)
        val local = anchor != null && (writes?.newest(anchor) != null || base.hasActiveEdgeProperty(stored, anchor))
        return base.edgeContent(stored, name, if (local) StorageLayer.ACTIVE else StorageLayer.VISIBLE)
    }

    /** A reader of edge [id] that reads as [getEdgeProperty], for reads no write or restored-edge scope separates. */
    internal fun edgeProperties(id: Int): (String) -> IValue? = EdgePropertyRun(id)

    private inner class EdgePropertyRun(private val id: Int) : (String) -> IValue? {
        private var tag: String? = null

        fun getTag(stored: Int): String = tag ?: base.getEdgeStructure(stored).tag.also { tag = it }

        override fun invoke(name: String): IValue? = edgeContentValue(id, name, this)?.snapshot()
    }

    override val propertyFamilies: EdgePropertyFamilies? get() = base.propertyFamilies

    override fun bindPropertyFamilies(families: EdgePropertyFamilies): Unit = base.bindPropertyFamilies(families)

    override fun hasActiveEdgeProperty(id: Int, name: String): Boolean {
        val entity = stack.points.entity(edge = true, id = id)
        val presence = entity?.newestPresence()
        val selected = entity?.newest(name)
        return when {
            presence != null && (selected == null || presence.pointOrder >= selected.pointOrder) ->
                presence.edges.addedRow(id)?.containsKey(name) == true
            selected != null -> true
            else -> edgeIds.baseOf(id)?.let { base.hasActiveEdgeProperty(it, name) } == true
        }
    }

    override fun getEdgeProperty(id: Int, name: String, layer: StorageLayer): IValue? =
        getEdgeContent(id, name, layer)?.snapshot()

    override fun getEdgeContent(
        id: Int,
        name: String,
        layer: StorageLayer,
    ): PropertyValue? =
        base.readPoint {
            when (layer) {
                StorageLayer.VISIBLE -> {
                    if (containsEdge(id)) edgeContentValue(id, name) else null
                }

                StorageLayer.FROZEN -> {
                    edgeIds.baseOf(id)?.let { base.edgeContent(it, name, layer) }
                }

                StorageLayer.ACTIVE -> {
                    val entity = stack.points.entity(edge = true, id = id)
                    val presence = entity?.newestPresence()
                    val selected = entity?.newest(name)
                    when {
                        presence != null && (selected == null || presence.pointOrder >= selected.pointOrder) -> {
                            presence.edges.addedRow(id)?.get(name)
                        }

                        selected != null -> {
                            selected.edges.changed[id]?.get(name)
                        }

                        else -> {
                            edgeIds.baseOf(id)?.let { base.edgeContent(it, name, StorageLayer.ACTIVE) }
                        }
                    }
                }
            }
        }

    // Only a live edge can receive writes. A restored image is visible to reads alone.
    private fun writableTag(id: Int): String {
        val presence = stack.points.segment(true, id, null)
        if (presence == null) return base.getEdgeStructure(edgeIds.baseOrThrow(id)).tag
        if (id in presence.edges.deleted) throw EntityNotExistException(id)
        return presence.structures[id]?.tag ?: throw EntityNotExistException(id)
    }

    context(scope: GraphWrite<*>)
    override fun setEdgeProperties(
        id: Int,
        properties: Map<String, IValue?>,
    ) {
        scope.checkWrite()
        edges.changeExisting(id, captureEdge(writableTag(id), properties))
    }

    context(scope: GraphWrite<*>)
    override fun setEdgeContents(
        id: Int,
        properties: ContentUpdates,
    ): Unit {
        scope.checkWrite()
        criticalSection {
            base.registered.validateEdge(writableTag(id), properties)
            edges.changeExisting(id, properties)
        }
    }

    context(scope: GraphWrite<*>)
    override fun deleteEdge(id: Int) {
        scope.checkWrite()
        val key = if (stack.top != null) nodes.relationMembership(getEdgeStructure(id), this) else null
        edges.delete(id)
        if (key != null) stack.points.relationEffects.record(stack.target(), id, key)
    }

    override val tagGroup: (String) -> String get() = base.tagGroup

    override val adjacencyProjection: AdjacencyProjection?
        get() = (base as? ExactAdjacencyReads)?.adjacencyProjection

    override val attachmentProjection: AdjacencyProjection?
        get() = (base as? ExactAdjacencyStorage)?.attachmentProjection

    override fun attachExact(source: Int, target: Int, properties: Map<String, IValue>): Int = base.criticalSection {
        val projection = checkNotNull(attachmentProjection) { "No exact attachment projection was configured" }
        if (!containsNode(source)) throw EntityNotExistException(source)
        if (!containsNode(target)) throw EntityNotExistException(target)
        if (stack.top == null) {
            val stored = (base as ExactAdjacencyStorage).attachExact(
                nodeIds.baseOrThrow(source), nodeIds.baseOrThrow(target), properties)
            return@criticalSection edgeIds.logicalOf(stored)
        }
        val kind = requireNotNull(nodes.property(target, projection.kindProperty)) { "Missing projected kind" }
        val key = requireNotNull(nodes.property(target, projection.keyProperty)) { "Missing projected key" }
        val selected =
            getExactOutgoingEdges(
                source,
                kind.snapshot(),
                key.snapshot(),
            )
        require(selected.hasOnlyTarget(target) { getEdgeStructure(it).dst }) { "Exact adjacency target conflicts" }
        selected.firstOrNull() ?: addBufferedEdge(EdgeStructure(source, target, projection.edgeTag), properties)
    }

    override fun getExactOutgoingEdges(source: Int, kind: IValue, key: IValue): Set<Int> =
        getExactOutgoingEdges(source, setOf(kind), key)

    override fun getExactOutgoingEdges(source: Int, kinds: Set<IValue>, key: IValue): Set<Int> = base.readPoint {
        checkNotNull(adjacencyProjection) { "No exact adjacency projection was configured" }
        if (!containsNode(source)) throw EntityNotExistException(source)
        val exact = base as ExactAdjacencyReads
        val stored = nodeIds.baseOf(source)?.let { exact.getExactOutgoingEdges(it, kinds, key) }.orEmpty()
        val selected = kinds.map { stack.points.relationEffects.relations(ExactRelationKey(source, it, key)) }
        foldExactRelations(edgeIds.logicalCopy(stored), selected, Segment::pointOrder) {}
    }

    internal fun visitGroup(id: Int, group: String, direction: EdgeDirection, visit: (Int) -> Boolean): Boolean =
        relations.visitGroup(id, group, direction, visit)

    override fun getIncomingEdges(id: Int): Set<Int> = relations.incoming(id)

    override fun getIncomingEdges(id: Int, group: String): Set<Int> = relations.incoming(id, group)

    override fun getIncomingEdges(id: Int, groups: Set<String>): Set<Int> = relations.incoming(id, groups)

    override fun getOutgoingEdges(id: Int): Set<Int> = relations.outgoing(id)

    override fun getOutgoingEdges(id: Int, group: String): Set<Int> = relations.outgoing(id, group)

    override fun getOutgoingEdges(id: Int, groups: Set<String>): Set<Int> = relations.outgoing(id, groups)

    override fun getEdges(src: Int, dst: Int, tag: String?): Set<Int> = relations.between(src, dst, tag)

    override fun findEdge(src: Int, dst: Int): Int? = relations.find(src, dst)

    override fun findEdge(src: Int, dst: Int, tag: String): Int? = relations.find(src, dst, tag)

    override val metaNames: Set<String>
        get() =
            stack.points.metadata.getSegments().fold(LinkedHashSet(base.metaNames)) { names, segment ->
                segment.meta.forEach { (name, value) -> if (value == null) names -= name else names += name }
                names
            }

    override fun getMeta(name: String): IValue? {
        val segment = stack.points.metadata.lookupSegment(name)
        segment?.let { segmentReadForTest?.invoke(it) }
        return if (segment == null) base.getMeta(name) else segment.meta[name]
    }

    override fun setMeta(
        name: String,
        value: IValue?,
    ) {
        if (stack.top == null) {
            base.setMeta(name, value)
        } else {
            val segment = stack.target()
            segment.meta[name] = value
            stack.work.retirementIndexWrites++
            stack.retirementIndex?.metadata(segment, name)
            stack.points.metadata.record(segment, name)
        }
    }

    override fun clear(): Unit =
        base.criticalSection {
            val stack = stack
            check(stack.top == null) { "Clearing the storage while a write buffer is open" }
            check(stack.held == null) { "Clearing the storage while a write buffer is held" }
            base.clear()
        }

    override fun transferTo(target: IStorage): Map<Int, Int> =
        base.criticalSection {
            val stack = stack
            check(stack.top == null) { "Transferring the storage while a write buffer is open" }
            check(stack.held == null) { "Transferring the storage while a write buffer is held" }
            base.transferTo(target).mapKeys { (baseId, _) -> nodeIds.logicalOf(baseId) }
        }

    override fun flush(): Unit = base.flush()

    private fun announce(notice: RevertNotice, images: RetiredEdgeImages? = null) {
        withRetiredImages(images) { listeners.forEach { it.onRevert(notice) } }
    }

    private inline fun withRetiredImages(images: RetiredEdgeImages?, action: () -> Unit) {
        val previous = retiredImages
        retiredImages = images
        try {
            action()
        } finally {
            retiredImages = previous
        }
    }

    // Builds the held buffers' registry and reads on first use; the reads show what the plain reads hide.
    private fun holdingParts(): Holding =
        holding ?: run {
            val supplied = SuppliedReads(stack, nodes, edges, nodeIds, edgeIds, base)
            val reads =
                ViewReads(
                    ::containsNode,
                    { id -> containsEdge(id) || supplied.containsEdge(id).value },
                    { id -> if (containsEdge(id)) getEdgeStructure(id) else supplied.edgeStructure(id).value },
                )
            val registry = HeldBuffers(stack, base, reads, ::announce)
            merge = mergeLaws()
            Holding(reads, supplied, registry).also { holding = it }
        }

    private class Holding(val reads: ViewReads, val supplied: SuppliedReads, val registry: HeldBuffers)
}

internal fun StorageEntityIds.toLogical(
    nodeIds: LogicalIds,
    edgeIds: LogicalIds,
) = StorageEntityIds(nodes.mapTo(HashSet(), nodeIds::logicalOf), edges.mapTo(HashSet(), edgeIds::logicalOf))

private fun RevertNotice.toLogical(
    nodeIds: LogicalIds,
    edgeIds: LogicalIds,
) = RevertNotice(
    removed = removed.toLogical(nodeIds, edgeIds),
    restored = restored.toLogical(nodeIds, edgeIds),
    edgeStructuresBefore =
        edgeStructuresBefore.entries.associate { (id, structure) ->
            edgeIds.logicalOf(id) to structure.toLogical(nodeIds)
        },
)

private fun RetiredEdgeImages?.restoredImage(
    id: Int,
    mask: Set<Int>,
): AliveEdge<WrittenValue<PropertyValue>>? {
    val images = this ?: return null
    return if (id in mask && id in images.ids) images.images[id] else null
}

private fun ContentStorage.nodeEntities(): BaseEntities =
    BaseEntities({ nodeIDs }, ::containsNode, ::nodeContents, ::nodeContent,
        { id, updates -> setNodeContents(id, updates) }, { deleteNode(it) },
    )

private fun ContentStorage.edgeEntities(): BaseEntities =
    object : BaseEntities(
        { edgeIDs }, ::containsEdge, ::edgeContents,
        { id, name -> edgeContent(id, name) },
        { id, updates -> setEdgeContents(id, updates) }, { deleteEdge(it) },
    ) {
        override fun inheritedProperty(
            id: Int,
            name: String,
            value: PropertyValue,
            edited: Set<String>,
        ): PropertyValue? {
            val family = propertyFamilies ?: return value
            val anchor = family.anchor(getEdgeStructure(id).tag, name)
            return if (anchor != null && anchor in edited) edgeContent(id, name, StorageLayer.ACTIVE) else value
        }
    }

// Projection classification reads only the destination's fixed fields, without interpretation lifecycle state.
private fun OverlayEntities.relationMembership(
    structure: IStorage.EdgeStructure,
    storage: InterpretationStorage,
): RelationMembership = RelationMembership(
    IncomingRelationKey(structure.dst), OutgoingRelationKey(structure.src),
    storage.adjacencyProjection?.membership(structure, this), storage.tagGroup(structure.tag), structure.tag,
)

private fun AdjacencyProjection.membership(
    structure: IStorage.EdgeStructure,
    nodes: OverlayEntities,
): ExactRelationKey? {
    if (structure.tag != edgeTag) return null
    return nodes.property(structure.dst, kindProperty)?.let { kind ->
        nodes.property(structure.dst, keyProperty)?.let { key ->
            ExactRelationKey(
                structure.src,
                kind.snapshot(),
                key.snapshot(),
            )
        }
    }
}
