package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.PROP_OWNERS

// Design: docs/design-storage-retirement.md#design-overview

/** Removes the writes of superseded buffers that no root reaches, keeping what the reached allocations need. */
internal class Retirement(
    private val stack: BufferStack,
    private val view: ViewReads,
    private val notify: (RevertNotice, RetiredEdgeImages) -> Unit,
) {
    /** Retires [superseded], keeping what [roots] reach; returns the released buffers. A refusal changes nothing. */
    fun retire(
        superseded: Collection<WriteBuffer>,
        roots: Collection<Int>,
    ): List<WriteBuffer> {
        val buffers = superseded.distinct()
        checkBufferStates(buffers)
        stack.work.retirements++
        val index = stack.enableRetirement()
        index.flush()
        val segments = RetiredSegments(stack, buffers, index)
        val ordered = segments.ordered
        val allocations = RetirementImages(index, stack.work)
        val closure = mark(allocations, roots, index, segments)
        val droppedNodes = segments.addedNodes - closure.marked
        val droppedEdges = segments.addedEdges - closure.kept
        checkOutsideReferences(index.references, segments.touched, droppedNodes, droppedEdges)
        val audit = DiscardAudit(view, ordered)
        val restored = RetiredEdgeImages(audit.touchedEdges, LinkedHashMap())
        closure.marked.retainAll(segments.addedNodes)
        ordered.forEach { it.keepOnly(closure, index.rows) }
        keepMetadata(buffers, droppedNodes)
        index.refresh(ordered)
        val emptied = ArrayList<WriteBuffer>()
        buffers.forEach { release(it, emptied) }
        removeReleasedChildren(emptied)
        prune(ordered)
        stack.points.refresh(ordered)
        stack.held?.refresh(segments.touched, restored)
        notify(audit.notice(), restored)
        return emptied
    }

    private fun removeReleasedChildren(emptied: List<WriteBuffer>) {
        for (parent in emptied.mapNotNullTo(HashSet()) { it.parent }) {
            parent.committed.removeIf {
                stack.work.committedChildVisits++
                it.state == WriteBuffer.State.DISCARDED
            }
        }
    }

    private fun checkBufferStates(buffers: List<WriteBuffer>) {
        buffers.forEach {
            check(it.state == WriteBuffer.State.HELD || it.state == WriteBuffer.State.COMMITTED) {
                "Buffer in state ${it.state} cannot be retired"
            }
        }
    }

    private fun checkOutsideReferences(
        references: RetirementReferences,
        touched: Set<Segment>,
        droppedNodes: Set<Int>,
        droppedEdges: Set<Int>,
    ) {
        check(droppedNodes.none { references.hasOutsideReference(it, touched) } &&
            droppedEdges.none { references.hasOutsideReference(it, touched, edge = true) }) {
            "A retained write refers to an allocation the retirement drops"
        }
    }

    // A selector may depend on the absence of an endpoint, so finish selection before keeping outside edits.
    private fun mark(
        allocations: RetirementImages,
        roots: Collection<Int>,
        index: RetirementIndex,
        segments: RetiredSegments,
    ): Closure {
        val touched = segments.touched
        val indexed = roots as? RetirementRoots
        check(indexed == null || indexed.excluded == touched) { "Indexed roots belong to another superseded subset" }
        val named = indexed?.let { RetainedAllocations(listOf(it.explicit, it.outside)) } ?: roots.toSet()
        val inspect = indexed?.let { segments.addedNodes + segments.changedNodes }
        val closure = Closure(allocations, index.rows.outsideAllocations(touched), named, inspect)
        if (inspect == null) roots.forEach(closure::reach)
        else inspect.filter(named::contains).forEach(closure::reach)
        val pending = creationRecords(allocations, closure, segments, indexed?.edges.orEmpty())
        selectRequiredContent(closure, pending)
        val dependencies = segments.addedEdges.filter { id ->
            id !in closure.kept && index.references.hasOutsideReference(id, touched, edge = true)
        }
        if (dependencies.isNotEmpty()) {
            for (id in dependencies) {
                val edge = allocations.getAllocatedEdge(id)
                closure.keep(id, edge, enumeration = edge.owner.enumeration)
            }
            pending.removeAll { it.edgeId in closure.kept }
            selectRequiredContent(closure, pending)
        }
        return closure
    }

    private fun selectRequiredContent(closure: Closure, pending: MutableList<Candidate>) {
        closure.drain()
        do {
            pending.removeAll { it.record is NodeRecord && it.record.id in closure.marked }
            val selected =
                pending.filter { it.owner.enumeration?.isRequiredContent(it.record, closure.retained) == true }
            pending.removeAll(selected.toSet())
            selected.forEach { it.keep() }
            closure.drain()
        } while (selected.isNotEmpty())
    }

    private fun creationRecords(
        allocations: RetirementImages,
        closure: Closure,
        segments: RetiredSegments,
        rootedEdges: Set<Int>,
    ): MutableList<Candidate> {
        val pending = ArrayList<Candidate>()
        for (id in segments.addedEdges) {
            val edge = allocations.lookupEdge(id) ?: continue
            if (id in rootedEdges) {
                closure.keep(id, edge)
            } else {
                val (src, dst, tag) = edge.structure
                val properties = edge.properties.mapValues { it.value.value }
                val record = EdgeRecord(src, dst, tag, properties)
                pending += Candidate(record, edge.owner, edgeId = id) { closure.keep(id, edge) }
            }
        }
        for (id in segments.addedNodes) {
            val node = allocations.lookupNode(id) ?: continue
            val record = NodeRecord(id, node.properties.mapValues { it.value.value })
            pending += Candidate(record, node.owner) { closure.reach(id) }
        }
        return pending
    }

    // A metadata write of a superseded buffer stays while the buffer keeps a node or an edge and every node the
    // write names survives; a buffer that keeps nothing keeps no metadata.
    private fun keepMetadata(
        buffers: List<WriteBuffer>,
        droppedNodes: Set<Int>,
    ) {
        val retaining = HashSet<Segment>()
        val all = HashSet<Segment>()
        for (buffer in buffers) {
            val segments = stack.subtreeSegments(buffer)
            all += segments
            if (segments.any { !it.nodes.isEmpty() || !it.edges.isEmpty() }) retaining += segments
        }
        for (segment in all) {
            if (segment !in retaining) {
                stack.points.metadata.remove(segment)
                segment.meta.clear()
                continue
            }
            segment.meta.entries.removeIf { (name, value) ->
                val removed = value != null && segment.capturedReferences(ReferenceSlot(null, name)).also {
                    stack.work.payloadReferenceDecodes += it.size
                }.any { it in droppedNodes }
                if (removed) stack.points.metadata.removeKey(segment, name)
                removed
            }
        }
    }

    // Releases a buffer none of whose subtree keeps a write, children first.
    private fun release(
        buffer: WriteBuffer,
        emptied: MutableList<WriteBuffer>,
    ): Boolean {
        if (buffer.state == WriteBuffer.State.DISCARDED) return true
        var retained = 0
        for (child in buffer.committed) if (!release(child, emptied)) retained++
        if (retained > 0 || !buffer.segments.all(Segment::isEmpty)) return false
        if (buffer.state == WriteBuffer.State.HELD) {
            checkNotNull(stack.held).drop(buffer as HoldableBuffer)
        }
        buffer.state = WriteBuffer.State.DISCARDED
        emptied += buffer
        return true
    }

    private fun prune(segments: List<Segment>) {
        val empty = segments.filterTo(HashSet(), Segment::isEmpty)
        val visible = empty.filterTo(HashSet()) { it.pointOrder >= 0 }
        if (visible.isNotEmpty()) stack.removeSegments(visible)
        empty.forEach {
            stack.retirementIndex?.remove(it)
            it.owner.segments.remove(it)
        }
    }

}

