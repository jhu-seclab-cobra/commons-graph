package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.IRevertibleStorage
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.RevertNotice
import edu.jhu.cobra.commons.graph.storage.criticalSection
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal
import java.util.Collections

// Design: docs/design-label.md#posetdftimpl

// Poset-store node property holding the label core; fixed by the label design (design-label.md).
internal const val LABEL_PROP = "label"

/**
 * [IPoset] stored in an [IStorage]: one node per label and one edge from each label to each parent.
 *
 * [compare] reads a table of the ancestors of every label, built on its first use; a cycle in the hierarchy fails
 * that build with [IllegalStateException]. [setParents] with unchanged parents keeps the table, new parents of a
 * label without descendants recompute its row alone, and any other change discards the table. On an
 * [IRevertibleStorage], a revert that removes or restores a parent edge of a surviving label discards it too.
 * [getParents] and [getAncestors] read the parent edges of a label from storage once and then from a memo.
 *
 * One storage has one poset: only this instance writes the label nodes and their parent edges. Between a storage
 * revert and this poset's own notification, a read may give the state before the revert. A freeze keeps the order of
 * a node's edges when the frozen layer is the default `NativeStorageImpl`; a custom frozen-layer factory may reorder
 * them. Every operation runs inside [storage]'s critical section, the lock of the graphs that share the storage.
 *
 * @param storage The storage that holds the label DAG.
 */
