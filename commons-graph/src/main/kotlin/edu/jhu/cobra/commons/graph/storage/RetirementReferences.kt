package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-retirement.md#retirementroots

// Direct original references, counted globally and per segment; no projection payload is used as an authority.
internal class RetirementReferences(
    private val work: StorageCounters,
    private val segments: Map<Segment, OriginalSegment>,
) {
    private val names = LinkedHashMap<Int, Long>()
    private val edges = HashMap<Int, Int>()
    private val dirty = LinkedHashSet<Segment>()

    fun mark(segment: Segment, slot: ReferenceSlot) {
        segments.getValue(segment).dirty += slot
        dirty += segment
    }

    fun record(segment: Segment, key: EntityKey) {
        val own = segments.getValue(segment)
        replaceStructural(own, key, segment.structuralReferences(key))
        val writes = if (key.edge) segment.edges else segment.nodes
        val editedEdge = key.edge && (key.id in writes.changed || key.id in writes.deleted)
        if (editedEdge && own.edges.add(key.id)) {
            edges[key.id] = (edges[key.id] ?: 0) + 1
            work.retirementIndexMaintenance++
        }
        if (key.edge && key.id in segment.structures) mark(segment, ReferenceSlot(key, null))
    }

    fun flush() {
        val pending = dirty.iterator()
        while (pending.hasNext()) {
            val segment = pending.next()
            work.flushSegmentVisits++
            val own = segments.getValue(segment)
            for (slot in own.dirty) {
                own.references.remove(slot).orEmpty().forEach { changeName(own, it, -1) }
                work.retirementIndexMaintenance++
                val decoded = segment.decodeReference(slot)
                work.retirementIndexMaintenance += decoded.size
                decoded.forEach { changeName(own, it, 1) }
                own.references[slot] = decoded
            }
            own.dirty.clear()
            pending.remove()
        }
    }

    private fun changeName(own: OriginalSegment, id: Int, delta: Int) {
        work.retirementIndexMaintenance++
        val local = (own.names[id] ?: 0) + delta
        if (local == 0) own.names.remove(id) else own.names[id] = local
        val total = (names[id] ?: 0) + delta
        if (total == 0L) names.remove(id) else names[id] = total
    }

    private fun replaceStructural(own: OriginalSegment, key: EntityKey, values: Set<Int>) {
        val before = own.structural[key].orEmpty()
        (before - values).forEach { changeName(own, it, -1) }
        (values - before).forEach { changeName(own, it, 1) }
        if (values.isEmpty()) own.structural.remove(key) else own.structural[key] = values
    }

    fun hasOutsideReference(id: Int, excluded: Collection<Segment>, edge: Boolean = false): Boolean {
        if (!edge) {
            val count = names[id] ?: return false
            return count > excluded.sumOf { segments[it]?.names?.get(id)?.toLong() ?: 0L }
        }
        val count = edges[id] ?: return false
        return count > excluded.count { id in segments[it]?.edges.orEmpty() }
    }

    fun outsideNames(excluded: Set<Segment>): Set<Int> = object : AbstractSet<Int>() {
        override fun contains(element: Int): Boolean = hasOutsideReference(element, excluded)
        override val size: Int get() = iterator().asSequence().count()
        override fun iterator(): Iterator<Int> = names.keys.filter { contains(it) }.iterator()
    }

    fun refresh(segment: Segment) {
        val own = segments.getValue(segment)
        for (key in own.rows) replaceStructural(own, key, segment.structuralReferences(key))
        for (slot in own.references.keys.toList()) {
            work.retirementIndexMaintenance++
            if (!segment.hasReferenceSlot(slot)) own.references.remove(slot)?.forEach { changeName(own, it, -1) }
        }
    }

    fun removeRow(segment: Segment, key: EntityKey) {
        val own = segments.getValue(segment)
        replaceStructural(own, key, emptySet())
        if (key.edge && own.edges.remove(key.id)) {
            val count = edges.getValue(key.id) - 1
            if (count == 0) edges.remove(key.id) else edges[key.id] = count
            work.retirementIndexMaintenance++
        }
    }

    fun remove(segment: Segment) {
        val own = segments.getValue(segment)
        own.references.values.forEach { values -> values.forEach { changeName(own, it, -1) } }
        dirty.remove(segment)
    }
}
