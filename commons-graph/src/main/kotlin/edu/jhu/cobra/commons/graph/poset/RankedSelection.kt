package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-ranked-selection.md#leastrankedranked-listpairr-int-listr

/**
 * The items of [ranked] at the least rank, in input order; empty when [ranked] is empty.
 *
 * Every item at the least rank is kept, so records that tie stay together. The function makes one pass for the least
 * rank and one for the items, and allocates the result list only.
 *
 * @param ranked The items with their ranks; a lower rank is nearer.
 * @return The items whose rank equals the least rank.
 */
public fun <R> leastRanked(ranked: List<Pair<R, Int>>): List<R> {
    if (ranked.isEmpty()) return emptyList()
    var best = Int.MAX_VALUE
    for (at in ranked.indices) best = minOf(best, ranked[at].second)
    val kept = ArrayList<R>()
    for (at in ranked.indices) {
        if (ranked[at].second == best) kept.add(ranked[at].first)
    }
    return kept
}

/**
 * The least rank [rank] gives to a label of [labels], or null when it ranks none.
 *
 * @param labels The labels of one record in one layer.
 * @param rank The rank of a label, or null for a label that does not rank.
 * @return The least rank, or null.
 */
public inline fun leastRankOf(
    labels: Set<Label>,
    rank: (Label) -> Int?,
): Int? {
    var best: Int? = null
    for (held in labels) {
        val distance = rank(held) ?: continue
        best = best?.let { minOf(it, distance) } ?: distance
    }
    return best
}

/**
 * The contexts of the labels in [labelSets], the contexts a read finds written by the active layer.
 *
 * @param labelSets The active labels of each scanned record.
 * @param contextOf The context of a label.
 * @return The set of contexts.
 */
@PublishedApi
internal inline fun writtenContexts(
    labelSets: List<Set<Label>>,
    contextOf: (Label) -> Label,
): Set<Label> {
    val written = HashSet<Label>()
    for (labels in labelSets) {
        for (held in labels) written.add(contextOf(held))
    }
    return written
}

/**
 * Each record of [records] that holds a ranked label, with its least rank over the labels of its visible layer and,
 * unless the visible layer already decides, of its frozen layer.
 *
 * A record's visible rank decides when it exists and is zero, or when [records] holds one record only. Otherwise the
 * record's rank is the least of its visible rank and its frozen rank, whichever exist. A record that holds no ranked
 * label in either layer is left out. The result keeps the order of [records]; [leastRanked] picks the nearest.
 *
 * @param records The records of one read.
 * @param visible The labels of a record in the visible layer.
 * @param frozen The labels of a record in the frozen layer, or null when it has none.
 * @param rank The rank of a label for a record, or null for a label that does not rank for it.
 * @return The ranked records with their ranks, in input order.
 */
public inline fun <R> rankedRecords(
    records: List<R>,
    visible: (R) -> Set<Label>,
    frozen: (R) -> Set<Label>?,
    rank: (R, Label) -> Int?,
): List<Pair<R, Int>> {
    val alone = records.size == 1
    val ranked = ArrayList<Pair<R, Int>>()
    for (record in records) {
        val visibleRank = leastRankOf(visible(record)) { rank(record, it) }
        val least =
            if (visibleRank != null && (visibleRank == 0 || alone)) {
                visibleRank
            } else {
                val frozenRank = frozen(record)?.let { labels -> leastRankOf(labels) { rank(record, it) } }
                when {
                    visibleRank == null -> frozenRank
                    frozenRank == null -> visibleRank
                    else -> minOf(visibleRank, frozenRank)
                }
            }
        if (least != null) ranked.add(record to least)
    }
    return ranked
}

/**
 * The one record of [records] whose labels rank least, reading the active layer first and the frozen layer only for
 * what the active layer left open.
 *
 * The active layer is scanned in input order. A record that [owns] the read label has rank zero; any other record
 * ranks by the least rank of its active labels, and a record that ranks none does not compete. The scan stops at the
 * first record of rank zero and returns it. Otherwise the contexts of every active label of every scanned record are
 * collected, and each record's frozen labels whose context is among them are dropped; a record whose remaining
 * frozen labels rank less than the best active rank replaces the selected record, the first such record of the least
 * rank winning. An earlier record wins a tie in either scan.
 *
 * The contexts are collected only when the active scan did not reach rank zero, so a read answered in the active
 * layer reads no context and no frozen layer.
 *
 * @param records The records of one source and kind.
 * @param owns Whether a record owns the read label, which decides without reading its other labels.
 * @param active The labels of a record in the active layer, or null when it has none.
 * @param frozen The labels of a record in the frozen layer, or null when it has none.
 * @param rank The rank of a label, or null for a label that does not rank.
 * @param contextOf The context of a label; an active label hides the frozen labels of its context.
 * @return The selected record, or null when no record ranks.
 */
public inline fun <R> leastRankedRecord(
    records: List<R>,
    owns: (R) -> Boolean,
    active: (R) -> Set<Label>?,
    frozen: (R) -> Set<Label>?,
    rank: (Label) -> Int?,
    contextOf: (Label) -> Label,
): R? {
    val scanned = ArrayList<Set<Label>>(records.size)
    var selected: R? = null
    var best = Int.MAX_VALUE
    for (record in records) {
        val owned = owns(record)
        val labels = if (owned) emptySet() else active(record).orEmpty()
        scanned.add(labels)
        val distance = if (owned) 0 else leastRankOf(labels, rank) ?: Int.MAX_VALUE
        if (distance < best) {
            selected = record
            best = distance
        }
        if (best == 0) break
    }
    if (best == 0) return selected
    val written = writtenContexts(scanned, contextOf)
    for (record in records) {
        val distance =
            leastRankOf(frozen(record).orEmpty()) { held -> if (contextOf(held) in written) null else rank(held) }
                ?: continue
        if (distance < best) {
            selected = record
            best = distance
        }
    }
    return selected
}
