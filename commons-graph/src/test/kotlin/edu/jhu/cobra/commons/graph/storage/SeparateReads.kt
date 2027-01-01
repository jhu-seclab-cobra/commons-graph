/**
 * An independent reference for the point reads of an [InterpretationStorage]: it finds the presence, the tag and the
 * anchor of an edge with separate lookups, and takes each stored value from the IValue layer selectors of
 * [LayeredStorageImpl], which the content reads of the view do not use.
 *
 * While it reads, it counts in [SeparateReads.reached] the branch of the view's selection that the current state
 * leads to. The counts are states seen by this reference, not an instrumentation of the view.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.value.IValue

/** The field reads of a view that [IStorage] does not declare, as detached values. */
internal interface FieldReads {
    fun nodeContent(id: Int, name: String): IValue?
    fun edgeContent(id: Int, name: String, layer: StorageLayer): IValue?

    /** One reader for several names of edge [id]. */
    fun edgeRun(id: Int): (String) -> IValue?
}

/** The field reads of [view] itself. */
internal class DirectFieldReads(private val view: InterpretationStorage) : FieldReads {
    override fun nodeContent(id: Int, name: String): IValue? = view.getNodeContent(id, name)?.snapshot()

    override fun edgeContent(id: Int, name: String, layer: StorageLayer): IValue? =
        view.getEdgeContent(id, name, layer)?.snapshot()

    override fun edgeRun(id: Int): (String) -> IValue? = view.edgeProperties(id)
}

/** The branches of the view's structure, content and layer selection. */
internal enum class ReadBranch {
    STRUCTURE_RESTORED,
    STRUCTURE_DELETED_IN_BUFFER,
    STRUCTURE_ADDED_IN_BUFFER,
    STRUCTURE_STORED,
    STRUCTURE_STORED_MISSING,

    VALUE_RESTORED,
    VALUE_DELETED_IN_BUFFER,
    VALUE_ADDED_IN_BUFFER,
    VALUE_EDITED_IN_BUFFER,
    VALUE_STORED_WITHOUT_BUFFER,

    INHERITED_WITHOUT_FAMILIES,
    INHERITED_MISSING_EDGE,
    INHERITED_ORDINARY_NAME,
    INHERITED_ANCHOR_IN_BUFFER,
    INHERITED_ANCHOR_IN_ACTIVE,
    INHERITED_ANCHOR_NOT_LOCAL,

    LAYER_VISIBLE,
    LAYER_VISIBLE_MISSING_EDGE,
    LAYER_FROZEN,
    LAYER_FROZEN_UNSTORED_EDGE,
    LAYER_ACTIVE_ADDED,
    LAYER_ACTIVE_ADDED_AND_DELETED,
    LAYER_ACTIVE_DELETED,
    LAYER_ACTIVE_EDITED,
    LAYER_ACTIVE_STORED,

    STORED_NODE_ACTIVE,
    STORED_NODE_FROZEN,
    STORED_NODE_MISSING,
    STORED_NODE_MISSING_BEFORE_FREEZE,

    STORED_EDGE_ACTIVE_ROW,
    STORED_EDGE_EXPLICIT_EDIT,
    STORED_EDGE_HIDDEN_BY_ANCHOR,
    STORED_EDGE_HIDDEN_BY_CAPTURED_FAMILY,
    STORED_EDGE_INHERITED_FROM_FROZEN,
    STORED_EDGE_FROZEN,
    STORED_EDGE_DELETED_IN_ACTIVE,
    STORED_EDGE_MISSING,
    STORED_EDGE_MISSING_BEFORE_FREEZE,
}

