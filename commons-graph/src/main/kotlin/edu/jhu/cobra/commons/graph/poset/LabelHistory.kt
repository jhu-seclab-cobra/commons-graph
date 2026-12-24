package edu.jhu.cobra.commons.graph.poset

import java.util.TreeSet

// Design: docs/design-label-history.md#labelhistoryoown-cuts-origins

/**
 * The counted [Label] history of one fact, from which its visible labels and origins follow through a
 * [LabelCollapseLog]. A label reached at count `k` of its collapses implies its collapse parent at `link(label, k)`
 * once that collapse exists, unless [cuts] holds the label: its parent was removed after it collapsed, so only
 * removing the label or healing it adds the parent again.
 *
 * @param O The caller's origin type.
 * @property own Own labels mapped to their first and latest own-write collapse counts.
 * @property cuts Labels whose implication of their parent was cut by a removal.
 * @property origins Caller origins mapped to the collapse count of their label when recorded.
 */
public data class LabelHistory<O>(
    public val own: Map<Label, LabelOwnEntry> = emptyMap(),
    public val cuts: Set<Label> = emptySet(),
    public val origins: Map<O, Int> = emptyMap(),
) {
    /** The labels stored on this history: own labels and cut labels. */
    public val stored: Set<Label>
        get() = own.keys + cuts

    /** Per visible label, the collapse counts of it at which a chain of this history reaches it. */
    public fun reach(log: LabelCollapseLog): Map<Label, TreeSet<Int>> {
        val reached = HashMap<Label, TreeSet<Int>>()
        val work = ArrayDeque<Pair<Label, Int>>()
        own.forEach { (label, entry) ->
            work.addLast(label to entry.first)
            entry.latest?.let { work.addLast(label to it) }
        }
        while (work.isNotEmpty()) {
            val (label, k) = work.removeFirst()
            if (reached.getOrPut(label) { TreeSet() }.add(k)) next(log, label, k)?.let(work::addLast)
        }
        return reached
    }

    /** The labels this history is visible under: the stored own labels alone while none of their counts links on. */
    public fun visible(log: LabelCollapseLog): Set<Label> {
        val linked =
            cuts.isNotEmpty() ||
                own.any { (label, entry) ->
                    log.link(label, entry.first) != null || entry.latest?.let { log.link(label, it) } != null
                }
        return if (linked) reach(log).keys else own.keys
    }

    /** The origins under each label their collapse chains reach. */
    public fun visibleOrigins(
        log: LabelCollapseLog,
        originReads: LabelOriginReads<O, *>,
    ): Set<O> =
        originChains(log, originReads).mapTo(LinkedHashSet()) { (origin, at) ->
            originReads.atLabel(origin, at.first)
        }

    /** Each origin with each label and collapse count its chain reaches. */
    public fun originChains(
        log: LabelCollapseLog,
        originReads: LabelOriginReads<O, *>,
    ): List<Pair<O, Pair<Label, Int>>> =
        buildList {
            origins.forEach { (origin, count) ->
                var at: Pair<Label, Int>? = originReads.labelOf(origin) to count
                while (at != null) {
                    add(origin to at)
                    at = next(log, at.first, at.second)
                }
            }
        }

    /**
     * Records an own write at [label] whose next collapse implies the parent.
     *
     * @throws IllegalArgumentException if [label] is cut.
     */
    public fun write(
        log: LabelCollapseLog,
        label: Label,
    ): LabelHistory<O> {
        require(label !in cuts) { "$label is cut; remove it before writing it" }
        val now = log.count(label)
        return copy(own = own + (label to LabelOwnEntry(own[label]?.first ?: now, now)))
    }

    /**
     * Removes the visible label [removed]: every label above it stays, its parent becomes an own label at the lowest
     * count reached from [removed], and each child label whose collapse implied [removed] is cut. Returns null when
     * no own label stays.
     *
     * @throws IllegalArgumentException if [removed] is not visible.
     */
    public fun remove(
        log: LabelCollapseLog,
        removed: Label,
    ): LabelHistory<O>? {
        val reached = reach(log)
        val at = requireNotNull(reached[removed]) { "$removed is not visible" }
        val newCuts = cuts.toMutableSet()
        reached.forEach { (label, counts) ->
            if (log.parent(label) == removed && counts.any { next(log, label, it) != null }) newCuts += label
        }
        newCuts -= removed
        val newOwn = own.toMutableMap()
        newOwn.remove(removed)
        val parent = log.parent(removed)
        at.mapNotNull { next(log, removed, it)?.second }.minOrNull()?.let { count ->
            val prior = newOwn[checkNotNull(parent)]
            newOwn[parent] = prior?.copy(first = minOf(prior.first, count)) ?: LabelOwnEntry(count, null)
        }
        if (newOwn.isEmpty()) return null
        return LabelHistory(newOwn, newCuts, origins)
    }

    /**
     * Restores the parent of [label] at the parent's current collapse count when [label] is visible and its parent is
     * not; returns this instance unchanged otherwise.
     */
    public fun heal(
        log: LabelCollapseLog,
        label: Label,
    ): LabelHistory<O> {
        val parent = log.parent(label)
        val visible = visible(log)
        return if (parent == null || label !in visible || parent in visible) {
            this
        } else {
            copy(own = own + (parent to log.count(parent).let { now -> LabelOwnEntry(now, now) }))
        }
    }

    /**
     * The labels this history reaches at their current collapse count: the next collapse of each links the history on
     * to its parent. A cut label links nothing.
     */
    public fun frontLabels(log: LabelCollapseLog): MutableSet<Label> =
        reach(log).mapNotNullTo(HashSet()) { (label, counts) ->
            label.takeIf { it !in cuts && log.count(it) in counts }
        }

    /** Per label, the writers whose origins reach it at its current collapse count, which its next collapse links on. */
    public fun <W> frontWriters(
        log: LabelCollapseLog,
        originReads: LabelOriginReads<O, W>,
    ): MutableMap<Label, MutableSet<W>> {
        val writers = HashMap<Label, MutableSet<W>>()
        for ((origin, at) in originChains(log, originReads)) {
            val (label, k) = at
            if (label !in cuts && k == log.count(label)) {
                writers.getOrPut(label) { HashSet() } += originReads.writerOf(origin)
            }
        }
        return writers
    }

    private fun next(
        log: LabelCollapseLog,
        label: Label,
        k: Int,
    ): Pair<Label, Int>? {
        if (label in cuts) return null
        return log.parent(label)?.let { parent -> log.link(label, k)?.let { parent to it } }
    }
}
