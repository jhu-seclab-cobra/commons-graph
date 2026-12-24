package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.storage.StorageLayer

// Design: docs/design-ranked-selection.md#rankedrowsrecords-alone-visible-active-frozen-rank-contextof-row-listpairw-int

/**
 * The rows the records of one group select, each with its rank, when a record can hold labels in the visible and the
 * frozen layer of a layered storage.
 *
 * A record holds the labels of its active layer and the labels of its frozen layer whose context no label of an
 * active layer written by a record of the group has. A record's visible labels are those of its visible layer, unless
 * they equal those of its frozen layer, when the active layer is read instead; a lone record holds the same labels
 * either way. A lone record that ranks at zero in its visible layer, or ranks at all when [alone], is a row of its
 * visible labels at that rank and reads no frozen layer. Otherwise each record ranks by its least rank over the labels
 * it holds, and its row reports the visible labels of that rank, or, when it has none, the held labels of that rank
 * with the frozen layer as its layer. A record that holds no ranked label is left out. The result keeps the order of
 * [records]; [leastRanked] picks the nearest.
 *
 * @param records The records of one group, such as the records of one kind at one position.
 * @param alone Whether the group is the only group of the read, so that a ranked visible label of a lone record
 *   suffices.
 * @param visible The labels of a record in the visible layer.
 * @param active The labels of a record in the active layer, or null when it has none.
 * @param frozen The labels of a record in the frozen layer, or null when it has none.
 * @param rank The rank of a label for a record, or null for a label that does not rank for it.
 * @param contextOf The context of a label; a written context hides the frozen labels of that context.
 * @param row Builds the row of a record from its best labels and their layer.
 * @return The rows with their ranks, in input order.
 */
@Suppress("LongParameterList") // One read supplies the layers, rank, context and row; a holder would allocate per call.
public inline fun <R, W> rankedRows(
    records: List<R>,
    alone: Boolean,
    visible: (R) -> Set<Label>,
    active: (R) -> Set<Label>?,
    frozen: (R) -> Set<Label>?,
    rank: (R, Label) -> Int?,
    contextOf: (Label) -> Label,
    row: (R, Set<Label>, StorageLayer) -> W,
): List<Pair<W, Int>> {
    val seen = records.map { visible(it) }
    val lone = records.size == 1
    if (lone) {
        val record = records.single()
        val least = leastRankOf(seen.single()) { rank(record, it) }
        if (least != null && (least == 0 || alone)) {
            val labels = seen.single().filterTo(LinkedHashSet()) { rank(record, it) == least }
            return listOf(row(record, labels, StorageLayer.VISIBLE) to least)
        }
    }
    val held = heldLabels(records, seen, lone, active, frozen, contextOf)
    val rows = ArrayList<Pair<W, Int>>()
    for (at in records.indices) {
        val record = records[at]
        val best = leastRankOf(held[at]) { rank(record, it) } ?: continue
        val shown = seen[at].filterTo(LinkedHashSet()) { rank(record, it) == best }
        val layer = if (shown.isEmpty()) StorageLayer.FROZEN else StorageLayer.VISIBLE
        val chosen = shown.ifEmpty { held[at].filterTo(LinkedHashSet()) { rank(record, it) == best } }
        rows.add(row(record, chosen, layer) to best)
    }
    return rows
}

/**
 * The labels each record of [records] holds: the labels of its active layer and the labels of its frozen layer whose
 * context no active label of any record has.
 *
 * @param records The records of one group.
 * @param seen The visible labels of each record.
 * @param lone Whether [records] holds one record.
 * @param active The labels of a record in the active layer, or null when it has none.
 * @param frozen The labels of a record in the frozen layer, or null when it has none.
 * @param contextOf The context of a label.
 * @return The held labels of each record, in input order; [seen] when no record has a frozen layer.
 */
@PublishedApi
internal inline fun <R> heldLabels(
    records: List<R>,
    seen: List<Set<Label>>,
    lone: Boolean,
    active: (R) -> Set<Label>?,
    frozen: (R) -> Set<Label>?,
    contextOf: (Label) -> Label,
): List<Set<Label>> {
    val frozenOf = records.map { frozen(it) }
    if (frozenOf.all { it == null }) return seen
    val activeOf =
        records.mapIndexed { at, record ->
            if (lone || frozenOf[at] != seen[at]) seen[at] else active(record).orEmpty()
        }
    val written = writtenContexts(activeOf, contextOf)
    return activeOf.mapIndexed { at, labels -> labels + frozenOf[at].orEmpty().filter { contextOf(it) !in written } }
}

/**
 * The records among [records] recorded under [Label.SUPREMUM], else under [Label.INFIMUM], else every record.
 *
 * A record is recorded under a label when its visible layer or its frozen layer holds the label.
 *
 * @param records The records of one read that enumerates.
 * @param visible The labels of a record in the visible layer.
 * @param frozen The labels of a record in the frozen layer, or null when it has none.
 * @return The records of the first bound that any record holds, in input order; [records] when none holds a bound.
 */
public inline fun <R> enumeratedRecords(
    records: List<R>,
    visible: (R) -> Set<Label>,
    frozen: (R) -> Set<Label>?,
): List<R> {
    val under = records.filter { Label.SUPREMUM in visible(it) || frozen(it)?.contains(Label.SUPREMUM) == true }
    if (under.isNotEmpty()) return under
    val below = records.filter { Label.INFIMUM in visible(it) || frozen(it)?.contains(Label.INFIMUM) == true }
    return below.ifEmpty { records }
}

/**
 * The rows of [records] under [Label.SUPREMUM], else under [Label.INFIMUM], else under every label: for each record,
 * a row of its visible labels and a row of its frozen labels, each when it has labels to report.
 *
 * The bound is the first of [Label.SUPREMUM] and [Label.INFIMUM] that any record holds in either layer; without one
 * every label is reported. A record's visible row comes before its frozen row, and the rows keep the order of
 * [records].
 *
 * @param records The records of one read that enumerates.
 * @param visible The labels of a record in the visible layer.
 * @param frozen The labels of a record in the frozen layer, or null when it has none.
 * @param row Builds the row of a record from its labels in one layer and that layer.
 * @return The rows.
 */
public inline fun <R, W> enumeratedRows(
    records: List<R>,
    visible: (R) -> Set<Label>,
    frozen: (R) -> Set<Label>?,
    row: (R, Set<Label>, StorageLayer) -> W,
): List<W> {
    val wanted =
        listOf(Label.SUPREMUM, Label.INFIMUM).firstOrNull { bound ->
            records.any { bound in visible(it) || frozen(it)?.contains(bound) == true }
        }
    val rows = ArrayList<W>()
    for (record in records) {
        val inVisible = visible(record).filterTo(LinkedHashSet()) { wanted == null || it == wanted }
        val inFrozen = frozen(record).orEmpty().filterTo(LinkedHashSet()) { wanted == null || it == wanted }
        if (inVisible.isNotEmpty()) rows.add(row(record, inVisible, StorageLayer.VISIBLE))
        if (inFrozen.isNotEmpty()) rows.add(row(record, inFrozen, StorageLayer.FROZEN))
    }
    return rows
}