internal class SeparateReads(
    private val view: InterpretationStorage,
    private val base: LayeredContentStorage,
    private val layered: LayeredStorageImpl,
    private val reached: MutableMap<ReadBranch, Int>,
) : IStorage by view, LayerReads by view, FieldReads {
    private val points = StorageProbe(view, base, emptyList()).stack.points
    private val nodes = field(view, "nodes") as OverlayEntities
    private val edges = field(view, "edges") as OverlayEntities
    private val layers = field(layered, "layers") as LayerStack

    private fun field(owner: Any, name: String): Any? =
        owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)

    private fun reach(branch: ReadBranch) {
        reached.merge(branch, 1, Int::plus)
    }

    private fun restoredImage(id: Int): AliveEdge<WrittenValue<PropertyValue>>? {
        val images = field(view, "retiredImages") as RetiredEdgeImages? ?: return null
        val named = field(view, "restoredEdges") as Set<*>
        return if (id in named && id in images.ids) images.images[id] else null
    }

    override fun getEdgeStructure(id: Int): IStorage.EdgeStructure {
        val presence = points.entity(true, id)?.newestPresence()
        val image = restoredImage(id)
        reach(
            when {
                image != null -> ReadBranch.STRUCTURE_RESTORED
                presence != null && id in presence.edges.deleted -> ReadBranch.STRUCTURE_DELETED_IN_BUFFER
                presence != null -> ReadBranch.STRUCTURE_ADDED_IN_BUFFER
                edges.ids.baseOf(id)?.let(base::containsEdge) == true -> ReadBranch.STRUCTURE_STORED
                else -> ReadBranch.STRUCTURE_STORED_MISSING
            },
        )
        return image?.structure ?: edges.structureIn(id, nodes.ids, base, points.rows(true, id)) {}
    }

    override fun getNodeProperty(id: Int, name: String): IValue? = point(nodes, id, name)

    override fun nodeContent(id: Int, name: String): IValue? = point(nodes, id, name)

    override fun hasNodeProperty(id: Int, name: String): Boolean = getNodeProperty(id, name) != null

    override fun getEdgeProperty(id: Int, name: String): IValue? {
        countEdgeValue(id, name)
        restoredImage(id)?.let { return it.properties[name]?.value?.snapshot() }
        if (points.entity(true, id)?.newestPresence()?.edges?.deleted?.contains(id) == true) {
            throw EntityNotExistException(id)
        }
        val family = base.propertyFamilies ?: return point(edges, id, name)
        val tag = points.segment(true, id, null)?.structures?.get(id)?.tag
            ?: edges.ids.baseOf(id)?.takeIf(base::containsEdge)?.let { base.getEdgeStructure(it).tag }
        val anchor = tag?.let { family.anchor(it, name) }
        if (anchor != null && hasActiveEdgeProperty(id, anchor)) return active(id, name)
        return point(edges, id, name)
    }

    override fun hasEdgeProperty(id: Int, name: String): Boolean = getEdgeProperty(id, name) != null

    override fun edgeRun(id: Int): (String) -> IValue? = { name -> getEdgeProperty(id, name) }

    private fun point(overlay: OverlayEntities, id: Int, name: String): IValue? {
        val entity = points.entity(overlay === edges, id)
        val presence = entity?.newestPresence()
        val selected = entity?.newest(name)
        if (presence != null && (selected == null || presence.pointOrder >= selected.pointOrder)) {
            val writes = overlay.writesOf(presence)
            if (id in writes.deleted) throw EntityNotExistException(id)
            return writes.added[id]?.get(name)?.snapshot()
        }
        if (selected != null) return overlay.writesOf(selected).changed[id]?.get(name)?.snapshot()
        val stored = overlay.ids.baseOrThrow(id)
        if (overlay === nodes) {
            countStoredNode(stored)
            return layered.getNodeProperty(stored, name)
        }
        if (!base.containsEdge(stored)) throw EntityNotExistException(stored)
        return layered.getEdgeProperty(stored, name, StorageLayer.VISIBLE)
    }

    override fun edgeContent(id: Int, name: String, layer: StorageLayer): IValue? {
        countLayer(id, name, layer)
        return getEdgeProperty(id, name, layer)
    }

    override fun getEdgeProperty(id: Int, name: String, layer: StorageLayer): IValue? =
        when (layer) {
            StorageLayer.VISIBLE -> if (containsEdge(id)) getEdgeProperty(id, name) else null
            StorageLayer.FROZEN -> edges.ids.baseOf(id)?.let { layered.getEdgeProperty(it, name, layer) }
            StorageLayer.ACTIVE -> active(id, name)
        }

    private fun active(id: Int, name: String): IValue? {
        val entity = points.entity(true, id)
        val presence = entity?.newestPresence()
        val selected = entity?.newest(name)
        return when {
            presence != null && (selected == null || presence.pointOrder >= selected.pointOrder) ->
                if (id in presence.edges.deleted) null else presence.edges.added[id]?.get(name)?.snapshot()
            selected != null -> selected.edges.changed[id]?.get(name)?.snapshot()
            else -> edges.ids.baseOf(id)?.let { layered.getEdgeProperty(it, name, StorageLayer.ACTIVE) }
        }
    }

    override fun hasActiveEdgeProperty(id: Int, name: String): Boolean {
        val entity = points.entity(true, id)
        val presence = entity?.newestPresence()
        val selected = entity?.newest(name)
        return when {
            presence != null && (selected == null || presence.pointOrder >= selected.pointOrder) ->
                id !in presence.edges.deleted && name in presence.edges.added[id].orEmpty()
            selected != null -> true
            else -> edges.ids.baseOf(id)?.let { layered.hasActiveEdgeProperty(it, name) } == true
        }
    }

    private fun countEdgeValue(id: Int, name: String) {
        if (restoredImage(id) != null) return reach(ReadBranch.VALUE_RESTORED)
        val entity = points.entity(true, id)
        val presence = entity?.newestPresence()
        val selected = entity?.newest(name)
        if (presence != null && (selected == null || presence.pointOrder >= selected.pointOrder)) {
            val deleted = id in presence.edges.deleted
            return reach(if (deleted) ReadBranch.VALUE_DELETED_IN_BUFFER else ReadBranch.VALUE_ADDED_IN_BUFFER)
        }
        if (selected != null) return reach(ReadBranch.VALUE_EDITED_IN_BUFFER)
        val stored = edges.ids.baseOf(id) ?: return
        if (entity == null && base is StorageAccess) {
            reach(ReadBranch.VALUE_STORED_WITHOUT_BUFFER)
            return countStoredEdge(stored, name)
        }
        val inherited = inheritedBranch(stored, name, entity)
        reach(inherited)
        if (inherited != ReadBranch.INHERITED_MISSING_EDGE) countStoredEdge(stored, name)
    }

    private fun inheritedBranch(stored: Int, name: String, writes: EntityPointWrites?): ReadBranch {
        if (!base.containsEdge(stored)) return ReadBranch.INHERITED_MISSING_EDGE
        val family = base.propertyFamilies ?: return ReadBranch.INHERITED_WITHOUT_FAMILIES
        val anchor = family.anchor(base.getEdgeStructure(stored).tag, name) ?: return ReadBranch.INHERITED_ORDINARY_NAME
        return when {
            writes?.newest(anchor) != null -> ReadBranch.INHERITED_ANCHOR_IN_BUFFER
            layered.hasActiveEdgeProperty(stored, anchor) -> ReadBranch.INHERITED_ANCHOR_IN_ACTIVE
            else -> ReadBranch.INHERITED_ANCHOR_NOT_LOCAL
        }
    }

    private fun countLayer(id: Int, name: String, layer: StorageLayer) {
        val entity = points.entity(true, id)
        val presence = entity?.newestPresence()
        val selected = entity?.newest(name)
        reach(
            when (layer) {
                StorageLayer.VISIBLE ->
                    if (containsEdge(id)) ReadBranch.LAYER_VISIBLE else ReadBranch.LAYER_VISIBLE_MISSING_EDGE
                StorageLayer.FROZEN ->
                    if (edges.ids.baseOf(id) == null) ReadBranch.LAYER_FROZEN_UNSTORED_EDGE else ReadBranch.LAYER_FROZEN
                StorageLayer.ACTIVE -> when {
                    presence != null && (selected == null || presence.pointOrder >= selected.pointOrder) ->
                        presenceBranch(id, presence.edges)
                    selected != null -> ReadBranch.LAYER_ACTIVE_EDITED
                    else -> ReadBranch.LAYER_ACTIVE_STORED
                }
            },
        )
    }

    private fun presenceBranch(id: Int, writes: EntityWrites): ReadBranch = when {
        id !in writes.deleted -> ReadBranch.LAYER_ACTIVE_ADDED
        id in writes.added -> ReadBranch.LAYER_ACTIVE_ADDED_AND_DELETED
        else -> ReadBranch.LAYER_ACTIVE_DELETED
    }

    private fun countStoredNode(stored: Int) {
        val frozen = layers.frozen
        reach(
            when {
                layers.active.containsNode(stored) -> ReadBranch.STORED_NODE_ACTIVE
                frozen == null -> ReadBranch.STORED_NODE_MISSING_BEFORE_FREEZE
                frozen.containsNode(stored) -> ReadBranch.STORED_NODE_FROZEN
                else -> ReadBranch.STORED_NODE_MISSING
            },
        )
    }

    private fun countStoredEdge(stored: Int, name: String) {
        val tag = layers.active.edgeEndpoints[stored]?.tag
        reach(if (tag == null) branchOutsideActive(stored) else branchInActive(stored, tag, name))
    }

    private fun branchInActive(stored: Int, tag: String, name: String): ReadBranch {
        val active = layers.active
        val anchor = base.propertyFamilies.anchor(tag, name)
        return when {
            stored !in active.promotedEdgeEdits -> ReadBranch.STORED_EDGE_ACTIVE_ROW
            active.hasEdgeProperty(stored, name) -> ReadBranch.STORED_EDGE_EXPLICIT_EDIT
            anchor != null && active.hasEdgeProperty(stored, anchor) -> ReadBranch.STORED_EDGE_HIDDEN_BY_ANCHOR
            active.masksFrozenProperty(stored, name) -> ReadBranch.STORED_EDGE_HIDDEN_BY_CAPTURED_FAMILY
            else -> ReadBranch.STORED_EDGE_INHERITED_FROM_FROZEN
        }
    }

    private fun branchOutsideActive(stored: Int): ReadBranch {
        val frozen = layers.frozen ?: return ReadBranch.STORED_EDGE_MISSING_BEFORE_FREEZE
        return when {
            stored in layers.active.deletedEdgeIds -> ReadBranch.STORED_EDGE_DELETED_IN_ACTIVE
            frozen.containsEdge(stored) -> ReadBranch.STORED_EDGE_FROZEN
            else -> ReadBranch.STORED_EDGE_MISSING
        }
    }
}
