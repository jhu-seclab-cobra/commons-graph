package edu.jhu.cobra.commons.graph.storage

import java.util.TreeMap

// Design: docs/design-storage-points.md#entitypointindex

internal data class EntityKey(val edge: Boolean, val id: Int)

internal data class PointKey(val entity: EntityKey, val name: String?)

internal class EntityPointWrites {
    val presence = TreeMap<Long, Segment>()
    val properties = HashMap<String, TreeMap<Long, Segment>>()
    val rows = TreeMap<Long, Segment>()
    val suppliedRows = TreeMap<Long, Segment>()

    /** The newest segment that wrote the presence of the entity. */
    fun newestPresence(): Segment? = presence.lastEntry()?.value

    /** The newest segment that wrote property [name]; the newest presence segment when no segment wrote it. */
    fun newest(name: String): Segment? = (properties[name] ?: presence).lastEntry()?.value
}

// The plain view's one per-entity access path to existing segment writes. Values remain in EntityWrites.
internal class EntityPointIndex {
    private val writes = HashMap<EntityKey, EntityPointWrites>()
    private var nextOrder = 0L
    val presenceEffects = EntityPresenceEffects()
    val relationEffects = RelationEffects()
    val metadata = MetadataEffects()

    fun rows(edge: Boolean, id: Int): List<Segment> =
        writes[EntityKey(edge, id)]?.rows?.values?.toList().orEmpty()

    fun suppliedRows(edge: Boolean, id: Int): List<Segment> =
        writes[EntityKey(edge, id)]?.suppliedRows?.values?.toList().orEmpty()

    fun addSuppliedSegment(segment: Segment, order: Long) {
        segment.suppliedOrder = order
        segment.indexRows(writes)
    }

    fun add(segment: Segment, edge: Boolean, id: Int, names: Set<String>) {
        val entity = EntityKey(edge, id)
        segment.recordRow(entity, writes)
        segment.recordPoint(PointKey(entity, null), writes)
        presenceEffects.record(segment, edge)
        names.forEach { segment.recordPoint(PointKey(entity, it), writes) }
    }

    fun change(segment: Segment, edge: Boolean, id: Int, names: Set<String>) {
        val entity = EntityKey(edge, id)
        segment.recordRow(entity, writes)
        names.forEach { segment.recordPoint(PointKey(entity, it), writes) }
    }

    fun delete(segment: Segment, edge: Boolean, id: Int) {
        segment.recordRow(EntityKey(edge, id), writes)
        segment.recordPoint(PointKey(EntityKey(edge, id), null), writes)
        presenceEffects.record(segment, edge)
    }

    fun addSegment(segment: Segment, order: Long = nextOrder++) {
        segment.pointOrder = order
        if (segment.suppliedOrder < 0) segment.suppliedOrder = order
        segment.indexContents(this)
        segment.indexRows(writes)
        metadata.recordSegment(segment)
    }

    fun removeSegment(segment: Segment) {
        metadata.remove(segment)
        relationEffects.remove(segment)
        presenceEffects.remove(segment)
        segment.removePointRows(writes)
    }

    fun refresh(changed: Collection<Segment>) {
        for (segment in changed) {
            if (segment.pointOrder < 0) continue
            val order = segment.pointOrder
            relationEffects.refresh(segment)
            metadata.remove(segment)
            presenceEffects.remove(segment)
            segment.removePointRows(writes)
            if (!segment.isEmpty()) addSegment(segment, order)
        }
    }

    fun segment(edge: Boolean, id: Int, name: String?): Segment? =
        entity(edge, id)?.let { if (name == null) it.newestPresence() else it.newest(name) }

    /** The point writes of one entity, for a read that needs its presence segment and a property segment. */
    fun entity(edge: Boolean, id: Int): EntityPointWrites? = writes[EntityKey(edge, id)]
}

// Selects plain presence writes by entity kind at the existing point order.
internal class EntityPresenceEffects {
    private val nodes = TreeMap<Long, Segment>()
    private val edges = TreeMap<Long, Segment>()

    fun record(
        segment: Segment,
        edge: Boolean,
    ) {
        byKind(edge).putIfAbsent(segment.pointOrder, segment)
    }

    fun remove(segment: Segment) {
        val order = segment.pointOrder
        if (order < 0) return
        nodes.remove(order)
        edges.remove(order)
    }

    fun segments(edge: Boolean): Collection<Segment> = byKind(edge).values

    private fun byKind(edge: Boolean): TreeMap<Long, Segment> = if (edge) edges else nodes
}

// The existing selected relation buckets and their reverse-handle lifecycle; owned once by the point index.
internal class RelationEffects {
    private val relations = HashMap<RelationKey, LinkedHashMap<Segment, RelationBlock>>()
    private val suppliedRelations = HashMap<RelationKey, LinkedHashMap<Segment, RelationBlock>>()
    fun record(segment: Segment, id: Int, membership: RelationMembership) {
        val ordinal = segment.relationMembership[id]?.ordinal ?: segment.nextRelationOrdinal++
        segment.relationMembership[id] = membership.copy(ordinal = ordinal)
        recordRelation(segment, id, membership.incoming)
        recordRelation(segment, id, membership.outgoing)
        membership.exact?.let { recordRelation(segment, id, it) }
        recordRelation(segment, id, membership.incoming.copy(group = membership.group))
        recordRelation(segment, id, membership.outgoing.copy(group = membership.group))
        val pair = EdgeRelationKey(membership.outgoing.source, membership.incoming.destination)
        recordRelation(segment, id, pair)
        recordRelation(segment, id, pair.copy(tag = membership.tag))
    }

