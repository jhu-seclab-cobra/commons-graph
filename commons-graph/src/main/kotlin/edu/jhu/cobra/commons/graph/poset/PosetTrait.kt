package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.AbcNode
import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.graph.IGraph
import edu.jhu.cobra.commons.graph.MergeConflictException
import edu.jhu.cobra.commons.graph.NodeID
import edu.jhu.cobra.commons.graph.WriterChange
import edu.jhu.cobra.commons.graph.mergeMemberSets
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.criticalSection

// Design: docs/design-label.md#posettrait-label-filtered-graph-operations

/**
 * Graph trait that adds label-filtered operations via a pluggable [IPoset].
 *
 * Implementors provide [poset]; default methods combine [IGraph] traversals
 * with poset visibility filtering.
 *
 * Visibility semantics (pure covering): an edge is visible under a query label
 * `by` iff at least one of its [AbcEdge.labels] `l` satisfies `by == l` or `by > l` per
 * [IPoset.compare]. Label assignments update [AbcEdge.storedLabels]. Direct carrier checks read
 * [AbcEdge.indexedLabels]. Visibility checks read [AbcEdge.labels].
 * Covered labels never shadow one another — every edge
 * carrying at least one covered label is returned, regardless of which other
 * covered labels coexist in the same adjacency result. [Label.SUPREMUM]
 * bypasses filtering and returns all edges, labeled or not; edges with no
 * labels are otherwise visible only through unfiltered queries.
 *
 * Label assignments go through [addEdge], [delEdge], [relabel], [copyLabel] and [setLabels], which
 * maintain [labelIndex]; [getLabeledEdges] and [relabel] then cost O(candidates of the label) instead
 * of a full edge scan, and [copyLabel] O(candidates recorded after its cursor)
 * (spec-poset-label-index.md). Label assignments and direct carrier selection run inside
 * [storage]'s critical section. Lazy traversal filters run during iteration. For a consistent
 * traversal on thread-safe storage, create and consume the sequence in one critical section
 * and keep the Label hierarchy stable. A storage revert
 * repairs the index through [restoreLabelIndex], which the graph calls with the edges the revert
 * restored; the owning graph's endpoint membership, not the index, decides which candidates
 * [getLabeledEdges] and [copyLabel] read as carriers.
 *
 * @param N The node type.
 * @param E The edge type.
 * @see IPoset
 */
public interface PosetTrait<N : AbcNode, E : AbcEdge> : IGraph<N, E> {
    /** The pluggable poset module for label hierarchy operations. */
    public val poset: IPoset

    /** The label carrier index of this graph instance. */
    public val labelIndex: LabelEdgeIndex<E>

    /** The storage whose critical section guards label assignments and direct carrier selection. */
    public val storage: IStorage

    context(scope: GraphWrite<*>)
    public fun addEdge(
        src: NodeID,
        dst: NodeID,
        tag: String,
        label: Label,
    ): E {
        scope.checkWrite()
        return storage.criticalSection {
            labelIndex.ensureBuilt { getAllEdges() }
            val edge = getEdge(src, dst, tag) ?: addEdge(src, dst, tag)
            edge.recordStoredLabels(edge.storedLabels + label)
            labelIndex.record(label, edge)
            edge
        }
    }

    context(scope: GraphWrite<*>)
    public fun delEdge(
        src: NodeID,
        dst: NodeID,
        tag: String,
        label: Label,
    ): Unit {
        scope.checkWrite()
        storage.criticalSection {
            // Build before the removal, so a storage revert restoring the label finds it indexed.
            labelIndex.ensureBuilt { getAllEdges() }
            val edge = getEdge(src, dst, tag) ?: return@criticalSection
            // A label the edge does not carry is a no-op: an unlabeled edge must not be deleted.
            if (label !in edge.storedLabels) return@criticalSection
            val remaining = edge.storedLabels - label
            edge.recordStoredLabels(remaining)
            if (remaining.isEmpty()) delEdge(src, dst, tag)
        }
    }

