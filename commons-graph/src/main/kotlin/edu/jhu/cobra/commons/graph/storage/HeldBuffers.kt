package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-interpretation.md#held-buffers

/**
 * The writes of one held buffer.
 *
 * @property buffer The held outermost buffer.
 * @property own The segments of the buffer and its committed children, oldest first.
 * @property before The values the view showed for the keys the buffer changed, frozen when it was held.
 */
internal class HeldWrites(
    val buffer: HoldableBuffer,
    val own: List<Segment>,
    val before: BeforeImages,
    restored: RetiredEdgeImages? = null,
) {
    /** The nodes the held buffer and its committed children added. */
    val addedNodes: Set<Int> = own.flatMapTo(HashSet()) { it.nodes.added.keys }

    /** The edges the held buffer and its committed children added. */
    val addedEdges: Set<Int> = own.flatMapTo(HashSet()) { it.edges.added.keys }

    /** The nodes the held buffer changed or deleted without adding them. */
    val changedNodes: Set<Int> =
        own.flatMapTo(LinkedHashSet()) { it.nodes.changed.keys + it.nodes.deleted } - addedNodes

    /** The edges the held buffer changed or deleted without adding them. */
    val changedEdges: Set<Int> =
        own.flatMapTo(LinkedHashSet()) { it.edges.changed.keys + it.edges.deleted } - addedEdges

    /**
     * The nodes and edges the held buffer added with their later changes and deletions, and its changes to stored
     * edges, one segment per segment of [own]. Supplied reads do not walk them: [EntityPointIndex.suppliedRows] and
     * [RelationEffects.suppliedRelations] select their records in place of those of [own], so a change to a stored
     * node and a deletion of a stored entity stay hidden.
     */
    val view: List<Segment> = own.map { visibleCopy(it, restored) }

    /** The folded images of the added nodes that are still alive; the plain reads see the held nodes through it. */
    val projection: Segment = Segment(buffer, SegmentView.PLAIN).also { it.nodes.added += foldedNodes() }

    private fun visibleCopy(source: Segment, restored: RetiredEdgeImages?): Segment =
        Segment(source.owner, SegmentView.SUPPLIED, source).also { copy ->
            copy.suppliedOrder = source.suppliedOrder
            copy.nodes.added += source.nodes.added
            copy.nodes.changed += source.nodes.changed.filterKeys { it in addedNodes }
            copy.nodes.deleted += source.nodes.deleted.filter { it in addedNodes }
            source.edges.added.forEach { (id, properties) ->
                copy.edges.added[id] = properties
                restoreAdded(id, properties, source, restored)
            }
            source.edges.changed.forEach { (id, change) ->
                copy.edges.changed[id] = change
                if (id in addedEdges) restoreChanged(id, change, source.owner, restored)
            }
            source.edges.deleted.forEach { id ->
                if (id in addedEdges) {
                    copy.edges.deleted += id
                    if (id in restored?.ids.orEmpty()) restored?.images?.remove(id)
                }
            }
            copy.structures += source.structures
            copy.relationMembership += source.relationMembership.filterKeys {
                it in copy.edges.added || it in copy.edges.deleted
            }
        }

    private fun restoreAdded(
        id: Int,
        properties: Map<String, PropertyValue>,
        source: Segment,
        restored: RetiredEdgeImages?,
    ) {
        val target = restored ?: return
        if (id !in target.ids) return
        target.images[id] = AliveEdge(
            source.structures.getValue(id),
            properties.mapValuesTo(LinkedHashMap()) { WrittenValue(it.value, source.owner) },
            source.owner,
        )
    }

    private fun restoreChanged(
        id: Int,
        change: Map<String, PropertyValue?>,
        owner: WriteBuffer,
        restored: RetiredEdgeImages?,
    ) {
        val target = restored?.takeIf { id in it.ids } ?: return
        val properties = target.images[id]?.properties ?: return
        for ((name, value) in change) {
            if (value == null) properties.remove(name) else properties[name] = WrittenValue(value, owner)
        }
    }

    private fun foldedNodes(): Map<Int, MutableMap<String, PropertyValue>> {
        val images = LinkedHashMap<Int, MutableMap<String, PropertyValue>>()
        for (segment in own) {
            segment.nodes.added.forEach { (id, properties) -> images[id] = LinkedHashMap(properties) }
            segment.nodes.changed.forEach { (id, change) -> images[id]?.applyChange(change) }
            images.keys.removeAll(segment.nodes.deleted)
        }
        return images
    }
}

/**
 * The buffers a view holds, in hold order. A held buffer's segments leave the view's segment list and a projection of
 * its added nodes takes their place, so every plain read sees the held nodes and nothing else the buffer wrote.
 * The projections stay a prefix of the segment list: only the outermost buffer holds, and a buffer opened later
 * writes after them.
 *
 * @property stack The buffer stack whose segment list the projections join.
 * @property base The underlying storage whose lock guards every hold and release.
 * @property view The reads that classify a release; they also show the nodes and edges held buffers added.
 * @property notify Receives the notice of a release.
 */
