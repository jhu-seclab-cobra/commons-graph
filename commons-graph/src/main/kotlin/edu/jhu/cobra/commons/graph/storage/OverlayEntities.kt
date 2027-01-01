package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite

// Design: docs/design-storage-interpretation.md#overlay-entity-reads-and-writes

// The underlying storage's operations on one entity kind, in storage IDs.
internal open class BaseEntities(
    val ids: () -> Set<Int>,
    val contains: (Int) -> Boolean,
    val properties: (Int) -> Map<String, PropertyValue>,
    val property: (Int, String) -> PropertyValue?,
    val change: context(GraphWrite<*>) (Int, ContentUpdates) -> Unit,
    val delete: context(GraphWrite<*>) (Int) -> Unit,
) {
    /** The inherited property before the buffered edits are applied; ordinary properties keep their visible value. */
    open fun inheritedProperty(
        id: Int,
        name: String,
        value: PropertyValue,
        edited: Set<String>,
    ): PropertyValue? = value
}

// One entity kind read and written in logical IDs. Plain reads use the point index to select segments.
// Supplied reads report the segments that contributed to the result.
internal class OverlayEntities(
    internal val stack: BufferStack,
    internal val ids: LogicalIds,
    private val edge: Boolean,
    internal val writesOf: (Segment) -> EntityWrites,
    internal val base: BaseEntities,
) {
    fun ids(observe: ((Segment) -> Unit)?): Set<Int> {
        val stored = ids.logicalSet(base.ids())
        val selected = stack.points.presenceEffects.segments(edge)
        if (selected.isEmpty()) return stored
        return selected.fold(LinkedHashSet(stored)) { result, segment ->
            observe?.invoke(segment)
            val writes = writesOf(segment)
            result.apply {
                addAll(writes.added.keys)
                removeAll(writes.deleted)
            }
        }
    }

    fun contains(id: Int): Boolean =
        stack.points.segment(edge, id, null)?.let { writesOf(it).presence(id) }
            ?: (ids.baseOf(id)?.let(base.contains) == true)

    inline fun containsIn(
        id: Int,
        segments: List<Segment>,
        observe: (Segment) -> Unit,
    ): Boolean {
        for (segment in segments.asReversed()) {
            val presence = writesOf(segment).presence(id)
            if (presence != null) {
                observe(segment)
                return presence
            }
        }
        return ids.baseOf(id)?.let(base.contains) == true
    }

    fun properties(id: Int): Map<String, PropertyValue> = propertiesIn(id, stack.points.rows(edge, id)) {}

    inline fun propertiesIn(
        id: Int,
        segments: List<Segment>,
        observe: (Segment) -> Unit,
    ): Map<String, PropertyValue> {
        val changes = ArrayList<Map<String, PropertyValue?>>()
        val added = newestAdd(id, segments, changes, observe)
        if (added == null && changes.isEmpty()) return base.properties(ids.baseOrThrow(id))
        val edits = LinkedHashMap<String, PropertyValue?>()
        changes.asReversed().forEach(edits::putAll)
        val result = HashMap(added ?: base.properties(ids.baseOrThrow(id)))
        if (added == null) inheritProperties(id, result, edits.keys)
        result.applyChange(edits)
        return result
    }

    private fun inheritProperties(
        id: Int,
        result: MutableMap<String, PropertyValue>,
        edited: Set<String>,
    ) {
        val storedId = ids.baseOrThrow(id)
        for (name in result.keys.toList()) {
            val inherited = base.inheritedProperty(storedId, name, result.getValue(name), edited)
            if (inherited == null) result.remove(name) else result[name] = inherited
        }
    }

    fun property(id: Int, name: String): PropertyValue? =
        selectProperty(id, name) { stored, _ -> base.property(stored, name) }

    inline fun selectProperty(
        id: Int,
        name: String,
        storedValue: (Int, EntityPointWrites?) -> PropertyValue?,
    ): PropertyValue? {
        val entity = stack.points.entity(edge, id)
        val presence = entity?.newestPresence()
        val selected = entity?.newest(name)
        return when {
            presence != null && (selected == null || presence.pointOrder >= selected.pointOrder) -> {
                val writes = writesOf(presence)
                if (id in writes.deleted) throw EntityNotExistException(id)
                writes.added[id]?.get(name)
            }
            selected != null -> writesOf(selected).changed[id]?.get(name)
            else -> storedValue(ids.baseOrThrow(id), entity)
        }
    }

    context(scope: GraphWrite<*>)
    fun change(
        id: Int,
        properties: Map<String, PropertyValue?>,
    ) {
        scope.checkWrite()
        if (stack.top != null && !contains(id)) throw EntityNotExistException(id)
        changeExisting(id, properties)
    }

    /** The caller already resolved the entity, for example to validate the edge's tag. */
    context(scope: GraphWrite<*>)
    fun changeExisting(
        id: Int,
        properties: Map<String, PropertyValue?>,
    ) {
        scope.checkWrite()
        if (stack.top == null) {
            base.change(ids.baseOrThrow(id), properties)
        } else {
            val segment = stack.target()
            val writes = writesOf(segment)
            val added = writes.added[id]
            if (added != null) {
                added.applyChange(properties)
            } else {
                writes.changed.getOrPut(id, ::LinkedHashMap) += properties
            }
            stack.work.retirementIndexWrites += properties.size
            stack.retirementIndex?.record(segment, edge, id, properties.keys)
            stack.points.change(segment, edge, id, properties.keys)
        }
    }

    context(scope: GraphWrite<*>)
    fun delete(id: Int) {
        scope.checkWrite()
        if (stack.top == null) {
            // The binding stays: a deleted stored entity may return under its logical ID when the storage reverts.
            base.delete(ids.baseOrThrow(id))
        } else {
            if (!contains(id)) throw EntityNotExistException(id)
            val segment = stack.target()
            writesOf(segment).deleted += id
            stack.work.retirementIndexWrites++
            stack.retirementIndex?.record(segment, edge, id, emptySet())
            stack.points.delete(segment, edge, id)
        }
    }

    // Collects the changes of [id] newest first, up to the segment that adds it; that segment's properties, or null
    // when [id] is an entity of the underlying storage.
    inline fun newestAdd(
        id: Int,
        segments: List<Segment>,
        changes: MutableList<Map<String, PropertyValue?>>,
        observe: (Segment) -> Unit,
    ): Map<String, PropertyValue>? {
        for (segment in segments.asReversed()) {
            val writes = writesOf(segment)
            if (id in writes.deleted) throw EntityNotExistException(id)
            writes.changed[id]?.let {
                changes.add(it)
                observe(segment)
            }
            writes.added[id]?.let {
                observe(segment)
                return it
            }
        }
        return null
    }
}

// Applies a property change: a null value deletes the property.
internal fun MutableMap<String, PropertyValue>.applyChange(change: Map<String, PropertyValue?>) =
    change.forEach { (name, value) -> if (value == null) remove(name) else put(name, value) }