    /** Replaces the labels of [edge] with [labels]; the edge stays in the graph even when [labels] is empty. */
    context(scope: GraphWrite<*>)
    public fun setLabels(
        edge: E,
        labels: Set<Label>,
    ): Unit {
        scope.checkWrite()
        storage.criticalSection {
            labelIndex.ensureBuilt { getAllEdges() }
            edge.recordStoredLabels(labels)
            for (label in labels) labelIndex.record(label, edge)
        }
    }

    /** Edges carrying [label] directly, whose endpoints belong to this graph — no covering through the poset. */
    public fun getLabeledEdges(label: Label): Sequence<E> =
        storage.criticalSection {
            labelIndex.ensureBuilt { getAllEdges() }
            carriersAmong(labelIndex.candidates(label), label).asSequence()
        }

    /**
     * Visits the current carriers of [label] recorded after [since], latest first, under one critical section.
     * Uses the same candidate snapshot and storage verification as [copyLabel]; a repeated record is visited even
     * when its labels did not change. A callback returns the label whose contribution it added, else null; only that
     * label is added when absent and recorded. Returns the record cursor after the visits, including those new contribution records.
     */
    context(scope: GraphWrite<*>)
    public fun visitLabeledEdgesSince(label: Label, since: Long = 0, visit: (E) -> Label?): Long {
        scope.checkWrite()
        return storage.criticalSection {
            labelIndex.ensureBuilt { getAllEdges() }
            carriersAmong(labelIndex.candidatesSince(label, since), label).forEach { edge ->
                visit(edge)?.let { target ->
                    if (target !in edge.storedLabels) edge.recordStoredLabels(edge.storedLabels + target)
                    labelIndex.record(target, edge)
                }
            }
            labelIndex.recordCount
        }
    }

    /**
     * Re-records the final labels of the edges [ids] that [resolve] maps to an edge of this graph. A graph
     * that implements this trait calls it from `onRestoredEdges`, so a storage revert that exposes an edge or
     * its labels again leaves [labelIndex] complete. When [storage] has an interpretation view, one
     * restored-edge read scope covers all calls to [resolve] and the reads of the edges' indexed labels.
     */
    public fun restoreLabelIndex(
        ids: Set<Int>,
        resolve: (Int) -> E?,
    ): Unit =
        storage.criticalSection {
            val view = (storage as? edu.jhu.cobra.commons.graph.storage.ContentStorage)?.interpretation
            if (view == null) {
                labelIndex.restoreEdges(ids, resolve)
            } else {
                view.withRestoredEdges(ids) { labelIndex.restoreEdges(ids, resolve) }
            }
        }

    /** On every edge carrying [from] that satisfies [cond], replaces [from] by [to]. */
    context(scope: GraphWrite<*>)
    public fun relabel(
        from: Label,
        to: Label,
        cond: (E) -> Boolean = { true },
    ) {
        scope.checkWrite()
        if (from == to) return
        storage.criticalSection {
            for (edge in getLabeledEdges(from).filter(cond)) {
                edge.recordStoredLabels(edge.storedLabels - from + to)
                labelIndex.record(to, edge)
            }
        }
    }

    /**
     * Adds [to] beside [from] on every edge that carries [from], satisfies [cond], and was recorded under [from]
     * after record number [since]; no label is removed, and an edge already carrying [to] is left as it is.
     * `from == to` changes nothing.
     *
     * Returns the record count after the copy. A caller that passes it as [since] to its next copy of [from]
     * reads only the edges recorded under [from] in between, so a series of copies reads each record of [from]
     * once. An edge read by one copy is read again only after a new record under [from]: a later loss of [to],
     * or a [cond] that later holds, does not bring it back by itself.
     */
    context(scope: GraphWrite<*>)
    public fun copyLabel(
        from: Label,
        to: Label,
        since: Long = 0,
        cond: (E) -> Boolean = { true },
    ): Long {
        scope.checkWrite()
        return storage.criticalSection {
            labelIndex.ensureBuilt { getAllEdges() }
            if (from != to) {
                for (edge in carriersAmong(labelIndex.candidatesSince(from, since), from)) {
                    val labels = edge.storedLabels
                    if (to in labels || !cond(edge)) continue
                    edge.recordStoredLabels(labels + to)
                    labelIndex.record(to, edge)
                }
            }
            labelIndex.recordCount
        }
    }

