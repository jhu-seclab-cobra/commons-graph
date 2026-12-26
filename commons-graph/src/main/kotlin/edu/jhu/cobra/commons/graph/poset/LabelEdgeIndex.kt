package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.storage.ContentStorage
import edu.jhu.cobra.commons.graph.storage.IStorage
import java.util.SequencedCollection

// Design: docs/design-label.md#labeledgeindex

/**
 * Inverted index from a label to the edges of one graph that may carry it.
 *
 * Each label maps to a candidate set that is a superset of the label's current
 * carriers: a label removal never removes a candidate, and a candidate leaves only
 * when a reader finds its edge absent from storage. A storage revert can expose an
 * absent edge again, or restore the labels of a surviving one, so the graph re-records
 * the final labels of every edge the revert notice names ([restoreEdges]). Readers
 * verify candidates against storage. Candidates are keyed by edge storage ID: an edge
 * deleted and re-added under the same `(src, dst, tag)` is a separate candidate.
 *
 * Every record takes the next record number ([recordCount]); a label's candidates stay
 * ordered by the number of their latest record, so [candidatesSince] reads only the
 * candidates recorded after a count a caller kept. The algorithm and its preconditions
 * are specified in spec-poset-label-index.md.
 *
 * The base graph owns this index and repairs it on revert. All access by the graph and [PosetTrait]
 * takes place inside the graph's storage critical section.
 *
 * @param E The edge type.
 */
public class LabelEdgeIndex<E : AbcEdge> internal constructor() {
    // Per label, its candidates by storage ID, in the order of their latest record.
    private val candidateSets = HashMap<Label, LinkedHashMap<Int, Candidate<E>>>()

    private var built = false

    /** The number of records taken so far; the latest record has this number. */
    internal var recordCount: Long = 0
        private set

    /** Records every label of every edge in [allEdges] on the first call; later calls return at once. */
    internal fun ensureBuilt(allEdges: () -> Sequence<E>) {
        if (built) return
        for (edge in allEdges()) {
            for (label in edge.indexedLabels) record(label, edge)
        }
        built = true
    }

    /** Records [edge] as the latest candidate of [label], replacing an entry under the same storage ID. */
    internal fun record(
        label: Label,
        edge: E,
    ) {
        val candidates = candidateSets.getOrPut(label) { LinkedHashMap() }
        candidates.remove(edge.storageId)
        candidates[edge.storageId] = Candidate(edge, ++recordCount)
    }

    /** Records the labels of each edge that [resolve] returns for [ids]; an index not yet built stays unbuilt. */
    internal fun restoreEdges(
        storage: IStorage,
        ids: Set<Int>,
        resolve: (Int) -> E?,
    ) {
        if (!built) return
        val view = (storage as? ContentStorage)?.interpretation
        if (view == null) recordRestored(ids, resolve) else view.withRestoredEdges(ids) { recordRestored(ids, resolve) }
    }

    private fun recordRestored(ids: Set<Int>, resolve: (Int) -> E?) {
        for (id in ids) {
            val edge = resolve(id) ?: continue
            for (label in edge.indexedLabels) record(label, edge)
        }
    }

    /** Snapshot of [label]'s candidates, safe to iterate while the index changes. */
    internal fun candidates(label: Label): List<E> = candidateSets[label]?.values?.map { it.edge }.orEmpty()

    /** Snapshot of [label]'s candidates recorded after record number [since], latest first. */
    internal fun candidatesSince(
        label: Label,
        since: Long,
    ): List<E> {
        val candidates: SequencedCollection<Candidate<E>> = candidateSets[label]?.sequencedValues() ?: return emptyList()
        val recent = ArrayList<E>()
        for (candidate in candidates.reversed()) {
            if (candidate.recordNumber <= since) break
            recent += candidate.edge
        }
        return recent
    }

    /** Removes [edge] from [label]'s candidates; only for an edge that no longer exists. */
    internal fun drop(
        label: Label,
        edge: E,
    ) {
        candidateSets[label]?.remove(edge.storageId)
    }

    private class Candidate<E>(
        val edge: E,
        val recordNumber: Long,
    )
}
