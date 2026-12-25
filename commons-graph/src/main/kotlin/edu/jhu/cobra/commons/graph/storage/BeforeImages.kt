package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-storage-interpretation.md#before-images

/** Reads before-image values from the underlying storage, or from a held projection for a node only it added. */
internal class StoredValues(
    private val base: ContentStorage,
    private val nodeIds: LogicalIds,
    private val edgeIds: LogicalIds,
    private val points: EntityPointIndex? = null,
) {
    internal var nodeProjectionReadForTest: ((Segment) -> Unit)? = null
    /** Reads the stored properties of node [id]; null for a node without a storage ID. */
    fun storedNode(id: Int): ((String) -> PropertyValue?)? {
        val stored = nodeIds.baseOf(id) ?: return null
        val present = base.containsNode(stored)
        return { name -> if (present) base.nodeContent(stored, name) else null }
    }

    /** Like [storedNode], but reads a node without a storage ID from the projection that holds it. */
    fun node(id: Int): (String) -> PropertyValue? {
        storedNode(id)?.let { return it }
        val image = points?.rows(edge = false, id = id)?.firstNotNullOfOrNull {
            nodeProjectionReadForTest?.invoke(it)
            if (it.view == SegmentView.PLAIN) it.nodes.added[id] else null
        }
        return { name -> image?.get(name) }
    }

    /** The reader of the stored properties of edge [id]; null for an edge not stored or a property it lacks. */
    fun edge(id: Int): (String) -> PropertyValue? {
        val stored = edgeIds.baseOf(id)?.takeIf(base::containsEdge)
        return { name -> stored?.let { base.writeTargetEdgeContent(it, name) } }
    }

    /** The stored value of metadata [name]. */
    fun meta(name: String): IValue? = base.getMeta(name)
}

/** For each key a holdable buffer wrote, the value the view showed before; a null image records an absent key. */
internal class BeforeImages {
    val nodes = LinkedHashMap<Int, MutableMap<String, PropertyValue?>>()
    val edges = LinkedHashMap<Int, MutableMap<String, PropertyValue?>>()
    val meta = LinkedHashMap<String, IValue?>()

    private fun pin(key: EntityKey, name: String, read: Lazy<(String) -> PropertyValue?>) {
        val row = (if (key.edge) edges else nodes).getOrPut(key.id, ::LinkedHashMap)
        if (name !in row) row[name] = read.value(name)
    }

    companion object {
        // Only the moved keys can replace a value seen by an open writer. A moved addition replaces its whole row.
        fun pinMoved(stack: BufferStack, moved: Segment) {
            val open = stack.top?.root as? HoldableBuffer ?: return
            val stored = stack.visibleValues
            fun pins(segment: Segment): BeforeImages? {
                stack.work.pinMovedVisits++
                if (segment.owner.root !== open) return null
                return open.pins.getOrPut(segment, ::BeforeImages)
            }
            pinAdditions(moved, stack, ::pins)
            pinChanges(moved.nodes, stack.points, ::pins, stored::node, edge = false)
            pinChanges(moved.edges, stack.points, ::pins, stored::edge, edge = true)
            for (name in moved.meta.keys) {
                for (segment in stack.points.metadata.getSegments(name)) {
                    val images = pins(segment) ?: continue
                    if (name !in images.meta) images.meta[name] = stored.meta(name)
                }
            }
        }

        private fun pinAdditions(moved: Segment, stack: BufferStack, pins: (Segment) -> BeforeImages?) {
            for (id in moved.nodes.added.keys) {
                val rows = stack.points.entity(edge = false, id = id)?.rows?.values ?: continue
                val read by lazy(LazyThreadSafetyMode.NONE) { stack.visibleValues.node(id) }
                for (segment in rows) {
                    val images = pins(segment) ?: continue
                    val names = segment.nodes.changed[id]?.keys.orEmpty()
                    val row = images.nodes.getOrPut(id, ::LinkedHashMap)
                    for (name in names) if (name !in row) row[name] = read(name)
                }
            }
        }

        private fun pinChanges(
            moved: EntityWrites,
            points: EntityPointIndex,
            pins: (Segment) -> BeforeImages?,
            stored: (Int) -> ((String) -> PropertyValue?),
            edge: Boolean,
        ) {
            for ((id, changes) in moved.changed) {
                val history = points.entity(edge, id)?.properties ?: continue
                val key = EntityKey(edge, id)
                val read = lazy(LazyThreadSafetyMode.NONE) { stored(id) }
                for (name in changes.keys) {
                    for (segment in history[name]?.values.orEmpty()) {
                        pins(segment)?.pin(key, name, read)
                    }
                }
            }
        }

        /** The segments of the open buffer's family, oldest first, and the images of the keys they wrote. */
        fun select(input: SelectionInput): Selection {
            val pending = Pending(BeforeImages(), input.stored)
            val own = collectSuffix(input, pending)
            pending.nodes.resolve()
            pending.edges.resolve()
            if (pending.nodes.waiting) {
                for (projection in input.projections) {
                    pending.nodes.projected(projection)
                    if (!pending.nodes.waiting) break
                }
            }
            return Selection(own, pending.images)
        }

        // The segments of the family after the projections, oldest first, with the key each wrote collected into
        // [pending].
        private fun collectSuffix(
            input: SelectionInput,
            pending: Pending,
        ): List<Segment> {
            val own = ArrayList<Segment>()
            for (index in input.segments.indices) {
                val segment = input.segments[index]
                if (segment !in input.family) continue
                own += segment
                val pinned = input.pins[segment]
                pending.nodes.collect(segment.nodes.changed, pinned?.nodes)
                pending.edges.collect(segment.edges.changed, pinned?.edges)
                for (name in segment.meta.keys) {
                    if (name !in pending.images.meta) {
                        pending.images.meta[name] = pinned?.meta.valueOr(name, input.stored::meta)
                    }
                }
            }
            return own
        }
    }
}

