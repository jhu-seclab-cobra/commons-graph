package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic

// Design: docs/design-storage-interpretation.md#write-buffers

/** The open and committed buffers of one view and their segments, in write order. */
internal class BufferStack(
    private val base: ContentStorage,
    private val nodeIds: LogicalIds,
    private val edgeIds: LogicalIds,
    private val view: ViewReads,
    private val notify: RevertListener,
) {
    val work = StorageCounters()
    val segments = ArrayList<Segment>()
    val points = EntityPointIndex()
    var retirementIndex: RetirementIndex? = null

    /** The values the view shows for the keys a hold, a publication or a retirement reads; see [StoredValues]. */
    val visibleValues: StoredValues
        get() = StoredValues(base, nodeIds, edgeIds, points)

    /** The registry of the held buffers; null when none is held, and non-null even for an empty held buffer. */
    // A public field: the outermost commit and the refusal of clear and transfer read it without a call.
    @JvmField
    var held: HeldBuffers? = null

    @Volatile
    var top: WriteBuffer? = null
        private set

    fun open(): WriteBuffer = base.criticalSection { WriteBuffer(top, this).also { top = it } }

    fun open(
        references: ReferenceEnumeration,
        registry: HeldBuffers,
    ): HoldableBuffer = base.criticalSection { HoldableBuffer(top, this, references, registry).also { top = it } }

    // Moves the writes of the outermost open buffer and its committed children out of the plain reads. Only the
    // entities the buffer changed or deleted without adding them are reported, as restored: it added the others.
    fun hold(buffer: HoldableBuffer) =
        base.criticalSection {
            check(buffer === top && buffer.parent == null) {
                "Only the outermost open buffer holds; buffer state ${buffer.state}"
            }
            val registry = buffer.registry
            enableRetirement().flush()
            val selected =
                BeforeImages.select(
                    SelectionInput(
                        segments,
                        held?.entries?.size ?: 0,
                        subtreeSegments(buffer),
                        buffer.pins,
                        StoredValues(base, nodeIds, edgeIds),
                    ),
                )
            val writes = HeldWrites(buffer, selected.own, selected.images)
            val audit = DiscardAudit(view, writes.changedNodes, writes.changedEdges)
            registry.add(writes)
            buffer.state = WriteBuffer.State.HELD
            top = null
            notify.onRevert(audit.notice())
        }

    // The segment the next write of the innermost open buffer lands in.
    fun target(): Segment {
        val owner = checkNotNull(top) { "No write buffer is open" }
        return segments.lastOrNull()?.takeIf { it.owner === owner }
            ?: Segment(owner).also { segment ->
                segments += segment
                owner.segments += segment
                points.addSegment(segment)
                retirementIndex?.register(segment)
            }
    }

    fun commit(buffer: WriteBuffer) =
        base.criticalSection {
            check(buffer === top) { "Only the innermost open buffer commits; buffer state ${buffer.state}" }
            val parent = buffer.parent
            if (parent == null) {
                publish(buffer)
            } else {
                buffer.state = WriteBuffer.State.COMMITTED
                top = buffer.parent
                parent.committed += buffer
            }
        }

    // A reference no codec resolves reaches the caller after the buffer has closed, so none of its writes stays.
    fun discard(buffer: WriteBuffer) =
        base.criticalSection {
            val isNestedCommit = buffer.parent?.let { it === top && buffer in it.committed } == true
            if (buffer === top || isNestedCommit) {
                val dropped = subtreeSegments(buffer)
                AutoCloseable { drop(buffer, dropped) }.use {
                    val isIndexed = dropped.isNotEmpty() && (retirementIndex != null || buffer.enumeration != null)
                    if (isIndexed) enableRetirement().flush()
                }
            } else {
                val registry = checkNotNull(held) { "Buffer in state ${buffer.state} cannot be discarded now" }
                var isDecoded = false
                AutoCloseable { registry.discard(buffer, isDecoded) }.use {
                    retirementIndex?.flush()
                    isDecoded = true
                }
            }
        }

    // Closes the innermost buffer or a committed child of it and removes [dropped], the segments of its subtree.
    private fun drop(buffer: WriteBuffer, dropped: Set<Segment>) {
        if (buffer !== top) checkRetainedReferences(dropped)
        val audit = DiscardAudit(view, dropped)
        if (buffer === top) discardSuffix(dropped) else segments.removeAll(dropped)
        dropped.forEach { retirementIndex?.remove(it) }
        dropped.forEach(points::removeSegment)
        if (buffer === top) top = buffer.parent else buffer.parent?.committed?.remove(buffer)
        buffer.state = WriteBuffer.State.DISCARDED
        notify.onRevert(audit.notice())
    }

    // The segments of [buffer] and of its committed descendants, each inserted once into one set through an explicit
    // stack, so the cost is the subtree's size at any nesting depth. The set is unordered; callers that need write
    // order filter the chronological segment lists by it.
    fun subtreeSegments(buffer: WriteBuffer): Set<Segment> {
        val collected = HashSet<Segment>()
        val pending = ArrayDeque<WriteBuffer>().apply { add(buffer) }
        while (pending.isNotEmpty()) {
            val next = pending.removeLast()
            collected += next.segments
            pending += next.committed
        }
        return collected
    }

    // Publishes the outermost buffer and its committed children. With no held buffer every segment is theirs. With
    // held buffers the segments after the held projections are theirs: the family is admitted whole before anything
    // changes, and so are pending references decoded when a node leaves its registry. A refusal of either leaves the
    // buffer open with every write private.
    private fun publish(buffer: WriteBuffer) {
        val registry = held
        val prefix = registry?.entries?.size ?: 0
        ExactAdmission(this, base, nodeIds, edgeIds).admit(segments.subList(prefix, segments.size))
        if (segments.subList(prefix, segments.size).any { it.nodes.deleted.isNotEmpty() }) retirementIndex?.flush()
        if (registry == null) {
            buffer.state = WriteBuffer.State.COMMITTED
            top = buffer.parent
            segments.forEach { publish(it) }
            segments.forEach { retirementIndex?.remove(it) }
            segments.forEach(points::removeSegment)
            segments.clear()
            return
        }
        FamilyAdmission(registry, base, nodeIds, edgeIds).admit(segments.subList(prefix, segments.size))
        buffer.state = WriteBuffer.State.COMMITTED
        top = buffer.parent
        for (index in prefix until segments.size) publish(segments[index])
        segments.subList(prefix, segments.size).forEach { retirementIndex?.remove(it) }
        segments.subList(prefix, segments.size).forEach(points::removeSegment)
        segments.subList(prefix, segments.size).clear()
    }

    // Applies the normalized writes of a publication group, then ends the held buffers that carried them.
    fun publishGroup(plan: PublicationPlan) =
        base.criticalSection {
            BeforeImages.pinMoved(this, plan.segment)
            publish(plan.segment)
            val registry = checkNotNull(held)
            plan.group.forEach {
                registry.drop(it)
                it.state = WriteBuffer.State.COMMITTED
            }
        }

    // Write order inside a segment: an entity exists before its change, an edge's endpoints before the edge, and
    // an edge is deleted before a node it touches.
    internal fun publish(segment: Segment) {
        base.atomic {
            segment.nodes.added.forEach { (id, properties) -> nodeIds.bind(id, base.addNodeContents(properties)) }
            segment.nodes.changed.forEach { (id, changes) -> base.setNodeContents(nodeIds.baseOrThrow(id), changes) }
            segment.edges.added.forEach { (id, properties) ->
                val (src, dst, tag) = segment.structures.getValue(id)
                edgeIds.bind(id, base.addEdgeContents(nodeIds.baseOrThrow(src), nodeIds.baseOrThrow(dst), tag, properties))
            }
            segment.edges.changed.forEach { (id, changes) -> base.setEdgeContents(edgeIds.baseOrThrow(id), changes) }
            segment.edges.deleted.forEach { id -> base.deleteEdge(edgeIds.baseOrThrow(id)) }
            segment.nodes.deleted.forEach { id -> base.deleteNode(nodeIds.baseOrThrow(id)) }
        }
        segment.meta.forEach { (name, value) -> base.setMeta(name, value) }
    }
}