    public fun getOutgoingEdges(
        of: NodeID,
        label: Label,
        cond: (E) -> Boolean = { true },
    ): Sequence<E> {
        if (label == Label.SUPREMUM) return getOutgoingEdges(of).filter(cond)
        return doFilterVisitable(getOutgoingEdges(of).filter(cond), label)
    }

    public fun getIncomingEdges(
        of: NodeID,
        label: Label,
        cond: (E) -> Boolean = { true },
    ): Sequence<E> {
        if (label == Label.SUPREMUM) return getIncomingEdges(of).filter(cond)
        return doFilterVisitable(getIncomingEdges(of).filter(cond), label)
    }

    public fun getChildren(
        of: NodeID,
        label: Label,
        cond: (E) -> Boolean = { true },
    ): Sequence<N> = getOutgoingEdges(of, label, cond).mapNotNull { getNode(whoseID = it.dstNid) }

    public fun getParents(
        of: NodeID,
        label: Label,
        cond: (E) -> Boolean = { true },
    ): Sequence<N> = getIncomingEdges(of, label, cond).mapNotNull { getNode(whoseID = it.srcNid) }

    public fun getDescendants(
        of: NodeID,
        label: Label,
        cond: (E) -> Boolean = { true },
    ): Sequence<N> =
        sequence {
            // Seed with the start node so a cycle back to it never yields it as its own descendant.
            val visited = mutableSetOf(of)
            val queue = ArrayDeque<NodeID>().apply { add(of) }
            while (queue.isNotEmpty()) {
                val current = queue.removeFirst()
                getChildren(current, label, cond).forEach { child ->
                    if (visited.add(child.id)) {
                        yield(child)
                        queue.add(child.id)
                    }
                }
            }
        }

    public fun getAncestors(
        of: NodeID,
        label: Label,
        cond: (E) -> Boolean = { true },
    ): Sequence<N> =
        sequence {
            // Seed with the start node so a cycle back to it never yields it as its own ancestor.
            val visited = mutableSetOf(of)
            val queue = ArrayDeque<NodeID>().apply { add(of) }
            while (queue.isNotEmpty()) {
                val current = queue.removeFirst()
                getParents(current, label, cond).forEach { parent ->
                    if (visited.add(parent.id)) {
                        yield(parent)
                        queue.add(parent.id)
                    }
                }
            }
        }

    // The carriers of [label] among its [candidates]: a candidate whose edge left storage is dropped from the index;
    // one whose endpoints the graph does not own, or whose indexed labels no longer hold [label], stays indexed and is
    // skipped.
    private fun carriersAmong(
        candidates: List<E>,
        label: Label,
    ): List<E> {
        val (stored, deleted) = candidates.partition { it.isStored() }
        for (edge in deleted) labelIndex.drop(label, edge)
        return stored.filter { containNode(it.srcNid) && containNode(it.dstNid) && label in it.indexedLabels }
    }

    // Pure covering per the interface visibility semantics: by == label or by > label.
    private fun covers(
        by: Label,
        label: Label,
    ): Boolean = by == label || poset.compare(by, label)?.let { it > 0 } == true

    private fun doFilterVisitable(
        edges: Sequence<E>,
        by: Label,
    ): Sequence<E> = edges.filter { edge -> edge.labels.any { covers(by, it) } }

    public companion object {
        /**
         * Merges the label sets of several writers on top of [base]. Each writer adds what its after-image
         * holds beyond its before-image and removes what its before-image held beyond its after-image; a label
         * a writer leaves unchanged keeps the base state.
         *
         * @throws MergeConflictException when one writer adds a label another removes.
         */
        public fun mergeLabels(
            base: Set<Label>,
            changes: Collection<WriterChange<Set<Label>>>,
        ): Set<Label> = mergeMemberSets(base, changes, applyRemovals = true)
    }
}