internal class HeldBuffers(
    private val stack: BufferStack,
    private val base: ContentStorage,
    private val view: ViewReads,
    private val notify: RevertListener,
) {
    /**
     * The writes of each held buffer by that buffer, in hold order. A drop or a refresh finds an entry through its
     * buffer, the root of every segment the entry carries, without testing other entries.
     */
    val entries = LinkedHashMap<WriteBuffer, HeldWrites>()
    private val projections = HashSet<Segment>()

    /** Whether [buffer] is a held outermost buffer of this registry. */
    fun isHeld(buffer: WriteBuffer): Boolean = buffer in entries

    /** The before-images of the held [writer], frozen when it was held. */
    fun beforeOf(writer: WriteBuffer): BeforeImages = entries.getValue(writer).before

    /** Replaces the segments of a buffer that just ended by its projection. */
    fun add(writes: HeldWrites) {
        writes.view.forEach { stack.points.relationEffects.replaceSupplied(it.relationIdentity, it) }
        writes.own.forEach(stack.points::removeSegment)
        writes.view.forEach { stack.points.addSuppliedSegment(it, it.suppliedOrder) }
        stack.segments.removeAll(writes.own.toHashSet())
        stack.segments += writes.projection
        stack.points.addSegment(writes.projection)
        projections += writes.projection
        entries[writes.buffer] = writes
        stack.held = this
    }

    /** Every segment in write order: the segments of each held buffer, then those written since. */
    fun allSegments(): List<Segment> = entries.values.flatMap { it.own } + segmentsSinceHold()

    /** Releases [buffer] and drops its writes and those of its committed children. */
    fun discard(buffer: WriteBuffer) =
        base.criticalSection {
            val writes = checkNotNull(entries[buffer]) { "Buffer in state ${buffer.state} cannot be discarded now" }
            val others = entries.values.filter { it !== writes }.flatMap { it.own } + segmentsSinceHold()
            val (nodes, edges) = writes.addedNodes to writes.addedEdges
            check(others.none { it.references(nodes, edges) || it.payloadNames(nodes) }) {
                "A retained write refers to an entity the discarded buffer adds"
            }
            val audit = DiscardAudit(view, writes.own)
            drop(writes.buffer)
            buffer.state = WriteBuffer.State.DISCARDED
            notify.onRevert(audit.notice())
        }

    /** Removes [buffer] and its projection from the registry. */
    fun drop(buffer: HoldableBuffer) {
        stack.work.heldDropVisits++
        val writes = checkNotNull(entries.remove(buffer)) { "Buffer in state ${buffer.state} is not held" }
        writes.own.forEach { stack.retirementIndex?.remove(it) }
        stack.points.removeSegment(writes.projection)
        writes.view.forEach(stack.points::removeSegment)
        stack.segments.remove(writes.projection)
        projections -= writes.projection
        if (entries.isEmpty()) stack.held = null
    }

    /**
     * Rebuilds the held buffers whose segments a retirement changed, without the segments it left empty, in hold
     * order. The root of each changed segment names its held buffer, so the entries of other held buffers are not
     * tested. The open buffer keeps the values it saw of their nodes.
     */
    fun refresh(changed: Set<Segment>, restored: RetiredEdgeImages) {
        val selected = changed.mapNotNullTo(LinkedHashSet()) {
            stack.work.heldRefreshVisits++
            entries[it.owner.root]
        }
        // Projections take point orders in hold order and a rebuilt projection keeps its order.
        for (old in selected.sortedBy { it.projection.pointOrder }) {
            BeforeImages.pinMoved(stack, old.projection)
            val rebuilt = HeldWrites(old.buffer, old.own.filterNot(Segment::isEmpty), old.before, restored)
            val order = old.projection.pointOrder
            stack.points.removeSegment(old.projection)
            val replacements = rebuilt.view.associateBy { it.relationIdentity }
            old.view.forEach { previous ->
                replacements[previous.relationIdentity]?.let {
                    stack.points.relationEffects.replaceSupplied(previous, it)
                }
                stack.points.removeSegment(previous)
            }
            rebuilt.view.forEach { stack.points.addSuppliedSegment(it, it.suppliedOrder) }
            stack.segments[stack.segments.indexOf(old.projection)] = rebuilt.projection
            stack.points.addSegment(rebuilt.projection, order)
            projections -= old.projection
            projections += rebuilt.projection
            entries[rebuilt.buffer] = rebuilt
        }
    }

    private fun segmentsSinceHold(): List<Segment> = stack.segments.filter { it !in projections }
}
