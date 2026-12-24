package edu.jhu.cobra.commons.graph.storage

import java.util.TreeMap

// Design: docs/design-storage-retirement.md#retirementindex

internal class OriginalRow {
    val presence = TreeMap<Long, Segment>()
    val properties = LinkedHashMap<String, TreeMap<Long, Segment>>()
    var allocator: Segment? = null
}

// Presence/property writer histories, with reverse keys for removing one original segment without scanning others.
internal class RetirementRows(
    private val work: StorageCounters,
    private val segments: Map<Segment, OriginalSegment>,
) {
    val entries = LinkedHashMap<EntityKey, OriginalRow>()

    fun record(segment: Segment, key: EntityKey, properties: Set<String>) {
        val own = segments.getValue(segment)
        val writes = if (key.edge) segment.edges else segment.nodes
        val entry = entries.getOrPut(key, ::OriginalRow)
        own.rows += key
        work.retirementIndexMaintenance++
        if (writes.presence(key.id) != null) entry.presence[own.order] = segment
        if (key.id in writes.added) entry.allocator = segment
        own.properties.getOrPut(key, ::LinkedHashSet).addAll(properties)
        for (name in properties) {
            work.retirementIndexMaintenance++
            entry.properties.getOrPut(name, ::TreeMap)[own.order] = segment
        }
    }

    fun outsideAllocations(excluded: Set<Segment>): Set<Int> = object : AbstractSet<Int>() {
        override fun contains(element: Int): Boolean {
            val entry = entries[EntityKey(false, element)]
            val eligible = entry?.allocator != null && entry.allocator !in excluded
            val selected = if (eligible) entry.presence.descendingMap().values.firstOrNull {
                work.retainedSegmentsVisited++
                it !in excluded
            } else null
            return selected?.nodes?.presence(element) == true
        }
        override val size: Int get() = iterator().asSequence().count()
        override fun iterator(): Iterator<Int> = entries.keys.asSequence().filter { !it.edge }
            .map { it.id }.filter { contains(it) }.toList().iterator()
    }

    fun refresh(segment: Segment): List<EntityKey> {
        val own = segments.getValue(segment)
        val removed = ArrayList<EntityKey>()
        for (key in own.rows.toList()) {
            work.retirementIndexMaintenance++
            val writes = if (key.edge) segment.edges else segment.nodes
            if (key.id !in writes.added && key.id !in writes.changed && key.id !in writes.deleted) {
                removeRow(segment, key)
                removed += key
            } else if (writes.presence(key.id) == null) entries.getValue(key).presence.remove(own.order)
        }
        return removed
    }

    fun removeRow(segment: Segment, key: EntityKey) {
        val own = segments.getValue(segment)
        val entry = entries.getValue(key)
        entry.presence.remove(own.order)
        for (name in own.properties.remove(key).orEmpty()) {
            val history = entry.properties.getValue(name)
            if (history.remove(own.order) != null) work.retirementIndexMaintenance++
            if (history.isEmpty()) entry.properties.remove(name)
        }
        if (entry.allocator === segment) entry.allocator = null
        if (entry.presence.isEmpty() && entry.properties.isEmpty()) entries.remove(key)
        own.rows.remove(key)
    }
}