// Only the superseded ownership subtree; no retained all/outside list is built.
internal class RetiredSegments(stack: BufferStack, buffers: Collection<WriteBuffer>, index: RetirementIndex) {
    val touched: Set<Segment> = buffers.flatMapTo(HashSet()) { stack.subtreeSegments(it) }
    val ordered: List<Segment> = touched.onEach { stack.work.retainedSegmentsVisited++ }.sortedBy(index::getOrder)
    val addedNodes: Set<Int> = ordered.flatMapTo(LinkedHashSet()) { it.nodes.added.keys }
    val addedEdges: Set<Int> = ordered.flatMapTo(LinkedHashSet()) { it.edges.added.keys }
    val changedNodes: Set<Int> = ordered.flatMapTo(LinkedHashSet()) { it.nodes.changed.keys }
}

// The reference closure of one retirement: the allocations a root or a kept record names, with the typed direct
// references of each. `retained` is the allocation set the selector sees.
private class Closure(
    private val allocations: RetirementImages,
    outside: Set<Int>,
    roots: Set<Int>,
    private val inspect: Set<Int>?,
) {
    val marked = HashSet<Int>()
    val kept = HashSet<Int>()
    val endpoints = HashSet<Int>()
    private val reached = HashSet<Int>()
    val retained: Set<Int> = RetainedAllocations(listOf(outside, roots, reached))
    private val queue = ArrayDeque<Int>()

    fun reach(id: Int) {
        reached += id
        if (inspect != null && id !in inspect) return
        if (allocations.lookupNode(id) != null) queue += id
    }

    fun drain() {
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (!marked.add(node)) continue
            checkNotNull(allocations.lookupNode(node)).properties.forEach { (name, write) ->
                reachProperty(name, write)
            }
        }
    }

    fun keep(
        id: Int,
        edge: AliveEdge<WrittenValue<PropertyValue>>,
        enumeration: ReferenceEnumeration? = checkNotNull(edge.owner.enumeration) {
            "Only a holdable buffer can be retired"
        },
    ) {
        kept += id
        edge.properties.forEach { (name, write) ->
            reachProperty(name, write)
        }
        enumeration?.inTag(edge.structure.tag)?.let { reachReferences(edge.owner, it) }
        reachEndpoint(edge.structure.src)
        reachEndpoint(edge.structure.dst)
    }

    private fun reachEndpoint(id: Int) {
        endpoints += id
        reach(id)
    }

    private fun reachProperty(
        name: String,
        write: WrittenValue<PropertyValue>,
    ) {
        write.owner.enumeration
            ?.inContent(name, write.value)
            ?.let { reachReferences(write.owner, it) }
    }

    private fun reachReferences(
        owner: WriteBuffer,
        references: Collection<Int>,
    ) {
        owner.stack.work.payloadReferenceDecodes += references.size
        owner.stack.work.retirementPayloadReferenceDecodes += references.size
        references.forEach(::reach)
    }
}

// A creation record of the superseded segments with its final image, the buffer whose codec reads it and what
// keeping it retains.
private class Candidate(
    val record: ContentRecord,
    val owner: WriteBuffer,
    val edgeId: Int? = null,
    val keep: () -> Unit,
)

private fun Segment.keepOnly(closure: Closure, rows: RetirementRows) {
    nodes.added.keys.retainAll(closure.marked)
    nodes.changed.entries.removeIf { (id, changes) ->
        if (id in closure.marked) return@removeIf false
        if (id !in closure.endpoints || changes[PROP_OWNERS] == null) return@removeIf true
        // A partial row must stop hiding earlier writers in the next retirement's selected image.
        if (changes.keys.removeIf { it != PROP_OWNERS }) {
            val key = EntityKey(edge = false, id)
            rows.removeRow(this, key)
            rows.record(this, key, changes.keys)
        }
        false
    }
    nodes.deleted.clear()
    edges.added.keys.retainAll(closure.kept)
    edges.changed.keys.retainAll(closure.kept)
    edges.deleted.clear()
    structures.keys.retainAll(closure.kept)
    relationMembership.keys.retainAll(edges.added.keys + edges.deleted)
}
