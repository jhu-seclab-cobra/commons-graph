package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-retirement.md#retirementimages

internal class RetirementNode(
    val owner: WriteBuffer,
    val properties: Map<String, WrittenValue<PropertyValue>>,
)

// Only final images actually selected by the retirement; values and their last writing codecs stay paired.
internal class RetirementImages(private val index: RetirementIndex, private val work: StorageCounters) {
    private val nodes = HashMap<Int, RetirementNode?>()
    private val edges = HashMap<Int, AliveEdge<WrittenValue<PropertyValue>>?>()

    fun lookupNode(id: Int): RetirementNode? {
        if (id !in nodes) {
            val key = EntityKey(false, id)
            nodes[id] = findLiveAllocator(key)?.let { RetirementNode(it.owner, properties(key, index.getOrder(it))) }
        }
        return nodes[id]
    }

    fun lookupEdge(id: Int): AliveEdge<WrittenValue<PropertyValue>>? {
        if (id !in edges) {
            val key = EntityKey(true, id)
            edges[id] = findLiveAllocator(key)?.let { edgeImage(key, it) }
        }
        return edges[id]
    }

    fun getAllocatedEdge(id: Int): AliveEdge<WrittenValue<PropertyValue>> {
        lookupEdge(id)?.let { return it }
        val key = EntityKey(edge = true, id)
        val allocator = checkNotNull(index.rows.entries[key]?.allocator) { "Missing allocation for edited edge $id" }
        return edgeImage(key, allocator)
    }

    private fun edgeImage(key: EntityKey, allocator: Segment): AliveEdge<WrittenValue<PropertyValue>> =
        AliveEdge(allocator.structures.getValue(key.id), properties(key, index.getOrder(allocator)), allocator.owner)

    private fun findLiveAllocator(key: EntityKey): Segment? {
        val entry = index.rows.entries[key]
        val latest = entry?.presence?.lastEntry()?.value
        return if (entry?.allocator == null || latest == null) null else {
            work.retainedSegmentsVisited++
            val writes = if (key.edge) latest.edges else latest.nodes
            entry.allocator.takeIf { writes.presence(key.id) == true }
        }
    }

    private fun properties(
        key: EntityKey,
        addedAt: Long,
    ): MutableMap<String, WrittenValue<PropertyValue>> {
        val result = LinkedHashMap<String, WrittenValue<PropertyValue>>()
        for ((name, history) in index.rows.entries.getValue(key).properties) {
            val selected = history.lastEntry()?.takeIf { it.key >= addedAt } ?: continue
            val segment = selected.value
            val writes = if (key.edge) segment.edges else segment.nodes
            work.retainedSegmentsVisited++
            val value = writes.added[key.id]?.get(name) ?: writes.changed[key.id]?.get(name)
            if (value != null) result[name] = WrittenValue(value, segment.owner)
        }
        return result
    }
}