private fun BufferStack.checkRetainedReferences(dropped: Set<Segment>) {
    val nodes = dropped.flatMapTo(HashSet()) { it.nodes.added.keys }
    val edges = dropped.flatMapTo(HashSet()) { it.edges.added.keys }
    check(segments.none { it !in dropped && it.references(nodes, edges) }) {
        "A retained write refers to an entity the discarded buffer adds"
    }
}

// Removes [removed] from the segment list, visiting the list from its end back to the earliest removed segment and
// then that suffix once: a retirement of the latest buffers visits no earlier segment.
internal fun BufferStack.removeSegments(removed: Set<Segment>) {
    var found = 0
    var start = segments.size
    while (found < removed.size && start > 0) {
        start--
        work.retirementSegmentRemovalVisits++
        if (segments[start] in removed) found++
    }
    segments.subList(start, segments.size).removeIf { segment ->
        work.retirementSegmentRemovalVisits++
        segment in removed
    }
}

private fun BufferStack.discardSuffix(dropped: Set<Segment>) {
    val suffix = segments.subList(segments.size - dropped.size, segments.size)
    check(suffix.all { it in dropped }) { "The innermost buffer's segments must form a suffix" }
    suffix.clear()
}

internal fun BufferStack.enableRetirement(): RetirementIndex {
    retirementIndex?.let { return it }
    return RetirementIndex(work).also { index ->
        segments.forEach(index::seed)
        retirementIndex = index
    }
}