    private fun recordRelation(segment: Segment, id: Int, key: RelationKey) {
        if (segment.view != SegmentView.SUPPLIED) {
            segment.plainRelations += key
            relations.getOrPut(key, ::LinkedHashMap)
                .getOrPut(segment.relationIdentity) { RelationBlock(segment, LinkedHashSet()) }.records += id
        }
        if (segment.view != SegmentView.PLAIN) {
            segment.suppliedRelations += key
            suppliedRelations.getOrPut(key, ::LinkedHashMap)
                .getOrPut(segment.relationIdentity) { RelationBlock(segment, LinkedHashSet()) }.records += id
        }
    }

    fun relations(key: RelationKey): Collection<RelationBlock> = relations[key]?.values.orEmpty()

    fun suppliedRelations(key: RelationKey): Collection<RelationBlock> = suppliedRelations[key]?.values.orEmpty()

    // A held copy or a surviving raw segment replaces only its existing blocks, without moving their positions.
    fun replaceSupplied(previous: Segment, replacement: Segment) {
        replaceRelations(suppliedRelations, previous.suppliedRelations, replacement.suppliedRelations, replacement)
    }

    private fun replaceRelations(
        buckets: MutableMap<RelationKey, LinkedHashMap<Segment, RelationBlock>>,
        previous: MutableSet<RelationKey>,
        replacement: MutableSet<RelationKey>,
        segment: Segment,
    ) {
        val keys = previous.toList()
        previous.clear()
        for (key in keys) {
            val bucket = buckets.getValue(key)
            val block = bucket.getValue(segment.relationIdentity)
            val retained = block.records.filterTo(LinkedHashSet()) {
                it in segment.edges.added || it in segment.edges.deleted
            }
            if (retained.isEmpty()) {
                bucket.remove(segment.relationIdentity)
                if (bucket.isEmpty()) buckets.remove(key)
            } else {
                bucket[segment.relationIdentity] = RelationBlock(segment, retained)
                replacement += key
            }
        }
    }

    fun remove(segment: Segment) {
        val projections = listOf(relations to segment.plainRelations, suppliedRelations to segment.suppliedRelations)
        for ((buckets, keys) in projections) {
            for (key in keys) {
                val bucket = buckets.getValue(key)
                bucket.remove(segment.relationIdentity)
                if (bucket.isEmpty()) buckets.remove(key)
            }
            keys.clear()
        }
    }

    fun refresh(segment: Segment) {
        replaceRelations(relations, segment.plainRelations, segment.plainRelations, segment)
        replaceSupplied(segment, segment)
    }
}

// Segment enumeration retains no state outside the existing entity entries and reverse keys.
private fun Segment.recordRow(entity: EntityKey, writes: MutableMap<EntityKey, EntityPointWrites>) {
    rowKeys += entity
    val entry = writes.getOrPut(entity, ::EntityPointWrites)
    if (view != SegmentView.SUPPLIED) entry.rows[pointOrder] = this
    if (view != SegmentView.PLAIN) entry.suppliedRows[suppliedOrder] = this
}

private fun Segment.indexRows(writes: MutableMap<EntityKey, EntityPointWrites>) {
    for ((edge, effects) in listOf(false to nodes, true to edges)) {
        for (id in effects.added.keys + effects.changed.keys + effects.deleted) recordRow(EntityKey(edge, id), writes)
    }
}

private fun Segment.removeRows(writes: MutableMap<EntityKey, EntityPointWrites>) {
    for (key in rowKeys) {
        val entry = writes[key] ?: continue
        entry.rows.remove(pointOrder)
        entry.suppliedRows.remove(suppliedOrder)
        if (entry.rows.isEmpty() && entry.suppliedRows.isEmpty() && entry.properties.isEmpty()) writes.remove(key)
    }
    rowKeys.clear()
}

private fun Segment.recordPoint(key: PointKey, writes: MutableMap<EntityKey, EntityPointWrites>) {
    check(pointOrder >= 0)
    if (pointKeys.add(key)) {
        val entity = writes.getOrPut(key.entity, ::EntityPointWrites)
        val history = key.name?.let { entity.properties.getOrPut(it, ::TreeMap) } ?: entity.presence
        history[pointOrder] = this
    }
}

private fun Segment.indexContents(points: EntityPointIndex) {
    for ((edge, effects) in listOf(false to nodes, true to edges)) {
        effects.added.forEach { (id, values) -> points.add(this, edge, id, values.keys) }
        effects.changed.forEach { (id, values) -> points.change(this, edge, id, values.keys) }
        effects.deleted.forEach { points.delete(this, edge, it) }
    }
}

private fun Segment.removePointRows(writes: MutableMap<EntityKey, EntityPointWrites>) {
    removeRows(writes)
    for (key in pointKeys) {
        writes[key.entity]?.let { entity ->
            val history = key.name?.let(entity.properties::get) ?: entity.presence
            history?.remove(pointOrder)
            if (key.name != null && history?.isEmpty() == true) entity.properties.remove(key.name)
            if (entity.presence.isEmpty() && entity.properties.isEmpty() && entity.suppliedRows.isEmpty())
                writes.remove(key.entity)
        }
    }
    pointKeys.clear()
    pointOrder = -1L
}
