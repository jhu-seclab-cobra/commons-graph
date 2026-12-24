package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.graph.storage.ContentMap
import edu.jhu.cobra.commons.graph.storage.ContentStorage
import edu.jhu.cobra.commons.graph.storage.LABELS_KEY
import edu.jhu.cobra.commons.graph.storage.PropertyValue
import edu.jhu.cobra.commons.graph.storage.StorageLayer
import edu.jhu.cobra.commons.graph.storage.criticalSection
import edu.jhu.cobra.commons.graph.storage.edgeContents
import edu.jhu.cobra.commons.graph.storage.edgeProperty
import edu.jhu.cobra.commons.graph.storage.edgePropertyRun
import edu.jhu.cobra.commons.graph.storage.labelsOf
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal

// Design: docs/design-label-records.md#impliededgelabelsostorage-codec-log-implies

/**
 * The labels of an edge that its stored [LabelHistory] and a [LabelCollapseLog] imply, and the writes that keep the
 * history and the label index in step. An edge whose tag [implies] accepts keeps its label history in the entries of
 * [codec] beside its `labels` property; every other edge keeps only its stored labels, and a caller leaves it to
 * [PosetTrait].
 *
 * A graph's edge type calls the readers from `labels`, `indexedLabels`, `asMap` and the layer reads; the graph
 * overrides [PosetTrait.addEdge] and [PosetTrait.delEdge] and calls the writers inside `storage.criticalSection`.
 * Every reader and writer costs what the entries it reads cost: one property read per stored label and one
 * `setEdgeProperties` batch per change. The property reads of one call go through one reader of the edge, so a
 * storage with an interpretation view resolves the edge (its restored image, its property family and its tag)
 * once per call and not once per label.
 *
 * @param O The caller's origin type of the histories.
 * @property storage The storage whose rows hold the edges and whose critical section guards each operation.
 * @property codec The stored form of one edge's entries.
 * @property log The collapses the histories read.
 * @param implies Whether the edges of a tag hold label entries.
 */