/** Hold reads the open family in write order and any needed [projections] in hold order. */
internal class SelectionInput(
    val segments: List<Segment>,
    val projections: Sequence<Segment>,
    val family: Set<Segment>,
    val pins: Map<Segment, BeforeImages>,
    val stored: StoredValues,
)

// The images of one selection and the keys of its nodes and edges still waiting for a value.
private class Pending(
    val images: BeforeImages,
    stored: StoredValues,
) {
    val nodes = Unresolved(images.nodes, stored::storedNode)
    val edges = Unresolved(images.edges, stored::edge)
}

/** The segments a hold takes, oldest first, and the images of the keys they wrote. */
internal class Selection(val own: List<Segment>, val images: BeforeImages)

// The keys that have no image and no pin, per entity, collected across the records of one hold so that [resolve]
// reads each entity once; a collected key holds a null image until then. [stored] has no reader for a node that only
// a projection holds; [projected] fills such a node from the projection that added it.
internal class Unresolved(
    private val images: MutableMap<Int, MutableMap<String, PropertyValue?>>,
    private val stored: (Int) -> ((String) -> PropertyValue?)?,
) {
    private val missing = LinkedHashMap<Int, MutableList<String>>()

    /** Whether a collected entity still waits for its value. */
    val waiting: Boolean get() = missing.isNotEmpty()

    fun collect(
        written: Map<Int, Map<String, PropertyValue?>>,
        pinned: Map<Int, Map<String, PropertyValue?>>?,
    ) {
        for ((id, change) in written) {
            val entity = images.getOrPut(id, ::LinkedHashMap)
            val pin = pinned?.get(id)
            for (name in change.keys) {
                if (name in entity) continue
                entity[name] = null
                if (pin != null && name in pin) entity[name] = pin[name] else missing.getOrPut(id, ::ArrayList) += name
            }
        }
    }

    fun resolve() {
        val iterator = missing.iterator()
        for ((id, names) in iterator) {
            val read = stored(id) ?: continue
            val entity = images.getValue(id)
            names.forEach { entity[it] = read(it) }
            iterator.remove()
        }
    }

    fun projected(segment: Segment) {
        val iterator = missing.iterator()
        for ((id, names) in iterator) {
            val properties = segment.nodes.added[id] ?: continue
            val entity = images.getValue(id)
            names.forEach { entity[it] = properties[it] }
            iterator.remove()
        }
    }
}

// The value [pin] holds for [name], even a null one that records an absent key; [stored] when it holds none.
private inline fun <T> Map<String, T?>?.valueOr(
    name: String,
    stored: (String) -> T?,
): T? = if (this != null && name in this) this[name] else stored(name)
