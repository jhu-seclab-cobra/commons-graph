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

    /** Pins each key of [segment] that [moved] changes or whose node [moved] adds; an earlier pin of a key stays. */
    fun pin(
        segment: Segment,
        moved: Segment,
        stored: StoredValues,
    ) {
        nodes.record(segment.nodes.changed.restrictTo(moved.nodes.changed), null, stored::node)
        nodes.record(segment.nodes.changed.filterKeys(moved.nodes.added::containsKey), null, stored::node)
        edges.record(segment.edges.changed.restrictTo(moved.edges.changed), null, stored::edge)
        segment.meta.keys.filter(moved.meta::containsKey).forEach { if (it !in meta) meta[it] = stored.meta(it) }
    }

    companion object {
        /** Calls [pin] for every segment of the open buffer; call it before [moved] takes effect. */
        fun pinMoved(
            stack: BufferStack,
            moved: Segment,
        ) {
            val open = stack.top?.root as? HoldableBuffer ?: return
            val stored = stack.visibleValues
            for (segment in stack.segments) {
                stack.work.pinMovedVisits++
                if (segment.owner.root === open) open.pins.getOrPut(segment, ::BeforeImages).pin(segment, moved, stored)
            }
        }

        /** The segments of the open buffer's family, oldest first, and the images of the keys they wrote. */
        fun select(input: SelectionInput): Selection {
            val pending = Pending(BeforeImages(), input.stored)
            val own = collectSuffix(input, pending)
            pending.nodes.resolve()
            pending.edges.resolve()
            for (index in 0 until input.projected) {
                if (!pending.nodes.waiting) break
                pending.nodes.projected(input.segments[index])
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
            for (index in input.projected until input.segments.size) {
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

/** The inputs of a hold selection; the first [projected] of [segments] are the held buffers' projections. */
internal class SelectionInput(
    val segments: List<Segment>,
    val projected: Int,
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

// Fills each key of [written] that has no image yet with the value [pinned] holds, else the value [stored] reads;
// [stored] resolves an entity once.
private fun MutableMap<Int, MutableMap<String, PropertyValue?>>.record(
    written: Map<Int, Map<String, PropertyValue?>>,
    pinned: Map<Int, Map<String, PropertyValue?>>?,
    stored: (Int) -> ((String) -> PropertyValue?)?,
) = Unresolved(this, stored).apply { collect(written, pinned) }.resolve()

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

private fun Map<Int, Map<String, PropertyValue?>>.restrictTo(
    moved: Map<Int, Map<String, PropertyValue?>>,
): Map<Int, Map<String, PropertyValue?>> =
    entries.mapNotNull { (id, change) ->
        val keys = moved[id]?.keys ?: return@mapNotNull null
        change.filterKeys(keys::contains).takeIf { it.isNotEmpty() }?.let { id to it }
    }.toMap()
