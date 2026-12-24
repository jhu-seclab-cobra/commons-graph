package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-retirement.md#retirementindex

internal data class ReferenceSlot(val entity: EntityKey?, val name: String?)

// Reverse handles of one original segment. Projections never register or change its lifetime.
internal class OriginalSegment(val order: Long) {
    val rows = LinkedHashSet<EntityKey>()
    val properties = HashMap<EntityKey, MutableSet<String>>()
    val references = LinkedHashMap<ReferenceSlot, List<Int>>()
    val dirty = LinkedHashSet<ReferenceSlot>()
    val structural = HashMap<EntityKey, Set<Int>>()
    val names = HashMap<Int, Int>()
    val edges = HashSet<Int>()

    fun lookupReferences(slot: ReferenceSlot): List<Int>? = if (slot in dirty) null else references[slot]
}

// Original-segment lifetime and write registration; row selection and reference membership have separate owners.
internal class RetirementIndex(private val work: StorageCounters) {
    private val segments = HashMap<Segment, OriginalSegment>()
    val rows = RetirementRows(work, segments)
    val references = RetirementReferences(work, segments)
    private var nextOrder = 0L

    fun getOrder(segment: Segment): Long = segments.getValue(segment).order

    fun register(segment: Segment) {
        if (segments.putIfAbsent(segment, OriginalSegment(nextOrder)) == null) {
            nextOrder++
            work.retirementIndexMaintenance++
        }
    }

    fun seed(segment: Segment) {
        register(segment)
        for ((edge, writes) in listOf(false to segment.nodes, true to segment.edges)) {
            for ((id, values) in writes.added) record(segment, edge, id, values.keys)
            for ((id, values) in writes.changed) record(segment, edge, id, values.keys)
            for (id in writes.deleted) record(segment, edge, id, emptySet())
        }
        segment.meta.keys.forEach { metadata(segment, it) }
    }

    fun record(segment: Segment, edge: Boolean, id: Int, properties: Set<String>) {
        val key = EntityKey(edge, id)
        rows.record(segment, key, properties)
        for (name in properties) references.mark(segment, ReferenceSlot(key, name))
        references.record(segment, key)
    }

    fun metadata(segment: Segment, name: String) = references.mark(segment, ReferenceSlot(null, name))

    fun lookupReferences(segment: Segment, slot: ReferenceSlot): List<Int>? = segments[segment]?.lookupReferences(slot)

    fun flush() = references.flush()

    // The node IDs the original writes of [segment] name, as a live view of its reverse handles; a dirty segment is
    // flushed first. A membership test costs one lookup, and no payload is enumerated.
    fun namedBy(segment: Segment): Set<Int> {
        val own = segments.getValue(segment)
        if (own.dirty.isNotEmpty()) flush()
        return own.names.keys
    }

    fun refresh(changed: Collection<Segment>) {
        for (segment in changed) {
            for (removed in rows.refresh(segment)) references.removeRow(segment, removed)
            references.refresh(segment)
        }
    }

    fun remove(segment: Segment) {
        val own = segments[segment] ?: return
        own.rows.toList().forEach {
            rows.removeRow(segment, it)
            references.removeRow(segment, it)
        }
        references.remove(segment)
        segments.remove(segment)
        work.retirementIndexMaintenance++
    }
}