public class ImpliedEdgeLabels<O>(
    @PublishedApi internal val storage: ContentStorage,
    @PublishedApi internal val codec: LabelEntriesCodec<O>,
    @PublishedApi internal val log: LabelCollapseLog,
    private val implies: (tag: String) -> Boolean,
) {
    /** The history the composed row of [edge] stores, read through its stored labels. */
    public fun entries(edge: AbcEdge): LabelHistory<O> = codec.decode(edge.storedLabels, storage.edgePropertyRun(edge.storageId))

    /** The labels [edge] is visible under: its stored labels and, when its tag implies entries, the implied ones. */
    public fun labels(edge: AbcEdge): Set<Label> =
        if (!implies(edge.eTag)) edge.storedLabels else storage.criticalSection { entries(edge).visible(log) }

    /**
     * The labels the label index lists [edge] under: its stored labels and, when its tag implies entries, the labels
     * of its row in the frozen layer. A copy of a frozen row in the active layer holds only the labels written since,
     * so a frozen label the copy lacks still has the edge as a carrier.
     */
    public fun indexedLabels(edge: AbcEdge): Set<Label> {
        val frozen = if (implies(edge.eTag)) storage.edgeProperty(edge.storageId, LABELS_KEY, StorageLayer.FROZEN) else null
        return if (frozen == null) edge.storedLabels else edge.storedLabels + labelsOf(mapOf(LABELS_KEY to frozen))
    }

    /** The labels of the row of [edge] in [layer]; null when [layer] holds no row of it. */
    public fun labelsIn(
        edge: AbcEdge,
        layer: StorageLayer,
    ): Set<Label>? =
        storage.edgeContents(edge.storageId, layer)?.let { row ->
            val entries = codec.decodeRow(row)
            if (implies(edge.eTag)) entries.visible(log) else entries.stored
        }

    /**
     * Whether the row of [edge] in [layer] lists [label] as stored and, for an edge that holds entries, holds it as an
     * own label: not one a collapse implies, nor a cut one a removal left without a later write.
     */
    public fun ownsLabel(
        edge: AbcEdge,
        label: Label,
        layer: StorageLayer,
    ): Boolean {
        val stored = storage.edgeProperty(edge.storageId, LABELS_KEY, layer) as? ListVal
        return stored != null &&
            stored.core.any { (it as StrVal).core == label.core } &&
            (!implies(edge.eTag) || codec.owns(storage.edgeProperty(edge.storageId, codec.key(label), layer)))
    }

    /**
     * The properties of [edge] as one map for an edge whose tag implies entries: the per-label properties are left out
     * and `labels` lists the visible labels. [replace] gives the value that stands for another property of the row,
     * given the history of the row, or null to keep the property's snapshot.
     */
    public inline fun asMap(
        edge: AbcEdge,
        replace: (name: String, value: PropertyValue, entries: LabelHistory<O>) -> IValue?,
    ): Map<String, IValue> =
        storage.criticalSection {
            val row = storage.registered.getEdgeContents(edge.storageId)
            val entries = codec.decodeRow(row)
            buildMap {
                for ((name, value) in row) {
                    when {
                        name == LABELS_KEY -> put(name, ListVal(entries.visible(log).map { StrVal(it.core) }))
                        codec.labelOf(name) == null -> put(name, replace(name, value, entries) ?: value.snapshot())
                    }
                }
            }
        }

    /**
     * Writes the entries [updated] over the [before] of [edge]'s row that [property] reads; a [fresh] row has no copy
     * in the layer yet. The stored labels are left to the caller, which records them in the label index.
     */
    context(scope: GraphWrite<*>)
    public fun writeEntries(
        edge: AbcEdge,
        before: LabelHistory<O>,
        updated: LabelHistory<O>,
        property: (String) -> IValue? = storage.edgePropertyRun(edge.storageId),
        fresh: Boolean = false,
    ) {
        scope.checkWrite()
        val changes = codec.changes(before.stored, updated, property, fresh)
        if (changes.isNotEmpty()) storage.setEdgeProperties(edge.storageId, changes)
    }

    /**
     * Adds an own entry of [label] to the entries of [edge]; the caller adds the label to the edge through
     * [PosetTrait.addEdge], which records [label] alone in the label index.
     *
     * @throws IllegalArgumentException if [label] is cut on the edge.
     */
    context(scope: GraphWrite<*>)
    public fun write(
        edge: AbcEdge,
        label: Label,
    ) {
        scope.checkWrite()
        val entries = entries(edge)
        writeEntries(edge, entries, entries.write(log, label))
    }

    /**
     * Adds an own entry of [label] to the entries of [edge]'s row in the active layer, [row] (null when the layer holds
     * none), and sets the stored labels of the edge through [graph], which records them in its label index.
     *
     * @throws IllegalArgumentException if [label] is cut on the row.
     */
    context(scope: GraphWrite<*>)
    public fun <E : AbcEdge> writeActive(
        graph: PosetTrait<*, E>,
        edge: E,
        row: ContentMap?,
        label: Label,
    ) {
        scope.checkWrite()
        val entries = row?.let(codec::decodeRow) ?: LabelHistory()
        val updated = entries.write(log, label)
        writeEntries(edge, entries, updated, { row?.get(it)?.snapshot() }, fresh = row == null)
        graph.setLabels(edge, updated.stored)
    }

    /**
     * Removes the visible [label] from [edge] and sets the stored labels that stay through [graph]; a label the edge is
     * not visible under changes nothing. The edge goes from [graph] when no own label stays, its stored labels
     * recorded in the label index first, so a revert that restores the edge finds them.
     *
     * @throws IllegalStateException if an entry of the edge is malformed.
     */
    context(scope: GraphWrite<*>)
    public fun <E : AbcEdge> remove(
        graph: PosetTrait<*, E>,
        edge: E,
        label: Label,
    ) {
        scope.checkWrite()
        val entries = entries(edge)
        if (label !in entries.visible(log)) return
        val left = entries.remove(log, label)
        if (left == null) {
            graph.setLabels(edge, entries.stored)
            graph.delEdge(edge.srcNid, edge.dstNid, edge.eTag)
        } else {
            writeEntries(edge, entries, left)
            graph.setLabels(edge, left.stored)
        }
    }
}