public class PosetDftImpl(
    private val storage: IStorage,
) : IPoset {
    private val labelIdCache = HashMap<String, Int>()
    private val intToLabel = HashMap<Int, String>()
    private var cacheReady = false

    // Invariant while non-null: one row per label in intToLabel, each equal to the label's ancestors.
    private var ancestorClosure: MutableMap<Int, Set<Int>>? = null

    /** Parent edges read so far, by label node ID; [setParents] drops the entry it changes, a revert drops all. */
    private val parentEdges = HashMap<Int, ParentEdges>()

    // [byName] is the read-only map of the named parent labels; [nodeIds] lists the parent nodes in edge order.
    private class ParentEdges(
        val byName: Map<String, Label>,
        val nodeIds: IntArray,
    )

    init {
        (storage as? IRevertibleStorage)?.addRevertListener(::onRevert)
    }

    private fun onRevert(notice: RevertNotice) {
        parentEdges.clear()
        val stale = ancestorClosure != null && parentEdgesChanged(notice)
        for (nodeId in notice.removed.nodes) {
            ancestorClosure?.remove(nodeId)
            val labelCore = intToLabel.remove(nodeId) ?: continue
            labelIdCache.remove(labelCore)
        }
        if (stale) ancestorClosure = null
    }

    // An edge goes child to parent, so a parent edge changes the row of its source label and of that
    // label's descendants. Such a row survives the revert only when the source label does. A removed
    // edge is read from the structures before the revert; a restored edge missing there has reappeared,
    // and one present there kept its source, destination and tag, so its row is unchanged.
    private fun parentEdgesChanged(notice: RevertNotice): Boolean {
        val removed =
            notice.removed.edges.any { edgeId ->
                val src = notice.edgeStructuresBefore.getValue(edgeId).src
                src in intToLabel && src !in notice.removed.nodes
            }
        return removed ||
            notice.restored.edges.any { edgeId ->
                edgeId !in notice.edgeStructuresBefore && storage.getEdgeStructure(edgeId).src in intToLabel
            }
    }

    private fun ensureCache() {
        if (cacheReady) return
        for (nodeId in storage.nodeIDs) {
            val labelCore = storage.getNodeProperty(nodeId, LABEL_PROP) as? StrVal
            if (labelCore != null) {
                labelIdCache[labelCore.core] = nodeId
                intToLabel[nodeId] = labelCore.core
            }
        }
        cacheReady = true
    }

    override fun resolveLabelId(label: Label): Int? = storage.criticalSection { cachedLabelId(label) }

    private fun cachedLabelId(label: Label): Int? {
        ensureCache()
        return labelIdCache[label.core]
    }

    private fun ensureLabelNode(label: Label): Int {
        cachedLabelId(label)?.let { return it }
        val storageId = storage.addNode(mapOf(LABEL_PROP to label.core.strVal))
        labelIdCache[label.core] = storageId
        intToLabel[storageId] = label.core
        return storageId
    }

    private fun ensureClosure(): Map<Int, Set<Int>> {
        ancestorClosure?.let { return it }
        ensureCache()
        val closure = HashMap<Int, Set<Int>>()
        val onPath = HashSet<Int>()
        for (nodeId in intToLabel.keys) {
            computeAncestors(nodeId, closure, onPath)
        }
        ancestorClosure = closure
        return closure
    }

    // Explicit stack instead of recursion: the build must not consume one call
    // frame per hierarchy level, or a deep chain overflows the call stack.
    private fun computeAncestors(
        rootId: Int,
        closure: MutableMap<Int, Set<Int>>,
        onPath: MutableSet<Int>,
    ) {
        val pending = ArrayDeque<Int>()
        pending.addLast(rootId)
        while (pending.isNotEmpty()) {
            val nodeId = pending.last()
            when {
                nodeId in closure -> pending.removeLast()

                // First visit: expand unresolved parents and revisit after them.
                onPath.add(nodeId) && expandParents(nodeId, closure, onPath, pending) -> Unit

                // Every parent is resolved: finalize this node.
                else -> finalizeNode(nodeId, closure, onPath, pending)
            }
        }
    }

    /** Unions [nodeId]'s resolved parents into its closure entry and pops it. */
    private fun finalizeNode(
        nodeId: Int,
        closure: MutableMap<Int, Set<Int>>,
        onPath: MutableSet<Int>,
        pending: ArrayDeque<Int>,
    ) {
        val ancestors = HashSet<Int>()
        // Edges go child→parent (outgoing): each parent plus its own ancestors.
        for (edgeId in storage.getOutgoingEdges(nodeId)) {
            val parentInt = storage.getEdgeStructure(edgeId).dst
            ancestors.add(parentInt)
            ancestors.addAll(closure.getValue(parentInt))
        }
        closure[nodeId] = ancestors
        onPath.remove(nodeId)
        pending.removeLast()
    }

    /** Pushes [nodeId]'s unresolved parents onto [pending]; true when any was pushed. */
    private fun expandParents(
        nodeId: Int,
        closure: Map<Int, Set<Int>>,
        onPath: Set<Int>,
        pending: ArrayDeque<Int>,
    ): Boolean {
        var expanded = false
        for (edgeId in storage.getOutgoingEdges(nodeId)) {
            val parentInt = storage.getEdgeStructure(edgeId).dst
            if (parentInt in closure) continue
            check(parentInt !in onPath) { "Label hierarchy cycle through '${intToLabel[parentInt]}'" }
            pending.addLast(parentInt)
            expanded = true
        }
        return expanded
    }

    private fun isAncestor(
        ancestorId: Int,
        descendantId: Int,
    ): Boolean = ancestorId in ensureClosure().getValue(descendantId)

    override val allLabels: Set<Label>
        get() =
            storage.criticalSection {
                ensureCache()
                val labels = labelIdCache.keys.mapTo(LinkedHashSet()) { Label(it) }
                labels + Label.INFIMUM + Label.SUPREMUM
            }

    override fun getParents(label: Label): Map<String, Label> =
        storage.criticalSection {
            val storageId = cachedLabelId(label) ?: return@criticalSection emptyMap()
            parentsOf(storageId).byName
        }

    private fun parentsOf(labelId: Int): ParentEdges = parentEdges.getOrPut(labelId) { readParentEdges(labelId) }

    // The memo hands one map to every caller, so the map is read-only.
    private fun readParentEdges(labelId: Int): ParentEdges {
        val edgeIds = storage.getOutgoingEdges(labelId)
        val byName = LinkedHashMap<String, Label>()
        val nodeIds = IntArray(edgeIds.size)
        var next = 0
        for (edgeId in edgeIds) {
            val (_, parentInt, name) = storage.getEdgeStructure(edgeId)
            nodeIds[next++] = parentInt
            val parentLabelCore = intToLabel[parentInt]
            if (parentLabelCore != null) byName[name] = Label(parentLabelCore)
        }
        return ParentEdges(Collections.unmodifiableMap(byName), nodeIds)
    }

    override fun setParents(
        label: Label,
        parents: Map<String, Label>,
    ): Unit =
        storage.atomic {
            val existingId = cachedLabelId(label)
            if (existingId != null && parentsUnchanged(existingId, parents)) return@atomic
            val storageId = existingId ?: ensureLabelNode(label)
            // A label without incoming edges has no descendant row to update.
            val hasDescendants = existingId != null && storage.getIncomingEdges(storageId).isNotEmpty()
            // Before the first edge write, so a write that fails halfway leaves no entry of the old edges. The entries
            // of the other labels hold their own parent edges, which this write leaves unchanged.
            parentEdges.remove(storageId)
            for (edgeId in storage.getOutgoingEdges(storageId).toList()) {
                storage.deleteEdge(edgeId)
            }
            val parentIds =
                parents.map { (name, parentLabel) ->
                    ensureLabelNode(parentLabel).also { storage.addEdge(storageId, it, name, emptyMap()) }
                }
            extendOrDiscardClosure(storageId, parentIds, hasDescendants)
        }

    /** True when [labelId] already holds exactly [parents], by name and by label. */
    private fun parentsUnchanged(
        labelId: Int,
        parents: Map<String, Label>,
    ): Boolean {
        val stored = storage.getOutgoingEdges(labelId)
        if (stored.size != parents.size) return false
        return stored.all { edgeId ->
            val (_, parentInt, name) = storage.getEdgeStructure(edgeId)
            val parent = parents[name] ?: return false
            parentInt == cachedLabelId(parent)
        }
    }

    // Either recomputes the row of [labelId] alone, when no other row can change, or discards
    // the table. A parent that is the label itself closes a cycle, which the next build reports.
    private fun extendOrDiscardClosure(
        labelId: Int,
        parentIds: List<Int>,
        hasDescendants: Boolean,
    ) {
        val closure = ancestorClosure ?: return
        if (hasDescendants || labelId in parentIds) {
            ancestorClosure = null
            return
        }
        val row = HashSet<Int>()
        for (parentInt in parentIds) {
            row.add(parentInt)
            row.addAll(closure.getOrPut(parentInt) { emptySet() }) // a first-seen parent gets an empty row
        }
        closure[labelId] = row
    }

    override fun getAncestors(label: Label): Sequence<Label> =
        storage.criticalSection {
            val startId = cachedLabelId(label) ?: return@criticalSection emptySequence()
            walkAncestors(startId).asSequence()
        }

    // Breadth-first over the memoized parent edges: one lookup per ancestor and a storage read only for a label
    // whose parent edges no earlier call read. The list belongs to the call; the memo keeps no ancestor list.
    private fun walkAncestors(startId: Int): List<Label> {
        val visited = hashSetOf(startId)
        val queue = ArrayDeque<Int>()
        enqueueParents(startId, visited, queue)
        val result = mutableListOf<Label>()
        while (queue.isNotEmpty()) {
            val currentId = queue.removeFirst()
            val labelCore = intToLabel[currentId]
            if (labelCore != null) {
                result.add(Label(labelCore))
                enqueueParents(currentId, visited, queue)
            }
        }
        return result
    }

    private fun enqueueParents(
        labelId: Int,
        visited: MutableSet<Int>,
        queue: ArrayDeque<Int>,
    ) {
        for (parentInt in parentsOf(labelId).nodeIds) {
            if (visited.add(parentInt)) queue.add(parentInt)
        }
    }

    override fun compare(
        a: Label,
        b: Label,
    ): Int? =
        storage.criticalSection {
            if (a == b) return@criticalSection 0
            if (a == Label.SUPREMUM || b == Label.INFIMUM) return@criticalSection 1
            if (b == Label.SUPREMUM || a == Label.INFIMUM) return@criticalSection -1
            val aId = cachedLabelId(a) ?: return@criticalSection null
            val bId = cachedLabelId(b) ?: return@criticalSection null
            if (isAncestor(aId, bId)) return@criticalSection 1
            if (isAncestor(bId, aId)) return@criticalSection -1
            null
        }
}
